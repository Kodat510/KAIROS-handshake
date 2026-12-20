package com.kairos.handshake.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.scale
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.ByteArrayOutputStream

/** Back camera preview for one photo. The camera runs only while this is on screen. */
class PhotoCamera {
    internal var capture: ImageCapture? = null

    /** Takes one photo; [onPhoto] gets it upright, on the main thread. */
    fun take(context: android.content.Context, onPhoto: (Bitmap) -> Unit, onError: () -> Unit) {
        val capture = capture ?: return onError()
        capture.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val upright = image.use { upright(it.toBitmap(), it.imageInfo.rotationDegrees) }
                    onPhoto(upright)
                }

                override fun onError(exception: ImageCaptureException) = onError()
            },
        )
    }

    companion object {
        private const val MAX_SIDE = 1280
        private const val JPEG_QUALITY = 85

        private fun upright(bitmap: Bitmap, degrees: Int): Bitmap {
            if (degrees == 0) return bitmap
            val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
            return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }

        /** Scales down to at most [MAX_SIDE] pixels on the long side, so a photo stays small. */
        fun shrink(bitmap: Bitmap): Bitmap {
            val side = maxOf(bitmap.width, bitmap.height)
            if (side <= MAX_SIDE) return bitmap
            val scale = MAX_SIDE.toFloat() / side
            return bitmap.scale((bitmap.width * scale).toInt(), (bitmap.height * scale).toInt())
        }

        fun jpeg(bitmap: Bitmap): ByteArray =
            ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                out.toByteArray()
            }
    }
}

@Composable
fun PhotoPreview(camera: PhotoCamera, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }

    DisposableEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val capture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
        camera.capture = capture
        providerFuture.addListener({
            val preview = Preview.Builder().build().apply { setSurfaceProvider(previewView.surfaceProvider) }
            providerFuture.get().run {
                unbindAll()
                bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            camera.capture = null
            if (providerFuture.isDone) providerFuture.get().unbindAll()
        }
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}
