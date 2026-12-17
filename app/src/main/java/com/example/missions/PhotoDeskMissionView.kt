package com.example.missions

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.launch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ui.performConfirmHaptic
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950

@Composable
fun PhotoDeskMissionView(
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val extras = LocalAspectColors.current

    var statusMsg by remember { mutableStateOf("Stand up and snap a bright photo of your study desk, notebook, or room.") }
    var lastBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var fallbackStep by remember { mutableStateOf(false) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap == null) {
            statusMsg = "Photo cancelled — take a clear bright shot to shut off alarm."
            return@rememberLauncherForActivityResult
        }
        lastBitmap = bitmap
        // Check average pixel luma so covering lens in dark bed cannot pass
        var lumaSum = 0.0
        var samples = 0
        val stepX = (bitmap.width / 16).coerceAtLeast(1)
        val stepY = (bitmap.height / 16).coerceAtLeast(1)
        var x = 0
        while (x < bitmap.width) {
            var y = 0
            while (y < bitmap.height) {
                val p = bitmap.getPixel(x, y)
                val luma = 0.299 * AndroidColor.red(p) + 0.587 * AndroidColor.green(p) + 0.114 * AndroidColor.blue(p)
                lumaSum += luma
                samples++
                y += stepY
            }
            x += stepX
        }
        val avgLuma = if (samples > 0) lumaSum / samples else 0.0
        if (avgLuma >= 34.0) {
            performConfirmHaptic(view)
            onCompleted()
        } else {
            statusMsg = "Image looks too dark (lens covered or pitch-black bed). Turn on a light and snap again!"
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraLauncher.launch()
        } else {
            fallbackStep = true
            statusMsg = "Camera permission not granted — use quick fallback below or grant Camera permission."
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "OUT-OF-BED SNAP MISSION",
            style = MaterialTheme.typography.labelMedium,
            color = extras.emeraldAccent,
            fontWeight = FontWeight.Bold
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = extras.inputSurface,
            border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                if (lastBitmap != null) {
                    Image(
                        bitmap = lastBitmap!!.asImageBitmap(),
                        contentDescription = "Captured snap",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        tint = extras.emeraldAccent,
                        modifier = Modifier.size(44.dp)
                    )
                }
                Text(
                    text = statusMsg,
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText,
                    textAlign = TextAlign.Center
                )
            }
        }

        Button(
            onClick = {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted) {
                    cameraLauncher.launch()
                } else {
                    permLauncher.launch(Manifest.permission.CAMERA)
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = extras.emeraldAccent, contentColor = Slate950),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("photo_mission_capture_btn")
        ) {
            Icon(Icons.Default.CameraAlt, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text("Take Bright Study Snap", fontWeight = FontWeight.Bold)
        }

        if (fallbackStep) {
            OutlinedButton(
                onClick = onCompleted,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Dismiss Without Camera")
            }
        }
    }
}
