package id.dagara.app.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.type
import androidx.compose.ui.tooling.preview.Preview
import id.dagara.app.ui.theme.DagaraTheme

@Preview(name = "PIN - HP Terang (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PinEmptyDesignPreview() {
    DagaraTheme(darkTheme = false) {
        PinScreen(
            state = PinUiState(userName = "Hendra Wijaya", initials = "HW", pin = "123"),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {},
        )
    }
}

@Preview(name = "PIN - HP Gelap (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PinDarkPhonePreview() {
    DagaraTheme(darkTheme = true) {
        PinScreen(
            state = PinUiState(userName = "Hendra Wijaya", initials = "HW", pin = "123"),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {},
        )
    }
}

@Preview(name = "PIN - Tablet Terang (1180x820)", widthDp = 1180, heightDp = 820, showBackground = true)
@Composable
fun PinTabletDesignPreview() {
    DagaraTheme(darkTheme = false) {
        PinScreen(
            state = PinUiState(userName = "Hendra Wijaya", initials = "HW", pin = "123"),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {},
        )
    }
}

@Preview(name = "PIN - Error PIN Salah (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PinErrorDesignPreview() {
    DagaraTheme(darkTheme = false) {
        PinScreen(
            state = PinUiState(userName = "Hendra Wijaya", initials = "HW", error = "PIN salah. Sisa 2 percobaan."),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {},
        )
    }
}

@Preview(name = "PIN - Terkunci Ponsel (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PinLockedPhoneDesignPreview() {
    DagaraTheme(darkTheme = false) {
        PinScreen(
            state = PinUiState(
                userName = "Rani Putri",
                userRoleLabel = "Kasir",
                isOwner = false,
                initials = "RP",
                isLockedOut = true,
                lockoutSecondsRemaining = 45L,
                lockoutTotalSeconds = 60L,
            ),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {},
        )
    }
}

@Preview(name = "PIN - Terkunci Tablet (1180x820)", widthDp = 1180, heightDp = 820, showBackground = true)
@Composable
fun PinLockedTabletDesignPreview() {
    DagaraTheme(darkTheme = true) {
        PinScreen(
            state = PinUiState(
                userName = "Rani Putri",
                userRoleLabel = "Kasir",
                isOwner = false,
                initials = "RP",
                isLockedOut = true,
                lockoutSecondsRemaining = 45L,
                lockoutTotalSeconds = 60L,
            ),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {},
        )
    }
}

@Preview(name = "PIN - AppAlert Error (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun PinAlertErrorDesignPreview() {
    DagaraTheme(darkTheme = false) {
        PinScreen(
            state = PinUiState(
                alert = LoginAlertState(
                    type = AlertType.Error,
                    title = "Tidak dapat terhubung",
                    message = "Periksa koneksi internet.",
                    actionLabel = "Coba lagi",
                ),
            ),
            onDigit = {},
            onBackspace = {},
            onComplete = {},
            onSwitchAccount = {},
        )
    }
}
