package id.dagara.app.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import id.dagara.app.ui.theme.DagaraTheme

@Preview(name = "Login - Phone", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PhoneLoginPreview() {
    AuthPreviewTheme { LoginPreviewContent() }
}

@Preview(name = "Login - Tablet", widthDp = 1024, heightDp = 768, showBackground = true)
@Composable
fun TabletLoginPreview() {
    AuthPreviewTheme { LoginPreviewContent() }
}

@Preview(name = "Login - Phone Alert Error", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PhoneAlertLoginPreview() {
    AuthPreviewTheme {
        LoginContent(
            state = LoginUiState(
                loginMode = LoginMode.OWNER,
                initialUsername = "owner@usaha.id",
                initialPassword = "salah",
                failureMessage = LoginValidatorAndErrorMapper.FAILURE_OWNER_CREDENTIALS,
            ),
            onLogin = { _, _ -> },
            onForgot = {},
            onRetry = {}
        )
    }
}

@Preview(name = "Login - Phone Field Errors", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PhoneKeyboardLoginPreview() {
    AuthPreviewTheme {
        LoginContent(
            state = LoginUiState(
                loginMode = LoginMode.OWNER,
                initialUsername = "owner@usaha",
                initialPassword = "",
                usernameError = LoginValidatorAndErrorMapper.ERROR_INVALID_EMAIL,
                passwordError = LoginValidatorAndErrorMapper.ERROR_REQUIRED,
            ),
            onLogin = { _, _ -> },
            onForgot = {},
            onRetry = {}
        )
    }
}

@Preview(name = "Login - Tablet Portrait", widthDp = 800, heightDp = 1280, showBackground = true)
@Composable
fun TabletPortraitLoginPreview() {
    AuthPreviewTheme { LoginPreviewContent() }
}

@Preview(name = "PIN - Phone", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PhonePinPreview() {
    AuthPreviewTheme { PinPreviewContent() }
}

@Preview(name = "PIN - Tablet", widthDp = 1280, heightDp = 800, showBackground = true)
@Composable
fun TabletPinPreview() {
    AuthPreviewTheme { PinPreviewContent() }
}

@Preview(name = "PIN - Tablet Portrait", widthDp = 800, heightDp = 1280, showBackground = true)
@Composable
fun TabletPortraitPinPreview() {
    AuthPreviewTheme { PinPreviewContent() }
}

@Preview(name = "PIN Terkunci - Phone", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PhonePinLockedPreview() {
    AuthPreviewTheme { PinLockedPreviewContent() }
}

@Preview(name = "PIN Terkunci - Tablet", widthDp = 1024, heightDp = 768, showBackground = true)
@Composable
fun TabletPinLockedPreview() {
    AuthPreviewTheme { PinLockedPreviewContent() }
}

@Preview(name = "PIN Terkunci - Tablet Portrait", widthDp = 800, heightDp = 1280, showBackground = true)
@Composable
fun TabletPortraitPinLockedPreview() {
    AuthPreviewTheme { PinLockedPreviewContent() }
}

@Composable
private fun AuthPreviewTheme(content: @Composable () -> Unit) {
    DagaraTheme { content() }
}

@Composable
private fun LoginPreviewContent() {
    LoginContent(
        state = LoginUiState(initialPassword = "katasandi"),
        onLogin = { _, _ -> },
        onForgot = {},
        onRetry = {}
    )
}

@Composable
private fun PinPreviewContent() {
    PinScreen(
        state = PinUiState(pin = "123"),
        onDigit = {},
        onBackspace = {},
        onComplete = {},
        onSwitchAccount = {}
    )
}

@Composable
private fun PinLockedPreviewContent() {
    PinScreen(
        state = PinUiState(
            userName = "budi",
            initials = "BU",
            isLockedOut = true,
            lockoutSecondsRemaining = 26L
        ),
        onDigit = {},
        onBackspace = {},
        onComplete = {},
        onSwitchAccount = {}
    )
}
