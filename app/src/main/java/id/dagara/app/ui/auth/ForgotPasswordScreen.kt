package id.dagara.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.FieldBorder
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.KawanSans
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.RadiusControl
import id.dagara.app.ui.theme.SurfaceWhite

@Composable
fun ForgotPasswordScreen(
    viewModel: AuthViewModel,
    initialEmail: String = "",
    onBackToLogin: () -> Unit,
) {
    val state by viewModel.forgotPasswordState.collectAsState()
    var email by rememberSaveable { mutableStateOf(initialEmail) }
    var otpCode by rememberSaveable { mutableStateOf("") }
    var newPassword by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.resetForgotPasswordState()
        }
    }

    val isLoading = state is ForgotPasswordState.Loading

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brand),
        contentAlignment = Alignment.TopCenter,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 390.dp)
                .fillMaxSize(),
        ) {
            val sheetMinHeight = (maxHeight - 216.dp).coerceAtLeast(0.dp)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(216.dp)
                        .clipToBounds(),
                ) {
                    RingsPattern(
                        radii = listOf(50.dp, 95.dp, 140.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .wrapContentSize(align = Alignment.TopEnd, unbounded = true)
                            .offset(x = 80.dp, y = (-80).dp)
                            .size(300.dp),
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 24.dp, vertical = 24.dp),
                    ) {
                        Text(
                            text = "Lupa Kata Sandi",
                            fontFamily = KawanSans,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = OnBrand,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Khusus akun Pemilik Usaha. Verifikasi kode OTP 6 digit dari email.",
                            fontFamily = KawanSans,
                            fontSize = 13.sp,
                            color = OnBrand.copy(alpha = 0.88f),
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = sheetMinHeight)
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(SurfaceWhite)
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    when (val current = state) {
                        is ForgotPasswordState.OtpStep -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(RadiusControl))
                                    .background(BrandTint)
                                    .padding(12.dp),
                            ) {
                                Text(
                                    text = current.notice,
                                    fontFamily = KawanSans,
                                    fontSize = 13.sp,
                                    color = Ink,
                                )
                            }

                            Text(
                                text = "Email: ${current.email}",
                                fontFamily = KawanSans,
                                fontSize = 13.sp,
                                color = Muted,
                            )

                            OutlinedTextField(
                                value = otpCode,
                                onValueChange = { input ->
                                    val filtered = input.filter(Char::isDigit).take(6)
                                    otpCode = filtered
                                },
                                label = { Text("Kode OTP 6 Digit") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.NumberPassword,
                                    imeAction = ImeAction.Next,
                                ),
                                shape = RoundedCornerShape(RadiusControl),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Brand,
                                    unfocusedBorderColor = FieldBorder,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("forgot-password-otp"),
                            )

                            OutlinedTextField(
                                value = newPassword,
                                onValueChange = { newPassword = it },
                                label = { Text("Kata Sandi Baru (min. 8 karakter)") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Next,
                                ),
                                shape = RoundedCornerShape(RadiusControl),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Brand,
                                    unfocusedBorderColor = FieldBorder,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("forgot-password-new"),
                            )

                            OutlinedTextField(
                                value = confirmPassword,
                                onValueChange = { confirmPassword = it },
                                label = { Text("Konfirmasi Kata Sandi Baru") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done,
                                ),
                                shape = RoundedCornerShape(RadiusControl),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Brand,
                                    unfocusedBorderColor = FieldBorder,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("forgot-password-confirm"),
                            )

                            if (!current.error.isNullOrBlank()) {
                                Text(
                                    text = current.error,
                                    color = FieldErrorColor,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.testTag("forgot-password-error"),
                                )
                            }

                            Button(
                                onClick = {
                                    viewModel.submitResetPasswordOtp(
                                        email = current.email,
                                        code = otpCode,
                                        newPassword = newPassword,
                                        confirmPassword = confirmPassword,
                                    )
                                },
                                enabled = !isLoading,
                                shape = RoundedCornerShape(RadiusControl),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Brand,
                                    contentColor = OnBrand,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("forgot-password-reset-submit"),
                            ) {
                                Text(
                                    text = "Simpan Kata Sandi Baru",
                                    fontFamily = KawanSans,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        is ForgotPasswordState.ResetSuccess -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(RadiusControl))
                                    .background(BrandTint)
                                    .padding(16.dp),
                            ) {
                                Text(
                                    text = current.message,
                                    fontFamily = KawanSans,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Ink,
                                )
                            }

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
                                    .testTag("forgot-password-done-login"),
                            ) {
                                Text(
                                    text = "Masuk Sekarang",
                                    fontFamily = KawanSans,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        else -> {
                            val errMsg = (current as? ForgotPasswordState.Error)?.message
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text("Email Pemilik Usaha") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Done,
                                ),
                                shape = RoundedCornerShape(RadiusControl),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Brand,
                                    unfocusedBorderColor = FieldBorder,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("forgot-password-email"),
                            )

                            if (!errMsg.isNullOrBlank()) {
                                Text(
                                    text = errMsg,
                                    color = FieldErrorColor,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.testTag("forgot-password-error"),
                                )
                            }

                            Button(
                                onClick = { viewModel.requestForgotPasswordOtp(email) },
                                enabled = !isLoading,
                                shape = RoundedCornerShape(RadiusControl),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Brand,
                                    contentColor = OnBrand,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("forgot-password-request-otp"),
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        color = OnBrand,
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Text(
                                        text = "Kirim Kode OTP",
                                        fontFamily = KawanSans,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    TextButton(
                        onClick = onBackToLogin,
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("forgot-password-back-login"),
                    ) {
                        Text(
                            text = "Kembali ke Login",
                            fontFamily = KawanSans,
                            fontWeight = FontWeight.Medium,
                            color = Ink,
                        )
                    }
                }
            }
        }
    }
}
