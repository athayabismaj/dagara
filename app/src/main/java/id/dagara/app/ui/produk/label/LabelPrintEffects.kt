package id.dagara.app.ui.produk.label

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import id.dagara.app.data.printer.label.LabelPdfPrinter

/** Membuka dialog cetak PDF dan menjaga layar tetap menyala selama label dicetak. */
@Composable
internal fun LabelPrintEffects(state: LabelPrintState, flow: LabelPrintFlow) {
    val context = LocalContext.current
    val view = LocalView.current
    LaunchedEffect(state.pdf) {
        val items = state.pdf ?: return@LaunchedEffect
        flow.onPdfOpened(context.findActivity()?.let { LabelPdfPrinter.print(it, items) } == true)
    }
    DisposableEffect(view, state.isRunning) {
        if (!state.isRunning) return@DisposableEffect onDispose {}
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

internal fun LabelPrintFlow.actions(
    onPrint: (LabelTarget) -> Unit,
    onOpenPrinterSettings: () -> Unit,
    onAllowBluetooth: () -> Unit,
) = LabelPrintActions(
    onPrint = onPrint,
    onStop = ::stop,
    onResume = { resume() },
    onRestart = ::restart,
    onRestartAsText = ::restartAsText,
    onMoveResumeFrom = ::moveResumeFrom,
    onClosePrint = ::close,
    onAsImageChange = ::setAsImage,
    onAnswer = ::answer,
    onOpenPrinterSettings = onOpenPrinterSettings,
    onAllowBluetooth = onAllowBluetooth,
)

/** Meminta izin Bluetooth, lalu [onGranted]; bila sudah ditolak permanen, membuka pengaturan aplikasi. */
@Composable
internal fun rememberBluetoothRequest(onGranted: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        val activity = context.findActivity()
        when {
            isGranted -> onGranted()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.BLUETOOTH_CONNECT) ->
                context.openAppSettings()
        }
    }
    return {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        ) {
            onGranted()
        } else {
            launcher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }
}

internal fun Context.openAppSettings() {
    runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
