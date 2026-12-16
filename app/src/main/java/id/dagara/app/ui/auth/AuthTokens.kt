package id.dagara.app.ui.auth

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import id.dagara.app.ui.theme.PlusJakartaSans

object LoginDimens {
    val tinggiKolom = 48.dp
    val tinggiTombol = 48.dp
    val tinggiPilihanPeran = 44.dp
    val sudutKolom = 10.dp
    val sudutTombol = 10.dp
    val garisKolom = 1.dp
    val tepiHP = 24.dp
    val lebarFormulirTabletTegak = 440.dp
    val lebarFormulirTabletMendatar = 400.dp
    val batasTablet = 600.dp
    const val PANEL_MEREK_MENDATAR_FRACTION = 0.46f
    const val PITA_MEREK_TEGAK_FRACTION = 0.33f
    val jarakAntarKolom = 16.dp
    val jarakLabelKeKolom = 8.dp
    val kisi = 8.dp
    val sudutToast = 10.dp
    val ikonPesan = 16.dp
    val kotakIkonPesan = 20.dp
}

object LoginFeatureFlags {
    /**
     * Halaman daftar mandiri belum tersedia di backend; ubah flag ini saat pendaftaran dibuka.
     */
    const val ENABLE_SELF_REGISTRATION = false
}

internal fun loginTextStyle(
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fontWeight: FontWeight = FontWeight.Normal,
    color: Color = Color.Unspecified,
    letterSpacing: TextUnit = 0.em,
    tabularNumbers: Boolean = false,
): TextStyle = TextStyle(
    fontFamily = PlusJakartaSans,
    fontSize = fontSize,
    lineHeight = lineHeight,
    fontWeight = fontWeight,
    color = color,
    letterSpacing = letterSpacing,
    fontFeatureSettings = if (tabularNumbers) "tnum" else null,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None,
    ),
)
