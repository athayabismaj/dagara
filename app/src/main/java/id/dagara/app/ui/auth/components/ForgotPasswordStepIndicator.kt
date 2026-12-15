package id.dagara.app.ui.auth.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.auth.loginTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.LightDagaraColors

@Composable
fun ForgotPasswordStepIndicator(
    currentStep: Int,
    totalSteps: Int = 3,
    colors: DagaraColorTokens = LightDagaraColors,
    modifier: Modifier = Modifier,
) {
    val safeStep = currentStep.coerceIn(1, totalSteps)
    Row(
        modifier = modifier
            .semantics(mergeDescendants = true) {
                contentDescription = "Langkah $safeStep dari $totalSteps"
            }
            .testTag("forgot-password-step-indicator"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (stepIndex in 1..totalSteps) {
            val isActiveOrPassed = stepIndex <= safeStep
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(if (isActiveOrPassed) colors.fokus else colors.garisKolom),
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = "Langkah $safeStep dari $totalSteps",
            style = loginTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = colors.teksKedua,
            ),
        )
    }
}

@Preview(showBackground = true)
@Composable
fun ForgotPasswordStepIndicatorPreview() {
    ForgotPasswordStepIndicator(currentStep = 2, totalSteps = 3)
}
