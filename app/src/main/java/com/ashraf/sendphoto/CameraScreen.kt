package com.ashraf.sendphoto

import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

/**
 * 1.2: كاميرا سريعة جوه التطبيق (CameraX) — تفتح على طول وترجع لشاشة التطبيق بعد الصورة،
 * وبعدها «صورة كمان» تكمّل نفس اللوب.
 */
@Composable
fun CameraScreen(
    pal: Palette,
    scale: Float,
    onClose: () -> Unit,
    onCaptured: (Uri) -> Unit
) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var camError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            try {
                provider?.unbindAll()
            } catch (_: Exception) {
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                val pv = PreviewView(c)
                pv.scaleType = PreviewView.ScaleType.FILL_CENTER
                val future = ProcessCameraProvider.getInstance(c)
                future.addListener({
                    try {
                        val p = future.get()
                        provider = p
                        val preview = Preview.Builder().build().also { it.setSurfaceProvider(pv.surfaceProvider) }
                        val cap = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .build()
                        p.unbindAll()
                        p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, cap)
                        imageCapture = cap
                    } catch (e: Exception) {
                        camError = "الكاميرا مش شغالة — اقفلي وارجعي جرّبي تاني"
                    }
                }, ContextCompat.getMainExecutor(c))
                pv
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color(0x88000000))
                        .clickable { onClose() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✕", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    "صوّري",
                    color = Color.White,
                    fontSize = (20 * scale).sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.size(52.dp))
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val err = camError
                if (err != null) {
                    Text(
                        err,
                        color = Color(0xFFFF6B6B),
                        fontSize = (15 * scale).sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }
                val ready = imageCapture != null && !capturing
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(if (capturing) Color(0xFF777777) else Color.White)
                        .border(4.dp, pal.accent, CircleShape)
                        .clickable(enabled = ready) {
                            if (capturing) return@clickable
                            val cap = imageCapture ?: return@clickable
                            capturing = true
                            try {
                                val file: File = createImageFile(ctx)
                                val opts = ImageCapture.OutputFileOptions.Builder(file).build()
                                cap.takePicture(
                                    opts,
                                    ContextCompat.getMainExecutor(ctx),
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                            capturing = false
                                            try {
                                                val uri = FileProvider.getUriForFile(
                                                    ctx,
                                                    ctx.packageName + ".fileprovider",
                                                    file
                                                )
                                                onCaptured(uri)
                                            } catch (e: Exception) {
                                                camError = "الصورة ما اتاخدتش — جرّبي تاني"
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            capturing = false
                                            camError = "الصورة ما اتاخدتش — جرّبي تاني"
                                        }
                                    }
                                )
                            } catch (e: Exception) {
                                capturing = false
                                camError = "الصورة ما اتاخدتش — جرّبي تاني"
                            }
                        }
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "دوسي الدايرة عشان تصوّري",
                    color = Color.White,
                    fontSize = (16 * scale).sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
