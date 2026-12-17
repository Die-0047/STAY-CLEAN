package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.UUID

class AspectTrackerRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireSignedInUser(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user access." }
        return uid
    }

    private fun trackerDocRef(userId: String) =
        db.collection("users").document(userId).collection("state").document("tracker")

    private fun scheduleColRef(userId: String) =
        db.collection("users").document(userId).collection("schedule")

    private fun strokesColRef(userId: String) =
        db.collection("users").document(userId).collection("scratchStrokes")

    fun observeTrackerState(userId: String): Flow<TrackerStateDoc?> = flow {
        val uid = requireSignedInUser(userId)
        val path = "users/$uid/state/tracker"
        emitAll(
            trackerDocRef(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            TrackerStateDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun fetchTrackerState(userId: String): TrackerStateDoc? {
        val uid = requireSignedInUser(userId)
        val snapshot = trackerDocRef(uid).get().await()
        return if (snapshot.exists()) {
            snapshot.toObject(
                TrackerStateDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
        } else {
            null
        }
    }

    fun observeScheduleBlocks(userId: String): Flow<List<ScheduleBlockDoc>> = flow {
        val uid = requireSignedInUser(userId)
        val path = "users/$uid/schedule"
        emitAll(
            scheduleColRef(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ScheduleBlockDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy({ parseMinutes(it.startTime) }, { it.sortOrder }))
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeScratchStrokes(userId: String): Flow<List<ScratchStrokeDoc>> = flow {
        val uid = requireSignedInUser(userId)
        val path = "users/$uid/scratchStrokes"
        emitAll(
            strokesColRef(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ScratchStrokeDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.orderIndex }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureInitialized(userId: String): Result<Unit> {
        val statePath = "users/$userId/state/tracker"
        return try {
            val uid = requireSignedInUser(userId)
            val stateSnapshot = trackerDocRef(uid).get().await()
            if (!stateSnapshot.exists()) {
                val defaultDayMode = if (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
                    "sunday"
                } else {
                    "weekday"
                }
                val initialPayload = mapOf(
                    "userId" to uid,
                    "dayMode" to defaultDayMode,
                    "themeMode" to "dark",
                    "countdownTitle" to "17 Feb",
                    "countdownDateIso" to defaultCountdownIsoDate(),
                    "streakCount" to 0L,
                    "lastActiveDate" to todayIsoDate(),
                    "waterMl" to 0L,
                    "top1" to "",
                    "top2" to "",
                    "top3" to "",
                    "check1Done" to false,
                    "check2Done" to false,
                    "check3Done" to false,
                    "check4Done" to false,
                    "check5Done" to false,
                    "check6Done" to false,
                    "eyeRestEnabled" to true,
                    "scratchNotes" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                trackerDocRef(uid).set(initialPayload).await()
            }

            val existingBlocks = scheduleColRef(uid).get().await()
            if (existingBlocks.isEmpty) {
                seedDefaultBlocks(uid, DefaultSchedules.weekday + DefaultSchedules.sunday)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, statePath)
            Result.failure(e)
        }
    }

    private suspend fun seedDefaultBlocks(uid: String, templates: List<DefaultBlockTemplate>) {
        val batch = db.batch()
        templates.forEach { block ->
            val ref = scheduleColRef(uid).document(block.id)
            batch.set(
                ref,
                mapOf(
                    "userId" to uid,
                    "dayMode" to block.dayMode,
                    "startTime" to block.startTime,
                    "endTime" to block.endTime,
                    "title" to block.title,
                    "blockType" to block.blockType,
                    "sortOrder" to block.sortOrder,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()
    }

    suspend fun updatePreferences(
        userId: String,
        dayMode: String? = null,
        themeMode: String? = null,
        countdownTitle: String? = null,
        countdownDateIso: String? = null,
        eyeRestEnabled: Boolean? = null
    ): Result<Unit> {
        val path = "users/$userId/state/tracker"
        return try {
            val uid = requireSignedInUser(userId)
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (dayMode != null) {
                require(dayMode in listOf("weekday", "sunday", "custom")) { "Invalid dayMode" }
                updates["dayMode"] = dayMode
            }
            if (themeMode != null) {
                require(themeMode in listOf("dark", "light")) { "Invalid themeMode" }
                updates["themeMode"] = themeMode
            }
            if (countdownTitle != null) {
                val trimmed = countdownTitle.trim().take(40)
                require(trimmed.isNotEmpty()) { "Countdown title cannot be empty" }
                updates["countdownTitle"] = trimmed
            }
            if (countdownDateIso != null) {
                require(isValidIsoDateString(countdownDateIso)) { "Date must use YYYY-MM-DD format" }
                updates["countdownDateIso"] = countdownDateIso
            }
            if (eyeRestEnabled != null) {
                updates["eyeRestEnabled"] = eyeRestEnabled
            }
            trackerDocRef(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateHabitsState(
        userId: String,
        fields: Map<String, Any>
    ): Result<Unit> {
        val path = "users/$userId/state/tracker"
        return try {
            val uid = requireSignedInUser(userId)
            val updates = fields.toMutableMap()
            updates["updatedAt"] = FieldValue.serverTimestamp()
            trackerDocRef(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateScratchNotes(userId: String, notes: String): Result<Unit> {
        val path = "users/$userId/state/tracker"
        return try {
            val uid = requireSignedInUser(userId)
            val safeNotes = notes.take(8000)
            trackerDocRef(uid).update(
                mapOf(
                    "scratchNotes" to safeNotes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveScheduleBlock(
        userId: String,
        existingBlockId: String?,
        dayMode: String,
        startTime: String,
        endTime: String,
        title: String,
        blockType: String,
        sortOrder: Long
    ): Result<Unit> {
        val blockId = existingBlockId?.takeIf { it.isNotBlank() }
            ?: "blk_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "users/$userId/schedule/$blockId"
        return try {
            val uid = requireSignedInUser(userId)
            val cleanTitle = title.trim().take(100)
            require(cleanTitle.isNotEmpty()) { "Activity title is required" }
            require(isValidHHmm(startTime) && isValidHHmm(endTime)) { "Use 24-hour HH:mm times" }
            require(dayMode in listOf("weekday", "sunday", "custom")) { "Invalid day mode" }
            require(blockType in listOf("routine", "study", "break", "games", "noscreen", "workout", "sleep")) {
                "Invalid block type"
            }

            val ref = scheduleColRef(uid).document(blockId)
            if (existingBlockId.isNullOrBlank()) {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "dayMode" to dayMode,
                        "startTime" to startTime,
                        "endTime" to endTime,
                        "title" to cleanTitle,
                        "blockType" to blockType,
                        "sortOrder" to sortOrder.coerceIn(0L, 500L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "dayMode" to dayMode,
                        "startTime" to startTime,
                        "endTime" to endTime,
                        "title" to cleanTitle,
                        "blockType" to blockType,
                        "sortOrder" to sortOrder.coerceIn(0L, 500L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingBlockId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                path
            )
            Result.failure(e)
        }
    }

    suspend fun deleteScheduleBlock(userId: String, blockId: String): Result<Unit> {
        val path = "users/$userId/schedule/$blockId"
        return try {
            val uid = requireSignedInUser(userId)
            require(blockId.isNotBlank()) { "Block ID is required" }
            scheduleColRef(uid).document(blockId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun resetScheduleForDayMode(
        userId: String,
        dayMode: String,
        customPreset: CustomDayPreset = CustomDayPreset.EXTRA_STUDY
    ): Result<Unit> {
        val path = "users/$userId/schedule"
        return try {
            val uid = requireSignedInUser(userId)
            require(dayMode in listOf("weekday", "sunday", "custom")) { "Invalid day mode" }
            val snapshot = scheduleColRef(uid).get().await()
            val deleteBatch = db.batch()
            snapshot.documents
                .filter { it.getString("dayMode") == dayMode }
                .forEach { deleteBatch.delete(it.reference) }
            deleteBatch.commit().await()

            val defaults = when (dayMode) {
                "sunday" -> DefaultSchedules.sunday
                "custom" -> when (customPreset) {
                    CustomDayPreset.REST_DAY -> DefaultSchedules.customRestDay
                    else -> DefaultSchedules.customExtraStudy
                }
                else -> DefaultSchedules.weekday
            }
            seedDefaultBlocks(uid, defaults)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun replaceScheduleForDayMode(
        userId: String,
        dayMode: String,
        blocks: List<DefaultBlockTemplate>
    ): Result<Unit> {
        val path = "users/$userId/schedule"
        return try {
            val uid = requireSignedInUser(userId)
            require(dayMode in listOf("weekday", "sunday", "custom")) { "Invalid day mode" }
            require(blocks.isNotEmpty()) { "Rebalanced schedule cannot be empty" }

            val snapshot = scheduleColRef(uid).get().await()
            val deleteBatch = db.batch()
            snapshot.documents
                .filter { it.getString("dayMode") == dayMode }
                .forEach { deleteBatch.delete(it.reference) }
            deleteBatch.commit().await()

            seedDefaultBlocks(uid, blocks)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addScratchStroke(
        userId: String,
        colorHex: String,
        strokeWidth: Float,
        eraser: Boolean,
        orderIndex: Long,
        points: List<Pair<Float, Float>>
    ): Result<Unit> {
        val strokeId = "st_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "users/$userId/scratchStrokes/$strokeId"
        return try {
            val uid = requireSignedInUser(userId)
            if (points.isEmpty()) return Result.success(Unit)
            // Downsample gracefully if a very long drag exceeds 750 points
            val step = (points.size / 750).coerceAtLeast(1)
            val bounded = points.filterIndexed { idx, _ -> idx % step == 0 || idx == points.lastIndex }
                .take(800)
                .map { (x, y) ->
                    mapOf(
                        "x" to x.toDouble().coerceIn(0.0, 1.0),
                        "y" to y.toDouble().coerceIn(0.0, 1.0)
                    )
                }

            strokesColRef(uid).document(strokeId).set(
                mapOf(
                    "userId" to uid,
                    "colorHex" to colorHex,
                    "strokeWidth" to strokeWidth.toDouble().coerceIn(1.0, 40.0),
                    "eraser" to eraser,
                    "orderIndex" to orderIndex.coerceIn(0L, 100000L),
                    "points" to bounded,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteScratchStroke(userId: String, strokeId: String): Result<Unit> {
        val path = "users/$userId/scratchStrokes/$strokeId"
        return try {
            val uid = requireSignedInUser(userId)
            strokesColRef(uid).document(strokeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAllScratchStrokes(userId: String): Result<Unit> {
        val path = "users/$userId/scratchStrokes"
        return try {
            val uid = requireSignedInUser(userId)
            val docs = strokesColRef(uid).get().await().documents
            docs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
