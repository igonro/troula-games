@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")

package io.github.igonro.troulagames

import android.graphics.SurfaceTexture
import android.hardware.Camera
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.key
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.google.zxing.BinaryBitmap
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader

/** La cámara y el lector trabajan en el mismo hilo auxiliar. No se guardan imágenes. */
@Composable
fun ScanQr(result: (String?) -> Unit) {
    val latest by rememberUpdatedState(result)
    var resumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false }
    }
    if (resumed) key(LocalConfiguration.current.orientation) {
        CameraPreview { latest(it) }
    }
}

@Composable
private fun CameraPreview(result: (String?) -> Unit) {
    var ratio by remember { mutableFloatStateOf(0.75f) }
    AndroidView(modifier = Modifier.fillMaxWidth().aspectRatio(ratio).clip(CardShape), factory = { context ->
        TextureView(context).apply {
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                @Volatile private var worker: Handler? = null
                private var camera: Camera? = null
                override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                    val thread = HandlerThread("qr").apply { start() }
                    val handler = Handler(thread.looper)
                    worker = handler
                    val rotation = when (display?.rotation) {
                        Surface.ROTATION_90 -> 90
                        Surface.ROTATION_180 -> 180
                        Surface.ROTATION_270 -> 270
                        else -> 0
                    }
                    fun finish(value: String?) { post { if (worker === handler) result(value) } }
                    handler.post {
                        if (worker !== handler) return@post
                        try {
                            val id = (0 until Camera.getNumberOfCameras()).firstOrNull {
                                Camera.CameraInfo().apply { Camera.getCameraInfo(it, this) }.facing == Camera.CameraInfo.CAMERA_FACING_BACK
                            } ?: 0
                            val info = Camera.CameraInfo().apply { Camera.getCameraInfo(id, this) }
                            val cam = Camera.open(id)
                            if (worker !== handler) {
                                cam.release()
                                return@post
                            }
                            camera = cam
                            val degrees = (info.orientation - rotation + 360) % 360
                            cam.setDisplayOrientation(degrees)
                            val params = cam.parameters
                            val size = params.supportedPreviewSizes.minBy { kotlin.math.abs(it.width - 960) }
                            post {
                                if (worker === handler) ratio = if (degrees % 180 == 0) size.width.toFloat() / size.height
                                else size.height.toFloat() / size.width
                            }
                            params.setPreviewSize(size.width, size.height)
                            val focus = Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
                            if (focus in params.supportedFocusModes.orEmpty()) params.focusMode = focus
                            cam.parameters = params
                            cam.setPreviewTexture(surface)
                            cam.setErrorCallback { _, _ -> finish(null) }
                            cam.startPreview()
                            val reader = QRCodeReader()
                            val frame = object : Camera.PreviewCallback {
                                override fun onPreviewFrame(data: ByteArray, source: Camera) {
                                    if (camera !== source) return
                                    val y = PlanarYUVLuminanceSource(data, size.width, size.height, 0, 0, size.width, size.height, false)
                                    try {
                                        finish(reader.decode(BinaryBitmap(HybridBinarizer(y))).text)
                                    } catch (_: ReaderException) {
                                        handler.postDelayed({ if (camera === source) source.setOneShotPreviewCallback(this) }, 140)
                                    }
                                }
                            }
                            cam.setOneShotPreviewCallback(frame)
                        } catch (_: Exception) { finish(null) }
                    }
                }
                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit
                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                    val handler = worker ?: return true
                    worker = null
                    handler.post {
                        camera?.release()
                        camera = null
                        handler.looper.quit()
                        surface.release()
                    }
                    return false
                }
                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
            }
        }
    })
}
