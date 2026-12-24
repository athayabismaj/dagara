package id.dagara.app.ui.produk.form

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import id.dagara.app.data.media.ImageSize
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.kategorisatuan.KategoriSatuanIcons
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.products.components.ProductPhotoThumbnail
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukFieldNote
import id.dagara.app.ui.settings.ProfileModalSheetOrDialog
import id.dagara.app.ui.theme.DagaraColorTokens
import java.io.File
import java.io.IOException

/** Seluruh kartu satu tombol yang membuka lembar pilihan foto. */
@Composable
internal fun PhotoSection(content: ProdukFormContent, onClick: () -> Unit) = with(content) {
    val photo = form.photo.newPath?.let { "file://$it" } ?: state.base?.photoUrl.takeIf { !form.photo.removeOld }
    Column {
        ListCard(colors = colors) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled && !state.isPreparingPhoto, role = Role.Button, onClick = onClick)
                    .padding(16.dp)
                    .testTag("produk-form-foto"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                PhotoBox(photo, state.isPreparingPhoto, colors)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (photo != null) "Foto produk" else "Tambah foto",
                        style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                    )
                    Text(
                        text = if (photo != null) "Ketuk untuk ganti atau hapus." else "Opsional. Tampil di kasir dan katalog.",
                        style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                    )
                }
                Icon(ProdukIcons.ChevronRight, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(16.dp))
            }
        }
        if (state.photoError != null) {
            ProdukFieldNote(state.photoError, colors.merah, Modifier.testTag("produk-form-foto-salah"), FontWeight.Medium)
        }
    }
}

@Composable
private fun PhotoBox(photoUrl: String?, isBusy: Boolean, colors: DagaraColorTokens) {
    val border = colors.garisKolom
    val modifier = Modifier.size(72.dp)
    Box(
        modifier = if (photoUrl != null) modifier.clip(RoundedCornerShape(12.dp)).background(colors.disentuh)
        else modifier.clip(RoundedCornerShape(12.dp)).background(colors.disentuh).drawBehind {
            drawRoundRect(
                color = border,
                cornerRadius = CornerRadius(12.dp.toPx()),
                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
            )
        },
        contentAlignment = Alignment.Center,
    ) {
        val camera = @Composable {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                Icon(KeuanganIcons.Camera, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(24.dp))
            }
        }
        when {
            isBusy -> CircularProgressIndicator(color = colors.teksKedua, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
            photoUrl == null -> camera()
            else -> ProductPhotoThumbnail(
                photoUrl = photoUrl,
                imageSize = ImageSize.FULL,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                fallback = camera,
            )
        }
    }
}

@Composable
internal fun PhotoSheet(
    hasPhoto: Boolean,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onGallery: () -> Unit,
    onCamera: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) = ProfileModalSheetOrDialog(
    isTablet = isTablet,
    dismissEnabled = true,
    colors = colors,
    onDismiss = onDismiss,
    testTag = "produk-form-foto-lembar",
) {
    fun run(action: () -> Unit) {
        onDismiss()
        action()
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Foto produk",
            style = produkTextStyle(18.sp, 26.sp, FontWeight.Bold, colors.teks),
            modifier = Modifier.padding(bottom = 8.dp).semantics { heading() },
        )
        SheetRow(OwnerIcons.PhotoGallery, if (hasPhoto) "Ganti dari galeri" else "Pilih dari galeri", colors.teks, "galeri") {
            run(onGallery)
        }
        SheetRow(KeuanganIcons.Camera, if (hasPhoto) "Ambil foto baru" else "Ambil foto", colors.teks, "kamera") { run(onCamera) }
        if (hasPhoto) SheetRow(KategoriSatuanIcons.Trash, "Hapus foto", colors.merah, "hapus") { run(onRemove) }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, label: String, color: Color, tag: String, onClick: () -> Unit) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 52.dp)
        .testTag("produk-form-foto-$tag"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
    Text(text = label, style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, color))
}

internal class PhotoLaunchers(val gallery: () -> Unit, val camera: () -> Unit)

/** [onPicked] menerima alamat foto dan, untuk kamera, berkas sementara yang harus dihapus sesudahnya. */
@Composable
internal fun rememberPhotoLaunchers(onPicked: (String, String?) -> Unit, onError: (String) -> Unit): PhotoLaunchers {
    val context = LocalContext.current
    // Aplikasi bisa ditutup sistem selama kamera terbuka, jadi berkasnya diingat.
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }
    fun cameraUri(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPicked(uri.toString(), null)
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val path = cameraFile
        cameraFile = null
        if (path != null) {
            if (captured) onPicked(cameraUri(File(path)).toString(), path) else File(path).delete()
        }
    }
    val openCamera = {
        try {
            val directory = CachedProductPhotoFiles.cameraDirectory(context).apply { mkdirs() }
            val file = File.createTempFile("product_photo_", ".jpg", directory)
            cameraFile = file.absolutePath
            takePicture.launch(cameraUri(file))
        } catch (_: IOException) {
            onError(CAMERA_FAILED)
        } catch (_: RuntimeException) {
            // Tidak ada aplikasi kamera, atau perangkat menolak membukanya.
            onError(CAMERA_FAILED)
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) openCamera() else onError("Izin kamera belum diberikan. Pilih foto dari galeri, atau izinkan kamera di Pengaturan HP.")
    }
    return PhotoLaunchers(
        gallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        camera = {
            val isGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            if (isGranted) openCamera() else permission.launch(Manifest.permission.CAMERA)
        },
    )
}

private const val CAMERA_FAILED = "Kamera tidak bisa dibuka. Pilih foto dari galeri."
