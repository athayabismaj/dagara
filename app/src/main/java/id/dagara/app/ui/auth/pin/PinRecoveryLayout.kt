package id.dagara.app.ui.auth.pin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.auth.AuthAdaptiveBrandLayout
import id.dagara.app.ui.auth.AuthConditionalScrollContainer
import id.dagara.app.ui.auth.LoginDimens
import id.dagara.app.ui.auth.components.ForgotPasswordStepIndicator
import id.dagara.app.ui.auth.loginTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

/**
 * Kerangka Lupa PIN. HP memakai wadah atas yang sama dengan halaman PIN; tablet memakai panel merek yang sama dengan halaman masuk.
 * Isinya bisa digulir saat papan ketik HP terbuka.
 */
@Composable
internal fun PinRecoveryLayout(
    step: Int,
    title: String,
    subtitle: AnnotatedString,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    form: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(colors.latar)) {
        if (maxWidth >= LoginDimens.batasTablet) {
            AuthAdaptiveBrandLayout(
                brandHeadline = "Tenang, akunmu tetap aman.",
                colors = colors,
                toast = null,
                onDismissToast = {},
                reduceMotion = reduceMotion,
            ) {
                ForgotPasswordStepIndicator(currentStep = step, totalSteps = RECOVERY_STEPS, colors = colors)
                Spacer(modifier = Modifier.height(16.dp))
                RecoveryTitle(title, subtitle, isTablet = true, colors = colors)
                Spacer(modifier = Modifier.height(20.dp))
                form()
            }
        } else {
            DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)
            PhoneRecovery(step, title, subtitle, colors, form)
        }
    }
}

@Composable
private fun PhoneRecovery(
    step: Int,
    title: String,
    subtitle: AnnotatedString,
    colors: DagaraColorTokens,
    form: @Composable ColumnScope.() -> Unit,
) {
    val top = WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top)
    val sides = WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal)
    Column(modifier = Modifier.fillMaxSize()) {
        // Di luar bagian yang digulir, supaya isian tidak lewat di belakang status bar.
        Box(modifier = Modifier.pinHeaderSurface(colors).windowInsetsPadding(top))
        AuthConditionalScrollContainer(modifier = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().imePadding()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.pinHeaderSurface(colors).windowInsetsPadding(sides).padding(horizontal = 20.dp).testTag("forgot-pin-header")) {
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = HEADER_HEIGHT),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PinHeaderLogo(colors)
                        ForgotPasswordStepIndicator(currentStep = step, totalSteps = RECOVERY_STEPS, colors = colors)
                    }
                    RecoveryTitle(title, subtitle, isTablet = false, colors = colors, modifier = Modifier.padding(top = 16.dp, bottom = 20.dp))
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.garisHeader))
                Column(modifier = Modifier.fillMaxWidth().windowInsetsPadding(sides).padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 30.dp), content = form)
            }
        }
    }
}

@Composable
private fun RecoveryTitle(title: String, subtitle: AnnotatedString, isTablet: Boolean, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = if (isTablet) {
                loginTextStyle(32.sp, 40.sp, FontWeight.Bold, colors.teks, (-0.02).em)
            } else {
                loginTextStyle(24.sp, 32.sp, FontWeight.Bold, colors.teks, (-0.02).em)
            },
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = subtitle,
            style = loginTextStyle(14.sp, 20.sp, color = colors.teksKedua),
            modifier = Modifier.testTag("forgot-pin-subtitle"),
        )
    }
}

private const val RECOVERY_STEPS = 2

@Preview(name = "HP", widthDp = 390, heightDp = 844)
@Preview(name = "Tablet mendatar", widthDp = 1180, heightDp = 820)
@Composable
private fun PinRecoveryLayoutPreview() {
    DagaraTheme {
        PinRecoveryLayout(1, "Masukkan kode", AnnotatedString("Dikirim ke h•••@usaha.id."), rememberDagaraColors(), reduceMotion = true) {
            Text("Kode 6 angka")
        }
    }
}
