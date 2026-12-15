package id.dagara.app.ui.dashboard.owner

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import id.dagara.app.ui.theme.PlusJakartaSans

@Immutable
data class OwnerBerandaColorTokens(
    val latar: Color,
    val permukaanKartu: Color,
    val headerSidebarBilahBawah: Color,
    val teks: Color,
    val teksKedua: Color,
    val garis: Color,
    val garisHeader: Color,
    val tombol: Color,
    val tombolTekan: Color,
    val teksTombol: Color,
    val hover: Color,
    val latarProfil: Color,
    val kuning: Color,
    val latarKuning: Color,
    val merah: Color,
    val latarMerah: Color,
    val hijau: Color,
    val grafikDanPenandaAktif: Color,
    val garisBantuGrafik: Color,
    val jalurSegmented: Color,
    val kakiKartu: Color,
    val latarHijau: Color,
    val lapisanGelap: Color,
    val fokus: Color,
    val titikLonceng: Color = Color(0xFFE8A33D),
    val titikHijauSesi: Color = Color(0xFF2FB37A),
    val isDark: Boolean = false,
)

val LightOwnerBerandaColors = OwnerBerandaColorTokens(
    latar = Color(0xFFF4F1EA),
    permukaanKartu = Color(0xFFFFFFFF),
    headerSidebarBilahBawah = Color(0xFFFFFFFF),
    teks = Color(0xFF12382B),
    teksKedua = Color(0xFF5A6A62),
    garis = Color(0xFFE4DED1),
    garisHeader = Color(0xFFD3CBBA),
    tombol = Color(0xFF1F6B52),
    tombolTekan = Color(0xFF185A45),
    teksTombol = Color(0xFFFFFFFF),
    hover = Color(0xFFF1EDE4),
    latarProfil = Color(0xFFECE7DC),
    kuning = Color(0xFF9A6206),
    latarKuning = Color(0xFFFBEFD6),
    merah = Color(0xFFB42318),
    latarMerah = Color(0xFFFDECEA),
    hijau = Color(0xFF1F6B52),
    grafikDanPenandaAktif = Color(0xFF1F6B52),
    garisBantuGrafik = Color(0xFFDDD6C8),
    jalurSegmented = Color(0xFFF1EDE4),
    kakiKartu = Color(0xFFFAF8F3),
    latarHijau = Color(0xFFE5EFE9),
    lapisanGelap = Color(0x6B0A1E16),
    fokus = Color(0xFF1F6B52),
    isDark = false,
)

val DarkOwnerBerandaColors = OwnerBerandaColorTokens(
    latar = Color(0xFF0E2A21),
    permukaanKartu = Color(0xFF133628),
    headerSidebarBilahBawah = Color(0xFF0B231B),
    teks = Color(0xFFF4F1EA),
    teksKedua = Color(0xFFA6B7AE),
    garis = Color(0xFF24483B),
    garisHeader = Color(0xFF2E5345),
    tombol = Color(0xFFF4F1EA),
    tombolTekan = Color(0xFFFFFFFF),
    teksTombol = Color(0xFF12382B),
    hover = Color(0xFF163D2F),
    latarProfil = Color(0xFF1C4335),
    kuning = Color(0xFFF2C37A),
    latarKuning = Color(0x24E8A33D),
    merah = Color(0xFFF97066),
    latarMerah = Color(0x1FF97066),
    hijau = Color(0xFF8FD1B3),
    grafikDanPenandaAktif = Color(0xFF8FD1B3),
    garisBantuGrafik = Color(0xFF2A4D40),
    jalurSegmented = Color(0xFF0E2A21),
    kakiKartu = Color(0x24000000),
    latarHijau = Color(0x248FD1B3),
    lapisanGelap = Color(0x80000000),
    fokus = Color(0xFF8FD1B3),
    isDark = true,
)

object OwnerBerandaDimens {
    val hpBreakpoint = 600.dp
    val tabletLandscapeBreakpoint = 1000.dp

    val tepiHP = 16.dp
    val tepiTablet = 32.dp
    val antarBagianHP = 24.dp
    val antarBagianTablet = 28.dp
    val antarKartu = 12.dp

    val headerTinggiHP = 56.dp
    val headerTinggiMinTablet = 80.dp
    val tombolIkon = 44.dp

    val sidebarHP = 304.dp
    val sidebarTabletTegak = 288.dp
    val sidebarTabletMendatar = 272.dp
    val relTablet = 76.dp

    val bilahBawahTinggi = 64.dp
    val fabUkuran = 56.dp
    val pengaturanMaxLebar = 720.dp
}

val LocalOwnerBerandaColors = staticCompositionLocalOf { LightOwnerBerandaColors }

@Composable
internal fun rememberOwnerBerandaColors(): OwnerBerandaColorTokens {
    val provided = LocalOwnerBerandaColors.current
    return if (provided.isDark || isSystemInDarkTheme()) DarkOwnerBerandaColors else provided
}

internal fun berandaTextStyle(
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fontWeight: FontWeight = FontWeight.Normal,
    color: Color = Color.Unspecified,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    tabularNumbers: Boolean = false,
): TextStyle = TextStyle(
    fontFamily = PlusJakartaSans,
    fontSize = fontSize,
    lineHeight = lineHeight,
    fontWeight = fontWeight,
    color = color,
    letterSpacing = letterSpacing,
    fontFeatureSettings = if (tabularNumbers) "tnum" else null,
)

@Composable
internal fun BerandaSystemBarAppearance(colors: OwnerBerandaColorTokens) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findOwnerActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !colors.isDark
            controller.isAppearanceLightNavigationBars = !colors.isDark
        }
    }
}

private tailrec fun Context.findOwnerActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findOwnerActivity()
    else -> null
}
