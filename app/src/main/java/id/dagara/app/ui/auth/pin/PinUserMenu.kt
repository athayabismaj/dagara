package id.dagara.app.ui.auth.pin

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.auth.loginTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens

/** Nama pengguna di kanan atas. Nama panjang dipotong dengan tiga titik. */
@Composable
internal fun PinUserButton(
    userName: String,
    isMenuOpen: Boolean,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val turn by animateFloatAsState(if (isMenuOpen) 180f else 0f, if (reduceMotion) snap() else tween(150), label = "pin-menu-arrow")
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .background(colors.permukaan)
            .border(1.dp, colors.garisKolom, CircleShape)
            .clickable(role = Role.Button, onClickLabel = "buka menu pengguna", onClick = onClick)
            .semantics(mergeDescendants = true) { stateDescription = if (isMenuOpen) "Menu terbuka" else "Menu tertutup" }
            .heightIn(min = 40.dp)
            .padding(start = 16.dp, end = 11.dp)
            .testTag("pin-user-button"),
    ) {
        Text(
            text = userName,
            style = loginTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        StrokeIcon(CHEVRON, colors.teks, 2.2f, Modifier.size(18.dp).rotate(turn))
    }
}

/** HP ini hanya menyimpan satu akun, jadi isinya pengguna sekarang, masuk dengan akun lain, dan Keluar. */
@Composable
internal fun PinUserMenu(
    userName: String,
    roleLabel: String,
    colors: DagaraColorTokens,
    onStay: () -> Unit,
    onSwitchAccount: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .width(272.dp)
            .shadow(12.dp, shape)
            .background(colors.permukaan, shape)
            .border(1.dp, colors.garisKolom, shape)
            .padding(6.dp)
            .semantics { paneTitle = "Menu pengguna" }
            .testTag("pin-user-menu"),
    ) {
        MenuRow("pin-menu-current-user", onStay, Modifier.semantics { selected = true }) {
            MenuLabel(userName, colors.teks, Modifier.weight(1f))
            Text(roleLabel, style = loginTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksKedua), maxLines = 1)
            StrokeIcon(CHECK, colors.hijau, 2.6f, Modifier.size(20.dp))
        }
        MenuRow("pin-switch-account-option", onSwitchAccount) { MenuLabel("Masuk dengan akun lain", colors.teks, Modifier.weight(1f)) }
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().height(1.dp).background(colors.garis))
        MenuRow("pin-logout-option", onLogout) {
            StrokeIcon(LEAVE, colors.merah, 2.1f, Modifier.size(20.dp))
            MenuLabel("Keluar", colors.merah, Modifier.weight(1f))
        }
    }
}

@Composable
private fun MenuRow(testTag: String, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp)
            .testTag(testTag),
        content = content,
    )
}

@Composable
private fun MenuLabel(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = loginTextStyle(15.sp, 20.sp, FontWeight.SemiBold, color),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Lapisan tak terlihat di belakang menu: ketukan di luar hanya menutup menu dan tidak mengetik angka. */
@Composable
internal fun PinMenuScrim(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clickable(interactionSource = null, indication = null, onClick = onDismiss)
            .semantics { contentDescription = "Tutup menu" }
            .testTag("pin-menu-scrim"),
    )
}

@Composable
internal fun PinDeleteKeyIcon(color: Color, modifier: Modifier = Modifier) = StrokeIcon(DELETE, color, 2.1f, modifier, viewBox = 28f)

/** Ikon garis dari desain. Tebal garisnya memakai ukuran gambar asli ([viewBox]), sama dengan di desain. */
@Composable
private fun StrokeIcon(paths: List<String>, color: Color, strokeWidth: Float, modifier: Modifier = Modifier, viewBox: Float = 24f) {
    val shapes = remember(paths) { paths.map { PathParser().parsePathString(it).toPath() } }
    Canvas(modifier = modifier) {
        val ratio = size.width / viewBox
        val stroke = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(ratio, ratio, Offset.Zero) }) { shapes.forEach { drawPath(it, color, style = stroke) } }
    }
}

private val CHEVRON = listOf("m6.5 9.5 5.5 5.5 5.5-5.5")
private val CHECK = listOf("m5 12.5 4.5 4.5L19 7.5")
private val LEAVE = listOf("M14 4.5H7A2.5 2.5 0 0 0 4.5 7v10A2.5 2.5 0 0 0 7 19.5h7", "M10.5 12h9.5", "m16.5 8 4 4-4 4")
private val DELETE = listOf(
    "M10.2 6.5H22a2.5 2.5 0 0 1 2.5 2.5v10a2.5 2.5 0 0 1-2.5 2.5H10.2a2 2 0 0 1-1.5-.7L3.5 14l5.2-6.8a2 2 0 0 1 1.5-.7Z",
    "m13.5 11 6 6",
    "m19.5 11-6 6",
)
