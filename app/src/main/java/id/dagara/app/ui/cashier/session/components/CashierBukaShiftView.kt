package id.dagara.app.ui.cashier.session.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.checkout.components.PosMetrics
import id.dagara.app.ui.checkout.components.PosTypography
import id.dagara.app.ui.common.AppBranding
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.OwnerVectorIcon
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerCardBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite

private val BukaShiftSelectedBorder = Color(0xFF93C5AC)

private val OpeningCashPresets = listOf(
    "100000" to "Rp 100 rb",
    "200000" to "Rp 200 rb",
    "300000" to "Rp 300 rb",
    "500000" to "Rp 500 rb",
)

/**
 * Form buka shift kasir bergaya SaaS dengan pilihan nominal awal cepat (border berwarna saat terpilih).
 */
@Composable
fun CashierBukaShiftView(
    cashierName: String,
    terminalName: String = AppBranding.UNREGISTERED_TERMINAL_LABEL,
    openingCashInput: String,
    onOpeningCashChanged: (String) -> Unit,
    onOpenSession: () -> Unit,
    isSubmitting: Boolean = false,
    errorMessage: String? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(PosMetrics.CardRadius),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, OwnerCardBorder),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(OwnerPageBg),
                    contentAlignment = Alignment.Center
                ) {
                    OwnerVectorIcon(
                        imageVector = OwnerIcons.Wallet,
                        tint = OwnerGreenInk,
                        size = 20.dp
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Buka Shift Kasir",
                        style = PosTypography.section(OwnerTextPrimary)
                    )
                    Text(
                        text = "$terminalName · Kasir: $cashierName",
                        style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
                    )
                }
            }

            HorizontalDivider(color = OwnerDivider, thickness = 1.dp)

            val isError = errorMessage != null
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Modal awal di laci kasir",
                    style = PosTypography.bodyMedium(OwnerTextPrimary)
                )

                OutlinedTextField(
                    value = openingCashInput,
                    onValueChange = onOpeningCashChanged,
                    placeholder = {
                        Text(
                            text = "0",
                            style = ownerTextStyle(
                                fontSize = 20.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = OwnerTextMuted,
                                tabularNumbers = true
                            )
                        )
                    },
                    leadingIcon = {
                        Text(
                            text = "Rp",
                            style = PosTypography.section(if (isError) FieldErrorColor else OwnerTextMuted),
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp)
                        )
                    },
                    textStyle = ownerTextStyle(
                        fontSize = 20.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = OwnerTextPrimary,
                        tabularNumbers = true
                    ),
                    isError = isError,
                    supportingText = {
                        Text(
                            text = errorMessage ?: "Hitung fisik uang tunai di laci sebelum membuka shift.",
                            style = PosTypography.caption(
                                color = if (isError) FieldErrorColor else OwnerTextMuted,
                                fontWeight = FontWeight.Normal
                            )
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open-shift-cash-input"),
                    singleLine = true,
                    shape = RoundedCornerShape(PosMetrics.ControlRadius),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SurfaceWhite,
                        unfocusedContainerColor = OwnerPageBg,
                        focusedBorderColor = Brand,
                        unfocusedBorderColor = OwnerCardBorder,
                        errorBorderColor = FieldErrorColor
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OpeningCashPresets.forEach { (amount, label) ->
                        val isSelected = openingCashInput == amount
                        Surface(
                            onClick = { onOpeningCashChanged(amount) },
                            shape = RoundedCornerShape(PosMetrics.ControlRadius),
                            color = SurfaceWhite,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) BukaShiftSelectedBorder else OwnerCardBorder
                            ),
                            shadowElevation = 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .height(PosMetrics.MinTouchTarget)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = PosTypography.caption(
                                        color = if (isSelected) OwnerGreenInk else OwnerTextPrimary,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onOpenSession,
                enabled = !isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(PosMetrics.MinTouchTarget)
                    .testTag("open-shift-submit-btn"),
                shape = RoundedCornerShape(PosMetrics.ControlRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Brand,
                    contentColor = OnBrand,
                    disabledContainerColor = ChipBg,
                    disabledContentColor = OwnerTextMuted
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        color = OnBrand,
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Membuka Shift...",
                        style = PosTypography.bodyMedium(Color.Unspecified).copy(fontWeight = FontWeight.SemiBold)
                    )
                } else {
                    Text(
                        text = "Buka Shift & Mulai Transaksi",
                        style = PosTypography.bodyMedium(Color.Unspecified).copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}
