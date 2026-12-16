package id.dagara.app.ui.auth.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.auth.ForgotPasswordValidatorAndErrorMapper
import id.dagara.app.ui.auth.PasswordStrengthLevel
import id.dagara.app.ui.auth.loginTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.LightDagaraColors

private val StrengthFairBarColor = Color(0xFFE8A33D)

@Composable
fun PasswordStrengthMeter(
    password: String,
    hasFieldError: Boolean,
    colors: DagaraColorTokens = LightDagaraColors,
    reduceMotion: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val level = ForgotPasswordValidatorAndErrorMapper.evaluatePasswordStrength(password)
    if (level == PasswordStrengthLevel.NONE) return

    val activeBars = when (level) {
        PasswordStrengthLevel.NONE -> 0
        PasswordStrengthLevel.WEAK -> 1
        PasswordStrengthLevel.FAIR -> 2
        PasswordStrengthLevel.STRONG -> 3
    }
    val activeBarColor = when (level) {
        PasswordStrengthLevel.NONE -> colors.garisKolom
        PasswordStrengthLevel.WEAK -> colors.salah
        PasswordStrengthLevel.FAIR -> StrengthFairBarColor
        PasswordStrengthLevel.STRONG -> colors.fokus
    }
    val labelColor = when (level) {
        PasswordStrengthLevel.NONE -> colors.teksKedua
        PasswordStrengthLevel.WEAK -> colors.salah
        PasswordStrengthLevel.FAIR -> colors.teksPeringatan
        PasswordStrengthLevel.STRONG -> colors.fokus
    }
    val showSuggestion = !hasFieldError &&
        level == PasswordStrengthLevel.FAIR &&
        ForgotPasswordValidatorAndErrorMapper.shouldSuggestDigitOrSymbol(password)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("forgot-password-strength-meter"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (index in 0 until 3) {
                val barTarget = if (index < activeBars) activeBarColor else colors.garisKolom
                val animatedBar by animateColorAsState(
                    targetValue = barTarget,
                    animationSpec = tween(durationMillis = if (reduceMotion) 0 else 250),
                    label = "strength_bar_$index",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(animatedBar),
                )
            }

            if (!hasFieldError) {
                val animatedLabelColor by animateColorAsState(
                    targetValue = labelColor,
                    animationSpec = tween(durationMillis = if (reduceMotion) 0 else 250),
                    label = "strength_label_color",
                )
                Text(
                    text = level.label,
                    style = loginTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = animatedLabelColor,
                    ).copy(textAlign = TextAlign.End),
                    modifier = Modifier
                        .widthIn(min = 44.dp)
                        .testTag("forgot-password-strength-label"),
                )
            }
        }

        if (showSuggestion) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Saran: tambahkan angka atau simbol agar lebih kuat.",
                style = loginTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.teksKedua,
                ),
                modifier = Modifier.testTag("forgot-password-strength-tip"),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun PasswordStrengthMeterPreview() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PasswordStrengthMeter(password = "abc", hasFieldError = false)
        PasswordStrengthMeter(password = "abcdefgh", hasFieldError = false)
        PasswordStrengthMeter(password = "Tokoku2026!", hasFieldError = false)
    }
}
