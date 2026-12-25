package id.dagara.app.ui.barcode

import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

/**
 * Gambar kamera yang terus membaca barcode sampai komponennya hilang. [onBarcode] bisa dipanggil berkali-kali untuk
 * barcode yang sama; pemanggil yang menyaringnya. Izin kamera harus sudah diberikan.
 */
@OptIn(ExperimentalGetImage::class)
@Composable
internal fun BarcodeCameraPreview(
    onBarcode: (String) -> Unit,
    modifier: Modifier = Modifier,
    isTorchOn: Boolean = false,
    onCameraFailed: () -> Unit = {},
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnBarcode by rememberUpdatedState(onBarcode)
    val currentOnCameraFailed by rememberUpdatedState(onCameraFailed)
    var camera by remember { mutableStateOf<Camera?>(null) }

    // Kamera terikat ke layar di belakang pop up, jadi tanpa ini ia tetap memindai setelah pop up ditutup.
    val session = remember { CameraSession() }
    DisposableEffect(Unit) { onDispose { session.close() } }
    LaunchedEffect(camera, isTorchOn) { camera?.cameraControl?.enableTorch(isTorchOn) }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            // Mode COMPATIBLE supaya gambarnya ikut terpotong sudut bulat lembar pindai.
            val previewView = PreviewView(context).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
            val providerFuture = ProcessCameraProvider.getInstance(context)
            providerFuture.addListener({
                if (session.isClosed) return@addListener
                val executor = Executors.newSingleThreadExecutor()
                val scanner = BarcodeScanning.getClient(scannerOptions)
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                analysis.setAnalyzer(executor) { frame ->
                    val image = frame.image
                    if (image == null || session.isClosed) {
                        frame.close()
                    } else {
                        scanner.process(InputImage.fromMediaImage(image, frame.imageInfo.rotationDegrees))
                            .addOnSuccessListener { barcodes ->
                                val code = barcodes.firstOrNull()?.rawValue
                                if (!code.isNullOrBlank() && !session.isClosed) currentOnBarcode(code)
                            }
                            .addOnCompleteListener { frame.close() }
                    }
                }
                val bound = runCatching {
                    val provider = providerFuture.get()
                    session.onClose = {
                        provider.unbind(preview, analysis)
                        analysis.clearAnalyzer()
                        executor.shutdown()
                        scanner.close()
                    }
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                }
                camera = bound.getOrNull()
                if (bound.isFailure) currentOnCameraFailed()
            }, ContextCompat.getMainExecutor(context))
            previewView
        },
    )
}

private class CameraSession {
    @Volatile
    var isClosed = false
        private set
    var onClose: () -> Unit = {}

    fun close() {
        isClosed = true
        onClose()
    }
}

private val scannerOptions: BarcodeScannerOptions by lazy {
    BarcodeScannerOptions.Builder()
        .setBarcodeFormats(
            Barcode.FORMAT_EAN_13,
            Barcode.FORMAT_EAN_8,
            Barcode.FORMAT_UPC_A,
            Barcode.FORMAT_UPC_E,
            Barcode.FORMAT_CODE_128,
            Barcode.FORMAT_CODE_39,
            Barcode.FORMAT_QR_CODE,
        )
        .build()
}
