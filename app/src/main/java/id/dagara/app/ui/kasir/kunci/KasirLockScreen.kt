package id.dagara.app.ui.kasir.kunci

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.ui.auth.ForgotPinEntryState
import id.dagara.app.ui.auth.QuickPinLockUiState
import id.dagara.app.ui.auth.pin.PinPage
import id.dagara.app.ui.auth.pin.PinPageActions
import id.dagara.app.ui.auth.pin.PinPageMessage
import id.dagara.app.ui.auth.pin.PinPageState
import id.dagara.app.ui.auth.pin.pinErrorMessage
import id.dagara.app.ui.auth.pin.wrongPinMessage
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

/** Isi layar kunci kasir: halaman PIN yang sama dengan pemilik. */
@Composable
internal fun KasirLockScreen(
    userName: String,
    lock: QuickPinLockUiState,
    actions: PinPageActions,
    modifier: Modifier = Modifier,
    forgotPin: ForgotPinEntryState = ForgotPinEntryState(),
    colors: DagaraColorTokens = rememberDagaraColors(),
    systemBars: @Composable (hasDarkStatusIcons: Boolean) -> Unit = {},
    notice: @Composable BoxScope.(isTablet: Boolean) -> Unit = {},
) {
    Box(modifier = modifier.fillMaxSize().testTag("kunci-layar")) {
        PinPage(
            state = PinPageState(
                userName = userName,
                roleLabel = "Kasir",
                filled = lock.pinInput.length,
                message = lock.pageMessage(),
                notice = forgotPin.noticeMessage,
                lockedSeconds = lock.remainingLockSeconds,
                isChecking = lock.isUnlocking,
                isSendingCode = forgotPin.isRequestingCode,
                codeCooldownSeconds = forgotPin.cooldownRemainingSeconds,
            ),
            actions = actions,
            colors = colors,
            systemBars = systemBars,
            notice = notice,
        )
    }
}

private fun QuickPinLockUiState.pageMessage(): PinPageMessage? {
    val message = errorMessage ?: return null
    return if (errorCode == ApiErrorCodes.INVALID_PIN) wrongPinMessage(attemptsLeft) else pinErrorMessage(errorCode, message)
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun KasirLockScreenPreview() {
    DagaraTheme {
        KasirLockScreen("Kasir Pagi", QuickPinLockUiState(isScreenLocked = true, pinInput = "123"), PinPageActions())
    }
}
