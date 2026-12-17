package com.example.shield

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.discipline.DisciplineRepository
import com.example.reminders.ReminderChannels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.Locale

private const val TAG = "AspectDnsVpn"

/**
 * Local-only DNS SafeSearch & Adult-Domain Filtering VpnService.
 * Routes ONLY DNS queries (10.88.0.1:53) through the TUN interface so regular app
 * traffic flows directly over Wi-Fi/Cellular with zero slowdown or battery overhead.
 * Blocked adult/user domains receive immediate NXDOMAIN locally (and only an
 * anonymized category count is logged). Clean queries forward via protected sockets
 * to Cloudflare for Families (1.1.1.3) which enforces adult-domain filtering + SafeSearch.
 */
class AspectAdultDnsVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var vpnInterface: ParcelFileDescriptor? = null
    private var tunnelJob: Job? = null
    private lateinit var shieldRepo: ShieldPreferencesRepository
    private lateinit var disciplineRepo: DisciplineRepository

    @Volatile
    private var latestShieldConfig: ShieldConfig = ShieldConfig()

    @Volatile
    private var stoppedByApp: Boolean = false

    override fun onCreate() {
        super.onCreate()
        shieldRepo = ShieldPreferencesRepository(applicationContext)
        disciplineRepo = DisciplineRepository(applicationContext)
        serviceScope.launch {
            shieldRepo.configFlow.collect { cfg ->
                latestShieldConfig = cfg
                if (cfg.masterAppDisabled && _isRunning.value) {
                    stoppedByApp = true
                    stopVpnInternal(userInitiated = true)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ReminderChannels.ensureCreated(this)
        if (intent?.action == ACTION_STOP) {
            stoppedByApp = true
            stopVpnInternal(userInitiated = true)
            return START_NOT_STICKY
        }

        if (prepare(this) != null) {
            Log.w(TAG, "VPN consent not granted yet; cannot start DNS SafeSearch VPN.")
            stopSelf()
            return START_NOT_STICKY
        }

        stoppedByApp = false
        promoteToForeground()
        startTunnel()
        return START_STICKY
    }

    override fun onRevoke() {
        val unexpected = !stoppedByApp
        serviceScope.launch {
            disciplineRepo.setDnsSafeSearchVpnEnabled(false)
            if (unexpected) {
                disciplineRepo.setProtectionServiceStoppedAlert(true)
                UsageStatsHelper.postShieldNotification(
                    context = applicationContext,
                    notifId = NOTIF_VPN_REVOKED_ID,
                    title = "SafeSearch DNS Protection Paused",
                    body = "Your local DNS content filter was turned off. Re-arm it anytime inside Held Back."
                )
            }
        }
        stopVpnInternal(userInitiated = !unexpected)
        super.onRevoke()
    }

    override fun onDestroy() {
        _isRunning.value = false
        tunnelJob?.cancel()
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun promoteToForeground() {
        val openIntent = PendingIntent.getActivity(
            this,
            NOTIF_VPN_ID,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_TAB, "DASHBOARD")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, ReminderChannels.CHANNEL_KEEP_ALIVE)
            .setSmallIcon(R.drawable.ic_stat_aspect)
            .setContentTitle("Held Back SafeSearch DNS Guard Active")
            .setContentText("Local DNS filter blocking adult & restricted domains on-device.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIF_VPN_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIF_VPN_ID, notification)
        }
    }

    private fun startTunnel() {
        if (tunnelJob?.isActive == true && vpnInterface != null) return

        val builder = Builder()
            .setSession("Held Back SafeSearch DNS")
            .addAddress(VPN_CLIENT_IP, 32)
            .addDnsServer(VPN_DNS_IP)
            .addRoute(VPN_DNS_IP, 32)
            .setMtu(1500)
        runCatching { builder.addDisallowedApplication(packageName) }

        val pfd = runCatching { builder.establish() }.getOrNull()
        if (pfd == null) {
            Log.w(TAG, "Failed to establish VpnService TUN interface")
            stopVpnInternal(userInitiated = true)
            return
        }

        vpnInterface = pfd
        _isRunning.value = true
        serviceScope.launch {
            disciplineRepo.setDnsSafeSearchVpnEnabled(true)
        }

        tunnelJob = serviceScope.launch {
            val input = FileInputStream(pfd.fileDescriptor)
            val output = FileOutputStream(pfd.fileDescriptor)
            val buffer = ByteArray(4096)

            val primaryUpstream = InetAddress.getByName("1.1.1.3") // Cloudflare for Families (SafeSearch + Adult filter)
            val secondaryUpstream = InetAddress.getByName("208.67.222.123") // OpenDNS FamilyShield

            while (isActive) {
                val len = runCatching { input.read(buffer) }.getOrElse { -1 }
                if (len < 0) break
                if (len == 0) continue

                val packet = buffer.copyOf(len)
                val parsed = parseDnsUdpIpv4Packet(packet) ?: continue
                val domain = parsed.queryDomain
                val cfg = latestShieldConfig

                val blockedDecision = if (cfg.masterAppDisabled) {
                    null
                } else {
                    evaluateDomainPolicy(domain, cfg)
                }

                val dnsResponse: ByteArray? = if (blockedDecision != null) {
                    // Record strictly category-only without ever storing the domain string
                    val isAdult = blockedDecision == BLOCK_CAT_ADULT
                    serviceScope.launch {
                        disciplineRepo.recordPrivateBlockEvent(
                            category = if (isAdult) "Adult Domain Guard" else "Blocked Website Guard",
                            source = "dns_vpn",
                            isAdultCategory = isAdult
                        )
                        shieldRepo.recordDistractionBlocked()
                        if (isAdult) {
                            com.example.discipline.AccountabilityCallHelper.onAdultContentDetected(
                                context = applicationContext,
                                source = "dns_vpn"
                            )
                        }
                    }
                    buildNxDomainDnsPayload(parsed.dnsPayload)
                } else {
                    forwardDnsUpstream(
                        dnsQuery = parsed.dnsPayload,
                        primary = primaryUpstream,
                        secondary = secondaryUpstream
                    )
                }

                if (dnsResponse != null) {
                    val replyPacket = buildIpv4UdpResponse(parsed, dnsResponse)
                    synchronized(output) {
                        runCatching { output.write(replyPacket) }
                    }
                }
            }
        }
    }

    private fun stopVpnInternal(userInitiated: Boolean) {
        _isRunning.value = false
        tunnelJob?.cancel()
        tunnelJob = null
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        if (userInitiated) {
            serviceScope.launch { disciplineRepo.setDnsSafeSearchVpnEnabled(false) }
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun evaluateDomainPolicy(domain: String, cfg: ShieldConfig): String? {
        if (domain.isBlank()) return null
        val lower = domain.lowercase(Locale.US).trimEnd('.')

        // 1. Check built-in + permanent adult blocklists
        if (cfg.permanentAdultBlockEnabled) {
            if (ADULT_BLOCK_DOMAINS.any { d -> lower == d || lower.endsWith(".$d") }) {
                return BLOCK_CAT_ADULT
            }
            if (ADULT_BLOCK_KEYWORDS.any { kw ->
                    val token = kw.replace(" ", "")
                    token.length >= 3 && lower.contains(token)
                }
            ) {
                return BLOCK_CAT_ADULT
            }
        }

        // 2. Check user & permanent blocked websites
        val allSites = (cfg.permanentBlockedWebsites + cfg.blockedWebsites)
        for (site in allSites) {
            val host = normalizeWebsiteRule(site).substringBefore('/').substringBefore(':')
            if (host.length >= 3 && (lower == host || lower.endsWith(".$host"))) {
                return if (ADULT_BLOCK_DOMAINS.any { host == it || host.endsWith(".$it") }) {
                    BLOCK_CAT_ADULT
                } else {
                    BLOCK_CAT_SITE
                }
            }
        }
        return null
    }

    private fun forwardDnsUpstream(
        dnsQuery: ByteArray,
        primary: InetAddress,
        secondary: InetAddress
    ): ByteArray? {
        return queryServer(dnsQuery, primary) ?: queryServer(dnsQuery, secondary)
    }

    private fun queryServer(dnsQuery: ByteArray, upstream: InetAddress): ByteArray? {
        var socket: DatagramSocket? = null
        return runCatching {
            socket = DatagramSocket()
            if (!protect(socket)) return null
            socket!!.soTimeout = 2800
            socket!!.send(DatagramPacket(dnsQuery, dnsQuery.size, upstream, 53))
            val recvBuf = ByteArray(2048)
            val reply = DatagramPacket(recvBuf, recvBuf.size)
            socket!!.receive(reply)
            recvBuf.copyOf(reply.length)
        }.getOrNull().also {
            runCatching { socket?.close() }
        }
    }

    private data class ParsedDnsPacket(
        val srcIp: ByteArray,
        val dstIp: ByteArray,
        val srcPort: Int,
        val dstPort: Int,
        val dnsPayload: ByteArray,
        val queryDomain: String
    )

    private fun parseDnsUdpIpv4Packet(packet: ByteArray): ParsedDnsPacket? {
        if (packet.size < 28) return null
        val version = (packet[0].toInt() ushr 4) and 0x0F
        if (version != 4) return null
        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || packet.size < ihl + 8) return null
        val protocol = packet[9].toInt() and 0xFF
        if (protocol != 17) return null // UDP only

        val dstPort = ((packet[ihl + 2].toInt() and 0xFF) shl 8) or (packet[ihl + 3].toInt() and 0xFF)
        if (dstPort != 53) return null

        val srcPort = ((packet[ihl].toInt() and 0xFF) shl 8) or (packet[ihl + 1].toInt() and 0xFF)
        val udpLen = ((packet[ihl + 4].toInt() and 0xFF) shl 8) or (packet[ihl + 5].toInt() and 0xFF)
        val payloadStart = ihl + 8
        val payloadEnd = minOf(packet.size, ihl + udpLen)
        if (payloadEnd - payloadStart < 12) return null

        val dnsPayload = packet.copyOfRange(payloadStart, payloadEnd)
        val domain = extractDnsQueryDomain(dnsPayload)

        return ParsedDnsPacket(
            srcIp = packet.copyOfRange(12, 16),
            dstIp = packet.copyOfRange(16, 20),
            srcPort = srcPort,
            dstPort = dstPort,
            dnsPayload = dnsPayload,
            queryDomain = domain
        )
    }

    private fun extractDnsQueryDomain(dns: ByteArray): String {
        if (dns.size <= 13) return ""
        val sb = StringBuilder()
        var idx = 12
        var guard = 0
        while (idx < dns.size && guard < 64) {
            guard++
            val labelLen = dns[idx].toInt() and 0xFF
            if (labelLen == 0) break
            if ((labelLen and 0xC0) == 0xC0) break
            idx++
            if (idx + labelLen > dns.size) break
            if (sb.isNotEmpty()) sb.append('.')
            for (i in 0 until labelLen) {
                val c = dns[idx + i].toInt() and 0xFF
                sb.append(c.toChar())
            }
            idx += labelLen
        }
        return sb.toString()
    }

    private fun buildNxDomainDnsPayload(query: ByteArray): ByteArray {
        val resp = query.copyOf()
        if (resp.size >= 12) {
            // Flags: QR=1, Opcode=preserve, RD=preserve, RA=1, RCODE=3 (NXDOMAIN)
            resp[2] = ((resp[2].toInt() and 0x79) or 0x80).toByte()
            resp[3] = ((resp[3].toInt() and 0x70) or 0x83).toByte()
            // Zero Answer/Authority/Additional counts
            resp[6] = 0; resp[7] = 0
            resp[8] = 0; resp[9] = 0
            resp[10] = 0; resp[11] = 0
        }
        return resp
    }

    private fun buildIpv4UdpResponse(req: ParsedDnsPacket, dnsReply: ByteArray): ByteArray {
        val ihl = 20
        val udpLen = 8 + dnsReply.size
        val totalLen = ihl + udpLen
        val out = ByteArray(totalLen)

        // IPv4 Header
        out[0] = 0x45.toByte()
        out[1] = 0
        out[2] = ((totalLen ushr 8) and 0xFF).toByte()
        out[3] = (totalLen and 0xFF).toByte()
        out[4] = 0; out[5] = 1
        out[6] = 0x40.toByte(); out[7] = 0 // Don't Fragment
        out[8] = 64.toByte() // TTL
        out[9] = 17.toByte() // UDP
        // Swap src and dst IP
        System.arraycopy(req.dstIp, 0, out, 12, 4)
        System.arraycopy(req.srcIp, 0, out, 16, 4)

        // IPv4 Header Checksum
        var sum = 0
        for (i in 0 until ihl step 2) {
            val word = ((out[i].toInt() and 0xFF) shl 8) or (out[i + 1].toInt() and 0xFF)
            sum += word
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        val ipChecksum = sum.inv() and 0xFFFF
        out[10] = ((ipChecksum ushr 8) and 0xFF).toByte()
        out[11] = (ipChecksum and 0xFF).toByte()

        // UDP Header (swap srcPort=53 & dstPort=req.srcPort; checksum=0 valid in IPv4 per RFC 768)
        out[20] = ((req.dstPort ushr 8) and 0xFF).toByte()
        out[21] = (req.dstPort and 0xFF).toByte()
        out[22] = ((req.srcPort ushr 8) and 0xFF).toByte()
        out[23] = (req.srcPort and 0xFF).toByte()
        out[24] = ((udpLen ushr 8) and 0xFF).toByte()
        out[25] = (udpLen and 0xFF).toByte()
        out[26] = 0; out[27] = 0

        System.arraycopy(dnsReply, 0, out, 28, dnsReply.size)
        return out
    }

    companion object {
        const val ACTION_START = "com.example.shield.ACTION_START_DNS_VPN"
        const val ACTION_STOP = "com.example.shield.ACTION_STOP_DNS_VPN"
        private const val VPN_CLIENT_IP = "10.88.0.2"
        private const val VPN_DNS_IP = "10.88.0.1"
        private const val NOTIF_VPN_ID = 4207
        private const val NOTIF_VPN_REVOKED_ID = 4208
        private const val BLOCK_CAT_ADULT = "adult"
        private const val BLOCK_CAT_SITE = "site"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context): Boolean {
            val appCtx = context.applicationContext
            if (prepare(appCtx) != null) return false
            val intent = Intent(appCtx, AspectAdultDnsVpnService::class.java).apply {
                action = ACTION_START
            }
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(intent)
                } else {
                    appCtx.startService(intent)
                }
                true
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, AspectAdultDnsVpnService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { appCtx.startService(intent) }
        }
    }
}
