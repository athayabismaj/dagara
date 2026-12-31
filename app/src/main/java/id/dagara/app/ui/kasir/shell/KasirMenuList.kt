package id.dagara.app.ui.kasir.shell

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens

/** Nilai atau status di kanan baris, misalnya "5 menit" atau "3 belum terkirim". */
@Immutable
internal data class KasirRowStatus(val label: String, val tone: Tone) {
    /** [PLAIN] = nilai biasa, tanpa titik. */
    enum class Tone { PLAIN, OK, WARNING, DANGER, MUTED }
}

@Immutable
internal data class KasirMenuEntry(
    val title: String,
    /** `null` = namanya sudah cukup. */
    val subtitle: String?,
    val icon: ImageVector,
    val testTag: String,
    val status: KasirRowStatus? = null,
    /** Merah dan tanpa panah: menanyakan dulu di tempat, bukan membuka halaman. */
    val isDanger: Boolean = false,
    val onClick: () -> Unit,
)

/** Judul kelompok dan kartunya. */
@Composable
internal fun KasirMenuSection(title: String, entries: List<KasirMenuEntry>, colors: DagaraColorTokens) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = title,
            style = berandaTextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = colors.teks),
            modifier = Modifier.semantics { heading() },
        )
        KasirMenuCard(entries, colors)
    }
}

/** Kartu berisi baris-baris menu, dipisah garis tipis. */
@Composable
internal fun KasirMenuCard(entries: List<KasirMenuEntry>, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            entries.forEachIndexed { index, entry ->
                if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                KasirMenuRow(entry, colors)
            }
        }
    }
}

@Composable
private fun KasirMenuRow(entry: KasirMenuEntry, colors: DagaraColorTokens) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = entry.onClick)
            .heightIn(min = 68.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(entry.testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(entry.icon, contentDescription = null, tint = if (entry.isDanger) colors.merah else colors.teksKedua, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                style = berandaTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (entry.isDanger) colors.merah else colors.teks,
                ),
            )
            entry.subtitle?.let {
                Text(text = it, style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua))
            }
        }
        entry.status?.let { StatusMark(it, colors) }
        if (!entry.isDanger) Icon(OwnerIcons.ChevronRight, contentDescription = null, tint = colors.teksContoh, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun StatusMark(status: KasirRowStatus, colors: DagaraColorTokens) {
    val (dot, text) = status.tone.colors(colors)
    Row(
        modifier = Modifier.widthIn(max = 132.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (status.tone != KasirRowStatus.Tone.PLAIN) Box(modifier = Modifier.size(6.dp).background(dot, CircleShape))
        Text(
            text = status.label,
            style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = text)
                .copy(textAlign = TextAlign.End),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Warna titik dan tulisannya. */
private fun KasirRowStatus.Tone.colors(colors: DagaraColorTokens): Pair<Color, Color> = when (this) {
    KasirRowStatus.Tone.OK -> colors.hijau to colors.hijau
    KasirRowStatus.Tone.WARNING -> colors.titikLonceng to colors.teksPeringatan
    KasirRowStatus.Tone.DANGER -> colors.merah to colors.merah
    KasirRowStatus.Tone.PLAIN, KasirRowStatus.Tone.MUTED -> colors.teksKedua to colors.teksKedua
}
