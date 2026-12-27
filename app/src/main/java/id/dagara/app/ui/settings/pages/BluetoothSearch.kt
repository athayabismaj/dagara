package id.dagara.app.ui.settings.pages

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import id.dagara.app.data.printer.BluetoothPrinterDriver
import id.dagara.app.ui.produk.label.findActivity
import id.dagara.app.ui.produk.label.openAppSettings
import id.dagara.app.ui.theme.DagaraColorTokens

/** Yang menghalangi pencarian printer Bluetooth, beserta jalan keluarnya. */
internal enum class BluetoothObstacle(val message: String, val actionLabel: String) {
    DENIED("Izin Perangkat sekitar dibutuhkan untuk mencari printer.", "Izinkan"),
    DENIED_FOREVER(
        "Izin Perangkat sekitar ditolak, jadi printer tidak bisa dicari. Buka pengaturan HP, pilih Izin, lalu Perangkat sekitar, lalu Izinkan.",
        "Buka pengaturan HP",
    ),
    BLUETOOTH_OFF("Bluetooth mati.", "Nyalakan"),
}

/** Android hanya mau bertanya lagi selama pengguna belum menolak untuk seterusnya. */
internal fun obstacleAfterDenied(canAskAgain: Boolean): BluetoothObstacle =
    if (canAskAgain) BluetoothObstacle.DENIED else BluetoothObstacle.DENIED_FOREVER

@Stable
internal class BluetoothSearch(val obstacle: BluetoothObstacle?, val search: () -> Unit, val solve: () -> Unit)

/** Mencari printer setelah izin diberikan dan Bluetooth menyala; penghalangnya dilaporkan, tidak diam. */
@Composable
internal fun rememberBluetoothSearch(onScan: () -> Unit): BluetoothSearch {
    val context = LocalContext.current
    val currentOnScan by rememberUpdatedState(onScan)
    var obstacle by rememberSaveable { mutableStateOf<BluetoothObstacle?>(null) }

    fun scanWhenOn() {
        obstacle = if (BluetoothPrinterDriver.isBluetoothOn(context) == false) BluetoothObstacle.BLUETOOTH_OFF else null
        if (obstacle == null) currentOnScan()
    }

    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        if (isGranted) {
            scanWhenOn()
        } else {
            val activity = context.findActivity()
            obstacle = obstacleAfterDenied(
                canAskAgain = activity != null &&
                    ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.BLUETOOTH_CONNECT),
            )
        }
    }
    val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) scanWhenOn()
    }

    fun search() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !BluetoothPrinterDriver.hasBluetoothPermission(context)) {
            askPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            scanWhenOn()
        }
    }

    // Sepulang dari pengaturan HP pencariannya dilanjutkan tanpa mengetuk lagi.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val isSolved = when (obstacle) {
            null -> false
            BluetoothObstacle.BLUETOOTH_OFF -> BluetoothPrinterDriver.isBluetoothOn(context) == true
            else -> BluetoothPrinterDriver.hasBluetoothPermission(context)
        }
        if (isSolved) scanWhenOn()
    }

    return BluetoothSearch(
        obstacle = obstacle,
        search = ::search,
        solve = {
            when (obstacle) {
                BluetoothObstacle.DENIED_FOREVER -> context.openAppSettings()
                BluetoothObstacle.BLUETOOTH_OFF ->
                    runCatching { turnOn.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }.onFailure { context.openBluetoothSettings() }
                else -> search()
            }
        },
    )
}

@Composable
internal fun BluetoothObstacleNotice(obstacle: BluetoothObstacle, onSolve: () -> Unit, colors: DagaraColorTokens) {
    SettingsWarning(obstacle.message, colors, Modifier.testTag("settings-bluetooth-obstacle"))
    SettingsOutlineButton(obstacle.actionLabel, onSolve, colors, Modifier.testTag("settings-bluetooth-solve"))
}

private fun Context.openBluetoothSettings() {
    runCatching { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
}
