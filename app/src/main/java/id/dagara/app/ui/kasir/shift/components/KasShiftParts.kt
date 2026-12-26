package id.dagara.app.ui.kasir.shift.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.ShiftEstimate
import id.dagara.app.data.model.expectedCash
import id.dagara.app.data.model.isMatching
import id.dagara.app.data.printer.ShiftSlipFormatter
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.shift.amountText
import id.dagara.app.ui.statussinkron.StatusSinkronIcons
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.ZoneId

internal object KasShiftIcons {
    val UpDown: ImageVector by lazy { strokeIcon("KasUpDown", "M8 20V5M4.5 8.5 8 5l3.5 3.5M16 4v15M12.5 15.5 16 19l3.5-3.5") }
    val CashIn: ImageVector by lazy { strokeIcon("KasMasuk", "M17 7 7 17M7 9.5V17h7.5") }
    val CashOut: ImageVector by lazy { strokeIcon("KasKeluar", "M7 17 17 7M9.5 7H17v7.5") }

    private fun strokeIcon(name: String, path: String): ImageVector =
        ImageVector.Builder(name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(path),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .build()
}

@Composable
internal fun titleStyle(colors: DagaraColorTokens): TextStyle =
    berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks, tabularNumbers = true)

@Composable
internal fun smallStyle(colors: DagaraColorTokens): TextStyle =
    berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua, tabularNumbers = true)

@Composable
internal fun ShiftCard(colors: DagaraColorTokens, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
        modifier = modifier.fillMaxWidth(),
    ) { Column(content = content) }
}

/** Kartu keterangan berikon, dengan satu tindakan bila perlu. */
@Composable
internal fun ShiftNotice(
    icon: ImageVector,
    title: String,
    message: String,
    testTag: String,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    isActionEnabled: Boolean = true,
    onAction: () -> Unit = {},
) {
    ShiftCard(colors, modifier.testTag(testTag)) {
        Row(modifier = Modifier.padding(start = 16.dp, end = if (actionLabel == null) 16.dp else 4.dp, top = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, contentDescription = null, tint = colors.teksPeringatan, modifier = Modifier.padding(top = 1.dp).size(20.dp))
            Column(modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(title, style = titleStyle(colors).copy(fontSize = 14.sp, lineHeight = 20.sp))
                Text(message, style = smallStyle(colors))
            }
            if (actionLabel != null) {
                TextButton(
                    onClick = onAction,
                    enabled = isActionEnabled,
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.tautan, disabledContentColor = colors.teksKedua),
                    modifier = Modifier.align(Alignment.CenterVertically).heightIn(min = 48.dp).testTag("$testTag-action"),
                ) {
                    Text(actionLabel, style = titleStyle(colors).copy(color = if (isActionEnabled) colors.tautan else colors.teksKedua))
                }
            }
        }
    }
}

/** Angkanya belum pasti sama dengan server; tulisannya sama di halaman, Rincian, dan Tutup shift. */
@Composable
internal fun EstimateNotice(session: CashSession, hasMatchingFailed: Boolean, zone: ZoneId, isTablet: Boolean, colors: DagaraColorTokens, onReload: (() -> Unit)? = null) {
    val estimate = session.estimate ?: return
    if (estimate.isMatching) {
        ShiftNotice(
            StatusSinkronIcons.CloudOff,
            if (hasMatchingFailed) "Belum bisa dicocokkan" else ShiftSlipFormatter.MATCHING,
            if (hasMatchingFailed) "Ada data yang belum pasti sudah masuk server. Sambungkan internet, lalu coba lagi." else "Memastikan data mana yang sudah masuk server, supaya tidak dihitung dua kali.",
            "kas-shift-mencocokkan",
            colors,
            actionLabel = "Coba lagi".takeIf { hasMatchingFailed && onReload != null },
            onAction = { onReload?.invoke() },
        )
    } else {
        val title = if (estimate.isServerCopyCurrent) "Belum semuanya masuk server" else "Hanya dihitung dari data di ${if (isTablet) "tablet" else "HP"} ini"
        ShiftNotice(StatusSinkronIcons.CloudOff, title, estimate.screenText(zone), "kas-shift-perkiraan", colors)
    }
}

/** Tanpa nominal, karena ikon mata menyembunyikan semua angka di halaman ini. */
internal fun ShiftEstimate.screenText(zone: ZoneId): String = listOfNotNull(
    missingSales(zone),
    unsent.text()?.let { "Belum masuk server: $it." } ?: "Shift ini belum masuk server.".takeIf { serverCopyAt == null },
).joinToString(" ")

internal data class ShiftRow(val label: String, val value: String, val isTotal: Boolean = false)

/** Hitungan kas dalam satu kartu, dengan jumlahnya di baris terakhir. */
@Composable
internal fun ShiftRows(rows: List<ShiftRow>, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    ShiftCard(colors, modifier) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            rows.forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 37.dp).padding(vertical = 8.dp).semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val label = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = if (row.isTotal) colors.teks else colors.teksKedua, fontWeight = if (row.isTotal) FontWeight.SemiBold else FontWeight.Normal)
                    Text(row.label, style = label, modifier = Modifier.weight(1f))
                    Text(
                        row.value,
                        textAlign = TextAlign.End,
                        style = label.copy(color = colors.teks, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
    }
}

/** Kas shift, atau "Sedang mencocokkan" selama belum pasti; tidak pernah menampilkan angka yang mungkin salah. */
internal fun CashSession.expectedText(isHidden: Boolean = false): String =
    expectedCash?.takeUnless { isMatching }?.let { amountText(it, isHidden) } ?: ShiftSlipFormatter.MATCHING
