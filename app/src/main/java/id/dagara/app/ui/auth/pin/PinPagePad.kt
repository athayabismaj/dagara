package id.dagara.app.ui.auth.pin

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.auth.PIN_LONG_PRESS_CLEAR_MS
import id.dagara.app.ui.auth.loginTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import kotlinx.coroutines.delay

@Immutable
internal data class PinPadSize(val keyHeight: Dp, val gap: Dp) {
    val height: Dp get() = keyHeight * 4 + gap * 3
}

/** Papan angka 1–9, C (atau sidik jari selama belum ada angka), 0, dan hapus. */
@Composable
internal fun PinPad(
    state: PinPageState,
    size: PinPadSize,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onDigit: (Char) -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    onBiometric: (() -> Unit)? = null,
) {
    val isEnabled = state.canType
    val ink = if (state.isLocked) colors.angkaTerkunci else colors.teks
    val key: @Composable RowScope.(PadKeyLook, () -> Unit, @Composable () -> Unit) -> Unit = { look, onPress, content ->
        PadKey(look, size.keyHeight, isEnabled, colors, reduceMotion, onPress, content)
    }
    val digit: @Composable RowScope.(Char) -> Unit = { char ->
        key(PadKeyLook("$char", "pin-key-$char", if (state.isLocked) null else colors.permukaan, colors.garis), { onDigit(char) }) {
            Text("$char", style = loginTextStyle(26.sp, 32.sp, FontWeight.SemiBold, ink, tabularNumbers = true))
        }
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(size.gap),
        modifier = modifier.fillMaxWidth().alpha(if (state.isBusy) PIN_DIMMED_ALPHA else 1f).testTag("pin-keypad"),
    ) {
        listOf("123", "456", "789").forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(size.gap)) { row.forEach { digit(it) } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(size.gap)) {
            if (onBiometric != null && state.filled == 0 && isEnabled) {
                key(PadKeyLook("Buka kunci dengan sidik jari", "pin-biometric-button", isFiredOnRelease = true), onBiometric) {
                    Icon(Icons.Outlined.Fingerprint, contentDescription = null, tint = colors.hijau, modifier = Modifier.size(30.dp))
                }
            } else {
                key(PadKeyLook("Hapus semua", "pin-key-clear"), onClear) {
                    Text("C", style = loginTextStyle(26.sp, 32.sp, FontWeight.SemiBold, ink))
                }
            }
            digit('0')
            key(PadKeyLook("Hapus", "pin-key-backspace", onHold = onClear), onDelete) { PinDeleteKeyIcon(ink, Modifier.size(28.dp)) }
        }
    }
}

@Immutable
private data class PadKeyLook(
    val label: String,
    val testTag: String,
    val background: Color? = null,
    val border: Color? = null,
    val isFiredOnRelease: Boolean = false,
    val onHold: (() -> Unit)? = null,
)

/**
 * Tombol papan angka. Angkanya masuk saat jari menyentuh layar, bukan saat diangkat, dan setiap jari dihitung sendiri, jadi
 * mengetik cepat dengan dua ibu jari tidak kehilangan angka.
 */
@Composable
private fun RowScope.PadKey(
    look: PadKeyLook,
    height: Dp,
    isEnabled: Boolean,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onPress: () -> Unit,
    content: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val press by rememberUpdatedState {
        if (!reduceMotion) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onPress()
    }
    val hold by rememberUpdatedState(look.onHold)
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.97f else 1f,
        animationSpec = if (reduceMotion) snap() else tween(120),
        label = "pin-key",
    )
    LaunchedEffect(isPressed) {
        if (!isPressed || hold == null) return@LaunchedEffect
        delay(PIN_LONG_PRESS_CLEAR_MS)
        hold?.invoke()
    }
    val shape = RoundedCornerShape(14.dp)
    val background = if (isPressed) colors.tombolAngkaTekan else look.background ?: Color.Transparent
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .weight(1f)
            .height(height)
            .testTag(look.testTag)
            .clearAndSetSemantics {
                contentDescription = look.label
                role = Role.Button
                if (!isEnabled) {
                    disabled()
                    return@clearAndSetSemantics
                }
                onClick { press(); true }
                if (look.onHold != null) onLongClick("Hapus semua") { hold?.invoke(); true }
            }
            .pointerInput(isEnabled, look.isFiredOnRelease) {
                isPressed = false
                if (!isEnabled) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val changes = awaitPointerEvent().changes
                        val wasPressed = isPressed
                        changes.filter { it.changedToDown() }.forEach {
                            it.consume()
                            if (!look.isFiredOnRelease) press()
                        }
                        isPressed = changes.any { it.pressed }
                        val isReleasedInside = changes.all { !it.pressed && !it.isConsumed } &&
                            changes.all { it.position.x in 0f..size.width.toFloat() && it.position.y in 0f..size.height.toFloat() }
                        if (look.isFiredOnRelease && wasPressed && isReleasedInside) press()
                    }
                }
            }
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .background(background, shape)
            .then(if (look.border != null) Modifier.border(1.dp, look.border, shape) else Modifier),
    ) { content() }
}
