package id.dagara.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.KawanSans
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.RadiusControl
import id.dagara.app.ui.theme.SurfaceWhite

/**
 * Forced exit / suspended screen displayed on HTTP 403 `TENANT_SUSPENDED` or `MEMBERSHIP_DISABLED`.
 */
@Composable
fun AccountSuspendedScreen(
    code: String,
    message: String,
    onBackToLogin: () -> Unit,
) {
    BackHandler(enabled = true) {}

    val title = when (code) {
        ApiErrorCodes.TENANT_SUSPENDED -> "Usaha Ditangguhkan"
        ApiErrorCodes.MEMBERSHIP_DISABLED -> "Akses Akun Dinonaktifkan"
        else -> "Akses Dihentikan"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceWhite)
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 390.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(FieldErrorColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Block,
                    contentDescription = null,
                    tint = FieldErrorColor,
                    modifier = Modifier.size(36.dp),
                )
            }

            Text(
                text = title,
                fontFamily = KawanSans,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Ink,
                textAlign = TextAlign.Center,
            )

            Text(
                text = message.ifBlank {
                    "Akses usaha atau keanggotaan Anda saat ini tidak aktif."
                },
                fontFamily = KawanSans,
                fontSize = 14.sp,
                color = Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("account-suspended-message"),
            )

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = onBackToLogin,
                shape = RoundedCornerShape(RadiusControl),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Brand,
                    contentColor = OnBrand,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("account-suspended-login-btn"),
            ) {
                Text(
                    text = "Kembali ke Login",
                    fontFamily = KawanSans,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
