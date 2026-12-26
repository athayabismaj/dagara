package id.dagara.app.ui.cashier.session.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.ShiftCashPart
import id.dagara.app.data.model.isEstimate
import id.dagara.app.data.printer.CashSessionSummaryFormatter
import id.dagara.app.ui.cash.CashReconciliationUiState
import id.dagara.app.ui.cash.shiftSummary
import id.dagara.app.ui.checkout.components.PosMetrics
import id.dagara.app.ui.checkout.components.PosTypography
import id.dagara.app.ui.checkout.components.UncertainOrdersReminder
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.components.AppSheetFooter
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerCardBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal

/**
 * Modal bottom sheet untuk rekonsiliasi fisik kas dan penutupan shift kasir.
 */
@Composable
fun ShiftClosureBottomSheetModal(
    onDismiss: () -> Unit,
    uiState: CashReconciliationUiState,
    cashAmount: String,
    notes: String,
    onCashChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onSubmit: () -> Unit,
    isSubmitting: Boolean,
    isError: Boolean = false,
    supportingText: String? = null,
) {
    val session = uiState.activeSession
    val isEstimate = session?.isEstimate == true
    val cash = uiState.shiftSummary()?.drawer
    val parsedClosingCash = remember(cashAmount) { parseWholeRupiahInput(cashAmount) }
    val cashDifference = remember(parsedClosingCash, uiState.systemCash) {
        parsedClosingCash?.subtract(uiState.systemCash)
    }

    AppSheetModal(
        title = "Rekonsiliasi & Tutup Shift",
        subtitle = "Cocokkan jumlah kas fisik di laci sebelum menutup sesi.",
        onDismiss = { if (!isSubmitting) onDismiss() },
        dismissOnClickOutside = !isSubmitting,
        maxPhoneHeightFraction = 0.85f,
        footer = { isTablet ->
            AppSheetFooter(
                isTablet = isTablet,
                primaryText = "Selesaikan & Tutup Shift",
                onPrimaryClick = onSubmit,
                secondaryText = "Kembali",
                onSecondaryClick = onDismiss,
                primaryEnabled = !isSubmitting && cashAmount.isNotBlank(),
                secondaryEnabled = !isSubmitting,
                isLoading = isSubmitting,
                primaryTestTag = "close-shift-submit-btn"
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            UncertainOrdersReminder(onLeave = onDismiss)
            ShiftDataNotice(uiState)
            HorizontalDivider(color = OwnerDivider, thickness = 1.dp)
                Surface(
                    shape = RoundedCornerShape(PosMetrics.ControlRadius),
                    color = OwnerPageBg,
                    border = BorderStroke(1.dp, OwnerCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isEstimate) "Perkiraan kas seharusnya" else "Ekspektasi kas sistem",
                                style = PosTypography.caption(OwnerTextMuted, FontWeight.Medium)
                            )
                            Text(
                                text = uiState.systemCash.toRupiahText(),
                                style = PosTypography.section(OwnerTextPrimary)
                            )
                        }

                        HorizontalDivider(color = OwnerDivider, thickness = 1.dp)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Kas awal: ${(session?.openingCash ?: BigDecimal.ZERO).toRupiahText()}",
                                style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
                            )
                            Text(
                                text = "Tunai: ${cash?.let { "+${it.cashSales.toRupiahText()}" } ?: "belum termuat"}",
                                style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
                            )
                        }
                        cash?.lines.orEmpty().filter { it.part != ShiftCashPart.OPENING && it.part != ShiftCashPart.CASH_SALES }.forEach { (part, amount) ->
                            Text(
                                text = "${part.label}: ${if (part.isOut) "-" else "+"}${amount.toRupiahText()}",
                                style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Kas fisik aktual di laci",
                            style = PosTypography.bodyMedium(OwnerTextPrimary)
                        )
                        Text(
                            text = "Samakan sistem",
                            style = PosTypography.caption(OwnerGreenInk, FontWeight.SemiBold),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    onCashChange(uiState.systemCash.toPlainString().substringBefore("."))
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(PosMetrics.ControlRadius))
                            .background(SurfaceWhite)
                            .border(
                                width = 1.dp,
                                color = if (isError) FieldErrorColor else OwnerCardBorder,
                                shape = RoundedCornerShape(PosMetrics.ControlRadius)
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Rp",
                                style = PosTypography.section(OwnerTextMuted),
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            BasicTextField(
                                value = cashAmount,
                                onValueChange = onCashChange,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = ownerTextStyle(
                                    fontSize = 20.sp,
                                    lineHeight = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = OwnerTextPrimary,
                                    tabularNumbers = true
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("close-shift-cash-input"),
                                decorationBox = { innerTextField ->
                                    if (cashAmount.isEmpty()) {
                                        Text(
                                            text = "Masukkan jumlah uang fisik",
                                            style = PosTypography.body(OwnerTextMuted)
                                        )
                                    }
                                    innerTextField()
                                }
                            )
                        }
                    }

                    if (supportingText != null) {
                        Text(
                            text = supportingText,
                            style = PosTypography.caption(FieldErrorColor, FontWeight.Medium)
                        )
                    }
                }

                val diffVal = cashDifference ?: BigDecimal.ZERO
                val isShortage = !isEstimate && cashAmount.isNotBlank() && diffVal < BigDecimal.ZERO
                val isExcess = !isEstimate && cashAmount.isNotBlank() && diffVal > BigDecimal.ZERO
                val diffBorder = when {
                    isShortage -> FieldErrorColor.copy(alpha = 0.45f)
                    isExcess -> OwnerAmberInk.copy(alpha = 0.45f)
                    cashAmount.isNotBlank() -> Brand.copy(alpha = 0.45f)
                    else -> OwnerBorder
                }
                val diffColor = when {
                    isShortage -> FieldErrorColor
                    isExcess -> OwnerAmberInk
                    else -> OwnerGreenInk
                }

                Surface(
                    shape = RoundedCornerShape(PosMetrics.ControlRadius),
                    color = SurfaceWhite,
                    border = BorderStroke(1.5.dp, diffBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Selisih kas",
                            style = PosTypography.body(OwnerTextMuted)
                        )
                        Text(
                            text = when {
                                isEstimate -> CashSessionSummaryFormatter.DIFFERENCE_UNCERTAIN
                                isShortage -> "-${diffVal.abs().toRupiahText()} (Kurang)"
                                isExcess -> "+${diffVal.toRupiahText()} (Lebih)"
                                else -> "Rp 0 (Pas)"
                            },
                            style = PosTypography.bodyMedium(diffColor)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Catatan shift (opsional)",
                        style = PosTypography.bodyMedium(OwnerTextPrimary)
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = onNotesChange,
                        placeholder = {
                            Text(
                                text = "Tulis keterangan jika terdapat selisih kas...",
                                style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(72.dp),
                        shape = RoundedCornerShape(PosMetrics.ControlRadius),
                        textStyle = PosTypography.body(OwnerTextPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceWhite,
                            unfocusedContainerColor = OwnerPageBg,
                            unfocusedBorderColor = OwnerBorder,
                            focusedBorderColor = Brand
                        )
                    )
                }
        }
    }
}
