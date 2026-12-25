package id.dagara.app.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import id.dagara.app.ui.theme.DagaraColorTokens

@Composable
internal fun PinSwitchAccountConfirmDialog(
    colors: DagaraColorTokens,
    guardInfo: PinLogoutGuardInfo,
    onDismiss: () -> Unit,
    onConfirmLogout: () -> Unit,
) {
    val hasWarnings = guardInfo.openCashSessionsCount > 0 || guardInfo.unsyncedDataCount > 0 ||
        guardInfo.uncertainOrdersCount > 0

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .testTag("pin-switch-account-dialog"),
            shape = RoundedCornerShape(16.dp),
            color = colors.permukaan,
            border = BorderStroke(1.dp, colors.garis),
            shadowElevation = 12.dp,
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "Keluar dan masuk dengan akun lain?",
                    style = loginTextStyle(
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.teks,
                    ),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Kamu akan keluar dari akun ini dan kembali ke halaman masuk.",
                    style = loginTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = colors.teksKedua,
                    ),
                )

                if (hasWarnings) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.latarKuning)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (guardInfo.openCashSessionsCount > 0) {
                            val shiftMessage = if (guardInfo.openCashSessionsCount == 1) {
                                "• Masih ada 1 shift kasir yang sedang terbuka."
                            } else {
                                "• Masih ada ${guardInfo.openCashSessionsCount} shift kasir yang sedang terbuka."
                            }
                            Text(
                                text = shiftMessage,
                                style = loginTextStyle(
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.teksPeringatan,
                                ),
                            )
                        }
                        if (guardInfo.uncertainOrdersCount > 0) {
                            Text(
                                text = "• Masih ada ${guardInfo.uncertainOrdersCount} pesanan yang belum pasti tersimpan. " +
                                    "Masukkan PIN lalu periksa dulu di Kasir. Hanya akun kamu yang bisa melanjutkannya.",
                                style = loginTextStyle(
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.teksPeringatan,
                                ),
                            )
                        }
                        if (guardInfo.unsyncedDataCount > 0) {
                            Text(
                                text = "• Ada ${guardInfo.unsyncedDataCount} data belum terkirim. Data tetap tersimpan aman di perangkat ini.",
                                style = loginTextStyle(
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.teksPeringatan,
                                ),
                            )
                        }
                        if (guardInfo.hasTenantIsolationData) {
                            Text(
                                text = "• Data usaha ini tetap terpisah bila kamu masuk ke usaha lain.",
                                style = loginTextStyle(
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = colors.teksPeringatan,
                                ),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(LoginDimens.sudutTombol),
                        border = BorderStroke(1.dp, colors.garisKolom),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = colors.teks,
                            containerColor = Color.Transparent,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("pin-switch-account-cancel"),
                    ) {
                        Text(
                            text = "Batal",
                            style = loginTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.teks,
                            ),
                        )
                    }

                    Button(
                        onClick = onConfirmLogout,
                        shape = RoundedCornerShape(LoginDimens.sudutTombol),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.tombol,
                            contentColor = colors.teksTombol,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("pin-switch-account-confirm"),
                    ) {
                        Text(
                            text = if (hasWarnings) "Tetap keluar" else "Keluar",
                            style = loginTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.teksTombol,
                            ),
                        )
                    }
                }
            }
        }
    }
}
