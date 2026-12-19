package id.dagara.app.ui.kategorisatuan.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.kategorisatuan.KategoriSatuanDimens
import id.dagara.app.ui.kategorisatuan.KategoriSatuanIcons
import id.dagara.app.ui.kategorisatuan.KategoriSatuanTab
import id.dagara.app.ui.settings.profileTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens

/** Isi keadaan tanpa kartu: kotak ikon 56, judul 17/24, kalimat 14/20, lalu tombol (opsional). */
@Composable
private fun KategoriSatuanStateContent(
    icon: ImageVector,
    title: String,
    message: String,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(KategoriSatuanDimens.emptyIconBox)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.disentuh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(28.dp))
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = profileTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = message,
            style = profileTextStyle(14.sp, 20.sp, FontWeight.Normal, colors.teksKedua),
            textAlign = TextAlign.Center,
            // Lebar baca ±30 karakter seperti desain (max-width 30ch).
            modifier = Modifier.widthIn(max = 260.dp),
        )
        if (action != null) {
            Spacer(modifier = Modifier.height(24.dp))
            action()
        }
    }
}

/** Belum ada isi: satu-satunya ajakan tambah di layar. */
@Composable
internal fun KategoriSatuanEmptyState(
    tab: KategoriSatuanTab,
    colors: DagaraColorTokens,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (icon, title, message) = when (tab) {
        KategoriSatuanTab.KATEGORI -> Triple(
            KategoriSatuanIcons.Folder,
            "Belum ada kategori",
            "Kelompokkan produk supaya mudah dicari di kasir dan laporan.",
        )
        KategoriSatuanTab.SATUAN -> Triple(
            KategoriSatuanIcons.Bag,
            "Belum ada satuan",
            "Satuan dipakai di harga dan stok, misalnya sak, batang, atau kg.",
        )
    }
    KategoriSatuanStateContent(
        icon = icon,
        title = title,
        message = message,
        colors = colors,
        modifier = modifier.testTag("kategori-satuan-empty"),
        action = {
            KategoriSatuanStateButton(
                label = "Tambah ${tab.one}",
                filled = true,
                colors = colors,
                onClick = onAdd,
                testTag = "kategori-satuan-empty-add",
            )
        },
    )
}

/** Tidak ada hasil cari: tanpa tombol; tombol Tambah biasa mengisi nama dengan kata cari. */
@Composable
internal fun KategoriSatuanNotFoundState(
    tab: KategoriSatuanTab,
    query: String,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    KategoriSatuanStateContent(
        icon = KategoriSatuanIcons.Search,
        title = "Tidak ada ${tab.one} “${query.trim()}”",
        message = "Periksa ejaannya, atau tekan Tambah untuk membuatnya sebagai ${tab.one} baru.",
        colors = colors,
        modifier = modifier.testTag("kategori-satuan-not-found"),
    )
}

/** Gagal memuat (tidak ada di desain; bentuk sama dengan keadaan kosong, tombol bergaris "Coba lagi"). */
@Composable
internal fun KategoriSatuanLoadFailedState(
    tab: KategoriSatuanTab,
    message: String,
    colors: DagaraColorTokens,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    KategoriSatuanStateContent(
        icon = KategoriSatuanIcons.Alert,
        title = "${tab.cap} belum bisa dimuat",
        message = message,
        colors = colors,
        modifier = modifier.testTag("kategori-satuan-load-failed"),
        action = {
            KategoriSatuanStateButton(
                label = "Coba lagi",
                filled = false,
                colors = colors,
                onClick = onRetry,
                testTag = "kategori-satuan-retry",
            )
        },
    )
}

/** Tombol 48 sudut 10, isi 16/20, 15/22 tebal 600. Hijau dengan ikon + atau bergaris. */
@Composable
private fun KategoriSatuanStateButton(
    label: String,
    filled: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(KategoriSatuanDimens.buttonCorner)
    val container = when {
        filled && pressed -> colors.tombolHijauTekan
        filled -> colors.tombolHijau
        pressed -> colors.disentuh
        else -> Color.Transparent
    }
    val content = if (filled) colors.teksTombolHijau else colors.teks
    Row(
        modifier = Modifier
            .height(KategoriSatuanDimens.button)
            .clip(shape)
            .background(container)
            .then(if (filled) Modifier else Modifier.border(BorderStroke(1.dp, colors.garisKolom), shape))
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .padding(start = if (filled) 16.dp else 20.dp, end = 20.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (filled) {
            Icon(
                imageVector = KategoriSatuanIcons.Plus,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(text = label, style = profileTextStyle(15.sp, 22.sp, FontWeight.SemiBold, content), maxLines = 1)
    }
}
