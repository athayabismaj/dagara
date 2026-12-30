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
