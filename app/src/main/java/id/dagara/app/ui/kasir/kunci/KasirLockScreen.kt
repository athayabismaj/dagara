package id.dagara.app.ui.kasir.kunci

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.validation.CredentialValidator
import id.dagara.app.ui.auth.ForgotPinEntryState
import id.dagara.app.ui.auth.QuickPinLockUiState
import id.dagara.app.ui.auth.buildPinUserInitials
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

/** Layar kunci kasir. PIN 6 angka langsung diperiksa; PIN lama 4–5 angka dibuka dengan tombol "Buka". */
@Composable
internal fun KasirLockScreen(
    userName: String,
    lock: QuickPinLockUiState,
    onPinChange: (String) -> Unit,
    onUnlock: () -> Unit,
    onForgotPin: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    forgotPin: ForgotPinEntryState = ForgotPinEntryState(),
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val isEnabled = !lock.isUnlocking && !lock.isLockedOut
    val maxLength = CredentialValidator.PIN_MAX_LENGTH
    BoxWithConstraints(
        modifier = modifier.fillMaxSize().background(colors.latar).safeDrawingPadding().testTag("kunci-layar"),
        contentAlignment = Alignment.Center,
    ) {
        val keyStep = when {
            maxHeight >= 760.dp -> 84.dp
            maxHeight >= 680.dp -> 70.dp
            else -> 60.dp
        }
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(modifier = Modifier.size(44.dp).background(colors.avatar, CircleShape), contentAlignment = Alignment.Center) {
                Text(buildPinUserInitials(userName), style = berandaTextStyle(14.sp, 20.sp, FontWeight.Bold, colors.teks))
            }
            Text(
                text = userName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = berandaTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teks),
                modifier = Modifier.padding(top = 10.dp).widthIn(max = 300.dp),
            )
            Text(
                text = "Masukkan PIN",
                style = berandaTextStyle(22.sp, 30.sp, FontWeight.Bold, colors.teks),
                modifier = Modifier.padding(top = 20.dp, bottom = 16.dp).semantics { heading() },
            )
            LockDots(filled = lock.pinInput.length, total = maxLength, colors = colors)
            LockMessage(lock, colors)
            LockKeypad(
                pin = lock.pinInput,
                isEnabled = isEnabled,
                rowHeight = keyStep,
                onPinChange = { pin ->
                    onPinChange(pin)
                    if (pin.length == maxLength) onUnlock()
                },
                onUnlock = onUnlock,
                colors = colors,
            )
            Row(modifier = Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                LockLink(
                    label = when {
                        forgotPin.isRequestingCode -> "Mengirim kode…"
                        forgotPin.cooldownRemainingSeconds > 0 -> "Lupa PIN (${forgotPin.cooldownRemainingSeconds} detik)"
                        else -> "Lupa PIN"
                    },
                    isEnabled = !forgotPin.isRequestingCode,
                    color = colors.tautan,
                    testTag = "kunci-lupa-pin",
                    onClick = onForgotPin,
                )
                LockLink("Keluar", isEnabled = true, color = colors.teksKedua, testTag = "kunci-keluar", onClick = onLogout)
            }
        }
    }
}

@Composable
private fun LockDots(filled: Int, total: Int, colors: DagaraColorTokens) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "$filled dari $total angka terisi" }.testTag("kunci-titik"),
    ) {
        repeat(total) { index ->
            Box(
                modifier = Modifier.size(14.dp).then(
                    if (index < filled) Modifier.background(colors.teks, CircleShape) else Modifier.border(1.5.dp, colors.titikKosong, CircleShape),
                ),
            )
        }
    }
}

/** Tempatnya selalu ada supaya papan angka tidak bergeser saat pesannya muncul. */
@Composable
private fun LockMessage(lock: QuickPinLockUiState, colors: DagaraColorTokens) {
    val text = if (lock.isUnlocking) "Memeriksa PIN…" else lock.errorMessage.orEmpty()
    Box(modifier = Modifier.heightIn(min = 52.dp).widthIn(max = 320.dp), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            textAlign = TextAlign.Center,
            style = berandaTextStyle(14.sp, 20.sp, color = if (lock.isUnlocking) colors.teksKedua else colors.merah),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("kunci-pesan"),
        )
    }
}

@Composable
private fun LockKeypad(
    pin: String,
    isEnabled: Boolean,
    rowHeight: Dp,
    onPinChange: (String) -> Unit,
    onUnlock: () -> Unit,
    colors: DagaraColorTokens,
) {
    val canOpenOldPin = pin.length in CredentialValidator.PIN_MIN_LENGTH until CredentialValidator.PIN_MAX_LENGTH
    Column(modifier = Modifier.alpha(if (isEnabled) 1f else DISABLED_ALPHA)) {
        listOf("123", "456", "789").forEach { row ->
            Row { row.forEach { digit -> DigitKey(digit, pin, isEnabled, rowHeight, onPinChange, colors) } }
        }
        Row {
            if (canOpenOldPin) {
                LockKey("Buka", "kunci-buka", isEnabled, rowHeight, onUnlock) {
                    Text("Buka", style = berandaTextStyle(16.sp, 24.sp, FontWeight.SemiBold, colors.tautan))
                }
            } else {
                Spacer(modifier = Modifier.size(KEY_WIDTH, rowHeight))
            }
            DigitKey('0', pin, isEnabled, rowHeight, onPinChange, colors)
            LockKey("Hapus", "kunci-hapus", isEnabled && pin.isNotEmpty(), rowHeight, { onPinChange(pin.dropLast(1)) }) {
                Icon(OwnerIcons.BackspaceKey, contentDescription = null, tint = colors.teks, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun DigitKey(digit: Char, pin: String, isEnabled: Boolean, rowHeight: Dp, onPinChange: (String) -> Unit, colors: DagaraColorTokens) {
    val onClick = { if (pin.length < CredentialValidator.PIN_MAX_LENGTH) onPinChange(pin + digit) }
    LockKey(digit.toString(), "kunci-angka-$digit", isEnabled, rowHeight, onClick) {
        Text(digit.toString(), style = berandaTextStyle(28.sp, 34.sp, FontWeight.Medium, colors.teks))
    }
}

@Composable
private fun LockKey(
    label: String,
    testTag: String,
    isEnabled: Boolean,
    rowHeight: Dp,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Box(modifier = Modifier.size(KEY_WIDTH, rowHeight), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(minOf(rowHeight - 4.dp, KEY_MAX))
                .clip(CircleShape)
                .clickable(enabled = isEnabled, role = Role.Button, onClickLabel = label) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
                .semantics(mergeDescendants = true) { if (label == "Hapus") contentDescription = label }
                .testTag(testTag),
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

@Composable
private fun LockLink(label: String, isEnabled: Boolean, color: Color, testTag: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = isEnabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = berandaTextStyle(14.sp, 20.sp, FontWeight.SemiBold, color))
    }
}

private val KEY_WIDTH = 96.dp
private val KEY_MAX = 72.dp
private const val DISABLED_ALPHA = 0.45f

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun KasirLockScreenPreview() {
    DagaraTheme {
        KasirLockScreen("Budi Santoso", QuickPinLockUiState(isScreenLocked = true, pinInput = "123"), {}, {}, {}, {})
    }
}
