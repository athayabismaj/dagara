package id.dagara.app.ui.auth

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.PlusJakartaSans

@Immutable
data class LoginColorTokens(
    val latar: Color,
    val permukaan: Color,
    val teks: Color,
    val teksKedua: Color,
    val teksContoh: Color,
    val garis: Color,
    val garisHover: Color,
    val tombol: Color,
    val tombolTekan: Color,
    val teksTombol: Color,
    val fokus: Color,
    val tautan: Color,
    val jalurPeran: Color,
    val pilPeran: Color,
    val salah: Color,
    val teksPeringatan: Color,
    val panelMerek: Color,
    val toast: Color,
    val teksToast: Color,
    val isDark: Boolean,
)

val LightLoginColors = LoginColorTokens(
    latar = Color(0xFFF4F1EA),
    permukaan = Color(0xFFFFFFFF),
    teks = Color(0xFF12382B),
    teksKedua = Color(0xFF5A6A62),
    teksContoh = Color(0xFF8D978F),
    garis = Color(0xFFD3CBBA),
    garisHover = Color(0xFFBEB6A5),
    tombol = Color(0xFF1F6B52),
    tombolTekan = Color(0xFF185A45),
    teksTombol = Color(0xFFFFFFFF),
    fokus = Color(0xFF1F6B52),
    tautan = Color(0xFF1F6B52),
    jalurPeran = Color(0xFFE8E2D5),
    pilPeran = Color(0xFFFFFFFF),
    salah = Color(0xFFB42318),
    teksPeringatan = Color(0xFF7A4B0A),
    panelMerek = Color(0xFF1F6B52),
    toast = Color(0xFF12382B),
    teksToast = Color(0xFFF4F1EA),
    isDark = false,
)

val DarkLoginColors = LoginColorTokens(
    latar = Color(0xFF0E2A21),
    permukaan = Color(0xFF133628),
    teks = Color(0xFFF4F1EA),
    teksKedua = Color(0xFFA6B7AE),
    teksContoh = Color(0xFF6F877B),
    garis = Color(0xFF2E5345),
    garisHover = Color(0xFF3B6354),
    tombol = Color(0xFFF4F1EA),
    tombolTekan = Color(0xFFFFFFFF),
    teksTombol = Color(0xFF12382B),
    fokus = Color(0xFF8FD1B3),
    tautan = Color(0xFF8FD1B3),
    jalurPeran = Color(0xFF0A2019),
    pilPeran = Color(0xFF1E4637),
    salah = Color(0xFFF97066),
    teksPeringatan = Color(0xFFF2C37A),
    panelMerek = Color(0xFF1F6B52),
    toast = Color(0xFFF4F1EA),
    teksToast = Color(0xFF12382B),
    isDark = true,
)

val LocalLoginColors = staticCompositionLocalOf { LightLoginColors }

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
): TextStyle = TextStyle(
    fontFamily = PlusJakartaSans,
    fontSize = fontSize,
    lineHeight = lineHeight,
    fontWeight = fontWeight,
    color = color,
    letterSpacing = letterSpacing,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None,
    ),
)

@Composable
internal fun rememberLoginColors(): LoginColorTokens {
    val provided = LocalLoginColors.current
    return if (provided.isDark || isSystemInDarkTheme()) DarkLoginColors else provided
}
