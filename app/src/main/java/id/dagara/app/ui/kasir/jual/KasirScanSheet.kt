package id.dagara.app.ui.kasir.jual

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import id.dagara.app.data.media.ImageSize
import id.dagara.app.ui.barcode.BarcodeCameraPreview
import id.dagara.app.ui.barcode.RepeatedScanFilter
import id.dagara.app.ui.barcode.hardwareBarcodeScanner
import id.dagara.app.ui.checkout.ScanOutcome
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.theme.DagaraColorTokens

/** Keadaan izin kamera di lembar pindai. */
internal enum class CameraAccess { GRANTED, ASKABLE, BLOCKED }

/**
 * Lembar pindai yang tetap terbuka sampai Selesai: tiap barcode langsung masuk keranjang dan barang terakhir tampil di
 * bawah kamera. Alat pemindai dan ketikan tangan memakai jalur yang sama.
 */
@Composable
internal fun KasirScanSheet(
    lastScan: ScanOutcome?,
    badges: Map<String, CartBadge>,
    isTablet: Boolean,
    onScan: (String) -> Unit,
    onDismiss: () -> Unit,
    colors: DagaraColorTokens,
) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(context.hasCameraPermission()) }
    var wasDenied by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        hasPermission = isGranted
        wasDenied = !isGranted
    }
    // Izin bisa diberikan dari pengaturan HP.
    OnScreenResumed { hasPermission = context.hasCameraPermission() }
    val access = when {
        hasPermission -> CameraAccess.GRANTED
        wasDenied && !context.canAskCameraAgain() -> CameraAccess.BLOCKED
        else -> CameraAccess.ASKABLE
    }
    val repeats = remember { RepeatedScanFilter() }
    AdaptiveSheetContainer(isTablet = isTablet, fillHeight = false, colors = colors, onDismiss = onDismiss, testTag = "kasir-scan") {
        KasirScanSheetContent(
            access = access,
            lastScan = lastScan,
            badges = badges,
            onScan = onScan,
            onRequestPermission = {
                if (access == CameraAccess.BLOCKED) {
                    context.openAppSettings()
                } else {
                    permissionLauncher.launch(Manifest.permission.CAMERA)
                }
            },
            onDismiss = onDismiss,
            colors = colors,
        ) { cameraModifier ->
            BarcodeCameraPreview(
                onBarcode = { code -> if (repeats.accept(code, SystemClock.elapsedRealtime())) onScan(code) },
                modifier = cameraModifier,
            )
        }
    }
}

@Composable
internal fun KasirScanSheetContent(
    access: CameraAccess,
    lastScan: ScanOutcome?,
    badges: Map<String, CartBadge>,
    onScan: (String) -> Unit,
    onRequestPermission: () -> Unit,
    onDismiss: () -> Unit,
    colors: DagaraColorTokens,
    camera: @Composable (Modifier) -> Unit,
) {
    var isTyping by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.imePadding().hardwareBarcodeScanner(onScannedInField = onScan, onBarcodeScanned = onScan)) {
        KasirSheetTitle("Pindai barcode", "kasir-scan", onDismiss, colors)
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (access == CameraAccess.GRANTED) {
                CameraFrame(colors, camera)
                Text(
                    "Arahkan kamera ke barcode di produk atau label.",
                    textAlign = TextAlign.Center,
                    style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                CameraPermissionCard(access, onRequestPermission, colors)
            }
            lastScan?.let { ScanResultCard(it, badges, colors) }
            if (isTyping || access != CameraAccess.GRANTED) {
                ManualCodeField(onScan, colors)
            } else {
                TextButton(
                    onClick = { isTyping = true },
                    modifier = Modifier.heightIn(min = 48.dp).align(Alignment.CenterHorizontally).testTag("kasir-scan-type"),
                ) {
                    Text(
                        "Barcode rusak? Ketik kodenya",
                        style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = colors.tautan),
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Box(modifier = Modifier.navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
            PrimarySheetButton("Selesai", true, colors, onDismiss, "kasir-scan-done", modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun CameraFrame(colors: DagaraColorTokens, camera: @Composable (Modifier) -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(14.dp)).background(colors.statusOffline),
        contentAlignment = Alignment.Center,
    ) {
        camera(Modifier.fillMaxSize())
        Box(
            modifier = Modifier
                .fillMaxWidth(0.74f)
                .height(120.dp)
                .border(2.dp, colors.teksStatusOffline, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.fillMaxWidth(0.88f).height(2.dp).background(colors.titikHijauSesi))
        }
    }
}

@Composable
private fun CameraPermissionCard(access: CameraAccess, onRequest: () -> Unit, colors: DagaraColorTokens) {
    ScanCard(colors, "kasir-scan-permission") {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "Kamera belum diizinkan",
                style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks),
            )
            Text(
                if (access == CameraAccess.BLOCKED) {
                    "Izinkan kamera untuk Dagara di pengaturan HP, atau ketik kodenya di bawah."
                } else {
                    "Dagara memakai kamera hanya untuk membaca barcode. Kode juga bisa diketik di bawah."
                },
                style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua),
            )
            TextButton(onClick = onRequest, modifier = Modifier.heightIn(min = 48.dp).testTag("kasir-scan-permission-button")) {
                Text(
                    if (access == CameraAccess.BLOCKED) "Buka pengaturan HP" else "Izinkan kamera",
                    style = berandaTextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = colors.tautan),
                )
            }
        }
    }
}

