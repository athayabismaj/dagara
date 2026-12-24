package id.dagara.app.ui.produk.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens

/** Ringkasan daftar tanpa kartu: judul dan asal angka di kiri, angka di kanan. */
@Composable
internal fun ProdukSummaryRow(
    title: String,
    caption: String,
    value: String,
    unit: String?,
    note: String,
    colors: DagaraColorTokens,
    testTag: String = "daftar-produk-ringkasan",
    /** Pengganti [caption], mis. tombol periode. */
    captionSlot: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .semantics(mergeDescendants = true) {}
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
            )
            if (captionSlot != null) {
                captionSlot()
            } else {
                Text(
                    text = caption,
                    style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                )
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row {
                Text(
                    text = value,
                    style = produkTextStyle(22.sp, 28.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
                    modifier = Modifier.alignByBaseline(),
                )
                if (unit != null) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = unit,
                        style = produkTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teks),
                        modifier = Modifier.alignByBaseline(),
                    )
                }
            }
            Text(
                text = note,
                style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
            )
        }
    }
}

/** Pintasan di bawah ringkasan ke produk yang perlu diperhatikan. */
@Composable
internal fun ProdukShortcutRow(
    title: String,
    description: String,
    count: Long,
    actionLabel: String,
    testTag: String,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Column(modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .background(if (pressed) colors.disentuh else Color.Transparent)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = actionLabel,
                    onClick = onClick,
                )
                .padding(horizontal = 4.dp, vertical = 12.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = produkTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teks),
                )
                Text(
                    text = description,
                    style = produkTextStyle(12.sp, 16.sp, color = colors.teksKedua),
                )
            }
            Text(
                text = formatProdukCount(count),
                style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = ProdukIcons.ChevronRight,
                contentDescription = null,
                tint = colors.teksKedua,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

internal enum class RowTone { MUTED, WARNING, DANGER }

/** Tulisan kecil di kanan bawah baris; [RowTone.WARNING] dan [RowTone.DANGER] diberi titik. */
internal data class RowStatus(val text: String, val tone: RowTone = RowTone.MUTED)

/**
 * Satu baris dua tingkat: [title] dan [caption] di kiri, [value] dan [status] di kanan. Kartu daftar digambar per baris (bukan satu kartu besar) supaya daftar panjang
 * tetap ringan; [isFirst]/[isLast] menentukan sudut kartunya.
 */
@Composable
internal fun ProdukListRow(
    title: String,
    caption: String,
    value: String,
    status: RowStatus?,
    isMuted: Boolean,
    clickLabel: String,
    testTag: String,
    isFirst: Boolean,
    isLast: Boolean,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    /** Huruf besar memakai dua baris supaya nama dan keterangan tidak terpotong. */
    wrapsLargeText: Boolean = false,
    /** Kotak di kiri teks, mis. tanggal. */
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val textLines = if (wrapsLargeText && LocalDensity.current.fontScale > LARGE_FONT_SCALE) 2 else 1
    val mainColor = if (isMuted) colors.teksKedua else colors.teks
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .cardSegment(isFirst, isLast, if (pressed) colors.disentuh else colors.permukaan, colors.garis)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = clickLabel,
                onClick = onClick,
            )
            .heightIn(min = 68.dp)
            .padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, mainColor),
                maxLines = textLines,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = caption,
                style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                maxLines = textLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = value,
                style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, mainColor, tabularNumbers = true),
                maxLines = 1,
            )
            if (status != null) RowStatusLabel(status, colors)
        }
    }
}

@Composable
private fun RowStatusLabel(status: RowStatus, colors: DagaraColorTokens) {
    val color = when (status.tone) {
        RowTone.MUTED -> null
        RowTone.WARNING -> colors.kuning
        RowTone.DANGER -> colors.merah
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (color != null) Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(
            text = status.text,
            style = produkTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = if (color != null) FontWeight.SemiBold else FontWeight.Normal,
                color = color ?: colors.teksKedua,
                tabularNumbers = true,
            ),
            maxLines = 1,
        )
    }
}

private const val LARGE_FONT_SCALE = 1.15f
