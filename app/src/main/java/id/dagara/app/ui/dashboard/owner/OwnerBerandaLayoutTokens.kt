package id.dagara.app.ui.dashboard.owner

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.theme.PlusJakartaSans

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