@Composable
private fun ScanResultCard(scan: ScanOutcome, badges: Map<String, CartBadge>, colors: DagaraColorTokens) {
    val product = scan.product
    val titleStyle = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks)
    val bodyStyle = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua, tabularNumbers = true)
    when {
        scan.problem != null -> ScanCard(colors, "kasir-scan-problem") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(KeuanganIcons.Alert, contentDescription = null, tint = colors.merah, modifier = Modifier.padding(top = 2.dp).size(20.dp))
                Text(scan.problem, style = titleStyle.copy(color = colors.merah))
            }
        }

        product == null -> ScanCard(colors, "kasir-scan-searching") { Text("Mencari ${scan.code}…", style = bodyStyle) }

        else -> ScanCard(colors, "kasir-scan-added") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KasirProductPhoto(product, ImageSize.THUMB_SMALL, colors, Modifier.size(48.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(product.name, style = titleStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val unit = if (product.unitName.isBlank()) "" else " / ${product.unitName.lowercase()}"
                    Text(product.unitPrice.toRupiahText() + unit, style = bodyStyle)
                }
                badges[product.productId]?.let { badge ->
                    Column(horizontalAlignment = Alignment.End) {
                        Text(badge.amountText, style = titleStyle)
                        Text("di keranjang", style = bodyStyle)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanCard(colors: DagaraColorTokens, testTag: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.testTag(testTag),
    ) {
        Box(modifier = Modifier.padding(12.dp)) { content() }
    }
}

@Composable
private fun ManualCodeField(onScan: (String) -> Unit, colors: DagaraColorTokens) {
    var code by rememberSaveable { mutableStateOf("") }
    val style = berandaTextStyle(fontSize = 16.sp, lineHeight = 24.sp, color = colors.teks)
    fun submit() {
        val typed = code.trim()
        if (typed.isEmpty()) return
        code = ""
        onScan(typed)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .border(1.dp, colors.garisKolom, RoundedCornerShape(12.dp))
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = code,
            onValueChange = { code = it },
            singleLine = true,
            textStyle = style,
            cursorBrush = SolidColor(colors.fokus),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.weight(1f).semantics { contentDescription = "Kode barcode atau SKU" }.testTag("kasir-scan-code"),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (code.isEmpty()) Text("Ketik barcode atau SKU", style = style.copy(color = colors.teksContoh), maxLines = 1)
                    field()
                }
            },
        )
        TextButton(onClick = ::submit, enabled = code.isNotBlank(), modifier = Modifier.heightIn(min = 48.dp).testTag("kasir-scan-code-add")) {
            Text(
                "Tambah",
                style = berandaTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (code.isBlank()) colors.teksContoh else colors.tautan,
                ),
            )
        }
    }
}

private fun Context.hasCameraPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** `false` bila Android sudah tidak menampilkan permintaan izin lagi. */
private fun Context.canAskCameraAgain(): Boolean {
    val activity = generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()
    return activity == null || ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
}

private fun Context.openAppSettings() {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
