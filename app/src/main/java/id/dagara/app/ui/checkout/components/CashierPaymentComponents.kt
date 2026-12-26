package id.dagara.app.ui.checkout.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.SyncAlt
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.data.printer.DELIVERY_FEE_OUTSIDE_TOTAL_LABEL
import id.dagara.app.ui.auth.DotsPattern
import id.dagara.app.ui.auth.RingsPattern
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.isAwaitingApproval
import id.dagara.app.ui.checkout.QRIS_NOT_UPLOADED_MESSAGE
import id.dagara.app.ui.checkout.SplitPaymentValidationResult
import id.dagara.app.ui.checkout.canUseQris
import id.dagara.app.ui.checkout.checkoutChange
import id.dagara.app.ui.checkout.estimateDiscountAmount
import id.dagara.app.ui.checkout.getCashQuickPresets
import id.dagara.app.ui.checkout.toQuantityText
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.dashboard.owner.rememberGreenHeaderStatusBarTopDp
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerCardBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerLine
import id.dagara.app.ui.theme.OwnerOnGreenMuted
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal

private val PaymentSelectedBorder = Color(0xFF93C5AC)
private val PaymentAmberBorder = Color(0xFFEBD39E)
private val PaymentErrorBorder = Color(0xFFFCA5A5)

private val FleetOptions = listOf("Pick-up", "Truk Engkel", "Motor Viar")

private data class PaymentMethodOptionItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val testTag: String,
    val method: PaymentMethod? = null,
    val isSplitOption: Boolean = false,
)

private val PaymentGridOptions = listOf(
    PaymentMethodOptionItem(
        title = "Tunai",
        subtitle = "Uang fisik kasir",
        icon = Icons.Outlined.Payments,
        testTag = "payment-method-tunai",
        method = PaymentMethod.TUNAI,
    ),
    PaymentMethodOptionItem(
        title = "QRIS",
        subtitle = "Scan QR instan",
        icon = Icons.Outlined.QrCode2,
        testTag = "payment-method-qris",
        method = PaymentMethod.QRIS,
    ),
    PaymentMethodOptionItem(
        title = "Transfer",
        subtitle = "Rekening toko",
        icon = Icons.Outlined.AccountBalance,
        testTag = "payment-method-transfer",
        method = PaymentMethod.TRANSFER,
    ),
    PaymentMethodOptionItem(
        title = "Tempo",
        subtitle = "Catat piutang",
        icon = Icons.AutoMirrored.Outlined.ReceiptLong,
        testTag = "payment-method-tempo",
        method = PaymentMethod.HUTANG,
    ),
    PaymentMethodOptionItem(
        title = "DP Proyek",
        subtitle = "Uang muka termin",
        icon = Icons.Outlined.AccountBalanceWallet,
        testTag = "payment-method-dp",
        method = PaymentMethod.DP,
    ),
    PaymentMethodOptionItem(
        title = "Bayar Campur",
        subtitle = "2+ metode bayar",
        icon = Icons.Outlined.SyncAlt,
        testTag = "payment-split-toggle",
        isSplitOption = true,
    ),
)

/**
 * Mengembalikan true bila transaksi memiliki komponen penyesuaian harga sehingga rincian perlu ditampilkan.
 */
fun hasPaymentBreakdown(state: CheckoutUiState): Boolean {
    return state.itemDiscountTotal > BigDecimal.ZERO ||
        state.transactionDiscountAmount > BigDecimal.ZERO ||
        (state.isDeliveryEnabled && state.deliveryFee > BigDecimal.ZERO) ||
        state.taxEnabled ||
        state.roundingAmount.compareTo(BigDecimal.ZERO) != 0
}

/**
 * Mengembalikan label CTA utama pembayaran secara seragam untuk tampilan phone maupun tablet.
 */
fun paymentActionButtonLabel(state: CheckoutUiState): String {
    return when {
        state.hasAmbiguousCheckout -> "Periksa lagi"
        state.isAwaitingApproval -> "Persetujuan Diskon"
        state.isSplitPaymentEnabled && state.isSplitDpMode -> "Simpan DP Bayar Campur"
        state.isSplitPaymentEnabled -> "Selesaikan Bayar Campur"
        state.selectedPaymentMethod == PaymentMethod.QRIS -> "Tampilkan Kode QRIS"
        state.selectedPaymentMethod == PaymentMethod.HUTANG -> "Catat Piutang"
        state.selectedPaymentMethod == PaymentMethod.DP -> "Simpan Transaksi DP"
        else -> "Selesaikan Pembayaran"
    }
}

/**
 * Header hero hijau bergaya SaaS Owner untuk halaman pembayaran kasir.
 */
@Composable
fun PaymentHeroTopBar(
    totalItems: Int,
    transactionDiscountAmount: BigDecimal,
    onBack: () -> Unit,
    onOpenDiscount: () -> Unit,
) {
    val statusBarTopDp = rememberGreenHeaderStatusBarTopDp(minTopDp = 24.dp)
    val hasTrxDiscount = transactionDiscountAmount > BigDecimal.ZERO

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(OwnerHeroGreen)
            .clipToBounds()
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clipToBounds()
        ) {
            DotsPattern(
                dotRadius = 1.5.dp,
                step = 20.dp,
                maskAtBottomRight = true,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(width = 190.dp, height = 110.dp)
            )
            RingsPattern(
                radii = listOf(56.dp, 98.dp, 140.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .wrapContentSize(align = Alignment.TopEnd, unbounded = true)
                    .offset(x = 90.dp, y = (-90).dp)
                    .size(300.dp)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = statusBarTopDp)
                .height(56.dp)
                .padding(start = 10.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(PosMetrics.MinTouchTarget)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onBack)
                        .semantics { contentDescription = "Kembali" }
                        .testTag("payment-back-button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = OwnerIcons.ChevronLeft,
                        contentDescription = null,
                        tint = OnBrand,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(verticalArrangement = Arrangement.Center) {
                    Text(
                        text = "Pembayaran",
                        style = PosTypography.title(OnBrand).copy(
                            fontSize = 20.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.01).em
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$totalItems item",
                        style = PosTypography.caption(OwnerOnGreenMuted, FontWeight.Normal),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                onClick = onOpenDiscount,
                shape = RoundedCornerShape(999.dp),
                color = if (hasTrxDiscount) SurfaceWhite else Color.White.copy(alpha = 0.14f),
                border = if (hasTrxDiscount) BorderStroke(1.5.dp, PaymentAmberBorder) else null,
                modifier = Modifier
                    .height(34.dp)
                    .testTag("payment-discount-action")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocalOffer,
                        contentDescription = null,
                        tint = if (hasTrxDiscount) OwnerAmberInk else OnBrand,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (hasTrxDiscount) "-${transactionDiscountAmount.toRupiahText()}" else "Diskon nota",
                        style = PosTypography.caption(
                            color = if (hasTrxDiscount) OwnerAmberInk else OnBrand,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Kartu total tagihan ringkas untuk tampilan pembayaran di ponsel.
 */
@Composable
fun PaymentTotalSummaryCard(
    state: CheckoutUiState,
    modifier: Modifier = Modifier,
) {
    PaymentSectionCard(modifier = modifier) {
        Text(
            text = "Total tagihan",
            style = PosTypography.caption(OwnerTextMuted, FontWeight.SemiBold)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = state.finalTotal.toRupiahText(),
                style = ownerTextStyle(
                    fontSize = 28.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = OwnerTextPrimary,
                    tabularNumbers = true
                )
            )
            if (state.totalDiscount > BigDecimal.ZERO) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SurfaceWhite,
                    border = BorderStroke(1.dp, PaymentAmberBorder)
                ) {
                    Text(
                        text = "Hemat ${state.totalDiscount.toRupiahText()}",
                        style = PosTypography.caption(OwnerAmberInk, FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        if (hasPaymentBreakdown(state)) {
            HorizontalDivider(color = OwnerDivider, modifier = Modifier.padding(vertical = 2.dp))
            PaymentBreakdownRows(state = state)
        }
    }
}

/**
 * Daftar baris rincian tagihan bersama untuk phone dan tablet.
 */
@Composable
fun PaymentBreakdownRows(state: CheckoutUiState) {
    CartCalculationRow("Subtotal", state.subtotal.toRupiahText())

    if (state.itemDiscountTotal > BigDecimal.ZERO) {
        CartCalculationRow(
            label = "Diskon item",
            value = "-${state.itemDiscountTotal.toRupiahText()}",
            isDiscount = true
        )
    }

    if (state.transactionDiscountAmount > BigDecimal.ZERO) {
        CartCalculationRow(
            label = "Diskon nota",
            value = "-${state.transactionDiscountAmount.toRupiahText()}",
            isDiscount = true
        )
    }

    if (state.taxEnabled) {
        val rateStr = state.taxRate.stripTrailingZeros().toPlainString()
        val isInclude = state.taxMode.equals("INCLUDE", ignoreCase = true)
        CartCalculationRow(
            label = "${state.taxLabel} ($rateStr%${if (isInclude) " · Incl." else ""})",
            value = if (isInclude) "(${state.taxAmount.toRupiahText()})" else "+${state.taxAmount.toRupiahText()}"
        )
    }

    if (state.roundingAmount.compareTo(BigDecimal.ZERO) != 0) {
        val sign = if (state.roundingAmount > BigDecimal.ZERO) "+" else "-"
        CartCalculationRow(
            label = "Pembulatan",
            value = "$sign${state.roundingAmount.abs().toRupiahText()}",
            isDiscount = state.roundingAmount < BigDecimal.ZERO
        )
    }

    if (state.isDeliveryEnabled && state.deliveryFee > BigDecimal.ZERO) {
        CartCalculationRow(DELIVERY_FEE_OUTSIDE_TOTAL_LABEL, state.deliveryFee.toRupiahText())
    }
}

/**
 * Kartu pemilih metode pembayaran berformat grid 2 kolom agar ringkas, tidak memanjang,
 * dan langsung menampilkan seluruh opsi pembayaran SaaS (Tunai, QRIS, Transfer, Tempo, DP, Campur).
 */
@Composable
fun PaymentMethodSectionCard(
    state: CheckoutUiState,
    onSelectMethod: (PaymentMethod) -> Unit,
    onToggleSplitPayment: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    PaymentSectionCard(modifier = modifier) {
        Text(
            text = "Metode pembayaran",
            style = PosTypography.section(OwnerTextPrimary)
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PaymentGridOptions.filter { state.canUseQris || it.method != PaymentMethod.QRIS }.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { option ->
                        val isSelected = if (option.isSplitOption) {
                            state.isSplitPaymentEnabled
                        } else {
                            !state.isSplitPaymentEnabled && state.selectedPaymentMethod == option.method
                        }
                        PaymentMethodGridTile(
                            option = option,
                            selected = isSelected,
                            onClick = {
                                if (option.isSplitOption) {
                                    onToggleSplitPayment(!state.isSplitPaymentEnabled)
                                } else if (option.method != null) {
                                    if (state.isSplitPaymentEnabled) {
                                        onToggleSplitPayment(false)
                                    }
                                    onSelectMethod(option.method)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if (!state.canUseQris) {
                Text(
                    text = QRIS_NOT_UPLOADED_MESSAGE,
                    style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal),
                    modifier = Modifier.testTag("qris-not-uploaded"),
                )
            }
        }
    }
}

@Composable
private fun PaymentMethodGridTile(
    option: PaymentMethodOptionItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(PosMetrics.ControlRadius),
        color = SurfaceWhite,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) PaymentSelectedBorder else OwnerCardBorder
        ),
        shadowElevation = 0.dp,
        modifier = modifier
            .height(60.dp)
            .testTag(option.testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(OwnerPageBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = option.icon,
                    contentDescription = null,
                    tint = if (selected) OwnerGreenInk else OwnerTextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = option.title,
                    style = PosTypography.bodyMedium(
                        color = if (selected) OwnerGreenInk else OwnerTextPrimary
                    ).copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = option.subtitle,
                    style = PosTypography.caption(
                        color = if (selected) OwnerGreenInk else OwnerTextMuted,
                        fontWeight = FontWeight.Normal
                    ).copy(fontSize = 10.5.sp, lineHeight = 13.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Kartu input uang tunai diterima beserta pilihan nominal cepat dan indikator kembalian.
 */
@Composable
fun PaymentCashInputCard(
    state: CheckoutUiState,
    onAmountPaidChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    PaymentSectionCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Uang tunai diterima",
                style = PosTypography.bodyMedium(OwnerTextPrimary)
            )
            Text(
                text = "Ketik atau pilih nominal",
                style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
            )
        }

        PaymentCurrencyInputBox(
            value = state.amountPaidInput,
            onValueChange = onAmountPaidChanged,
            modifier = Modifier.testTag("payment-cash-input")
        )

        if (state.finalTotal > BigDecimal.ZERO) {
            val presets = getCashQuickPresets(state.finalTotal)
            val parsedInput = parseWholeRupiahInput(state.amountPaidInput)
            val isUangPasSelected = parsedInput != null && parsedInput.compareTo(state.finalTotal) == 0

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PaymentQuickPresetChip(
                    label = "Uang Pas",
                    selected = isUangPasSelected,
                    onClick = {
                        onAmountPaidChanged(state.finalTotal.stripTrailingZeros().toPlainString())
                    },
                    modifier = Modifier.weight(1f)
                )

                presets.take(3).forEach { preset ->
                    val selected = parsedInput != null && parsedInput.compareTo(preset) == 0
                    PaymentQuickPresetChip(
                        label = preset.toRupiahText().removePrefix("Rp "),
                        selected = selected,
                        onClick = {
                            onAmountPaidChanged(preset.stripTrailingZeros().toPlainString())
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        PaymentCashFeedbackBanner(
            amountPaidInput = state.amountPaidInput,
            total = state.finalTotal
        )
    }
}

/**
 * Banner status tunai live: hijau saat uang cukup (menampilkan kembalian), merah saat kurang.
 */
@Composable
fun PaymentCashFeedbackBanner(
    amountPaidInput: String,
    total: BigDecimal,
    modifier: Modifier = Modifier,
) {
    val parsedAmount = parseWholeRupiahInput(amountPaidInput)
    val isPaidSufficient = parsedAmount != null && parsedAmount >= total
    val changeAmount = checkoutChange(amountPaidInput, total)
    val shortage = when {
        parsedAmount != null && parsedAmount < total -> total.subtract(parsedAmount)
        parsedAmount == null -> total
        else -> BigDecimal.ZERO
    }

    Surface(
        shape = RoundedCornerShape(PosMetrics.ControlRadius),
        color = SurfaceWhite,
        border = BorderStroke(1.5.dp, if (isPaidSufficient) PaymentSelectedBorder else PaymentErrorBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (isPaidSufficient) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = if (isPaidSufficient) OwnerGreenInk else FieldErrorColor,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = if (isPaidSufficient) "Kembalian" else "Uang kurang",
                        style = PosTypography.caption(
                            color = if (isPaidSufficient) OwnerGreenInk else FieldErrorColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Text(
                        text = if (isPaidSufficient) "Pembayaran cukup" else "Nominal belum mencukupi",
                        style = PosTypography.caption(
                            color = if (isPaidSufficient) OwnerGreenInk else FieldErrorColor,
                            fontWeight = FontWeight.Normal
                        )
                    )
                }
            }

            Text(
                text = if (isPaidSufficient) {
                    changeAmount.toRupiahText()
                } else {
                    "Kurang ${shortage.toRupiahText()}"
                },
                style = PosTypography.section(
                    color = if (isPaidSufficient) OwnerGreenInk else FieldErrorColor
                )
            )
        }
    }
}

/**
 * Kartu informasi kontekstual untuk metode QRIS, Transfer, Hutang/Tempo, atau DP.
 */
@Composable
fun PaymentMethodContextCard(
    state: CheckoutUiState,
    onAmountPaidChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state.selectedPaymentMethod) {
        PaymentMethod.QRIS -> {
            PaymentInfoNoticeCard(
                icon = Icons.Outlined.QrCode2,
                title = "QRIS toko",
                body = "Tekan tombol di bawah untuk menampilkan gambar QRIS toko ke pembeli.",
                iconBg = OwnerPageBg,
                iconTint = OwnerGreenInk,
                modifier = modifier
            )
        }

        PaymentMethod.TRANSFER -> {
            PaymentInfoNoticeCard(
                icon = Icons.Outlined.AccountBalance,
                title = "Rekening Transfer Toko",
                body = "Pastikan dana sudah masuk ke rekening toko sebelum menyelesaikan transaksi.",
                iconBg = OwnerPageBg,
                iconTint = OwnerGreenInk,
                modifier = modifier
            )
        }

        PaymentMethod.HUTANG -> {
            PaymentInfoNoticeCard(
                icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                title = "Piutang / Tempo",
                body = "Total ${state.finalTotal.toRupiahText()} akan dicatat sebagai piutang jatuh tempo pada akun pelanggan.",
                containerColor = SurfaceWhite,
                borderColor = PaymentAmberBorder,
                iconBg = OwnerPageBg,
                iconTint = OwnerAmberInk,
                titleColor = OwnerAmberInk,
                modifier = modifier
            )
        }

        PaymentMethod.DP -> {
            PaymentSectionCard(modifier = modifier) {
                Text(
                    text = "Nominal uang muka (DP)",
                    style = PosTypography.bodyMedium(OwnerTextPrimary)
                )
                PaymentCurrencyInputBox(
                    value = state.amountPaidInput,
                    onValueChange = onAmountPaidChanged,
                    modifier = Modifier.testTag("payment-dp-input")
                )
                val parsedDp = parseWholeRupiahInput(state.amountPaidInput)
                if (parsedDp != null && parsedDp > BigDecimal.ZERO && parsedDp < state.finalTotal) {
                    val remaining = state.finalTotal.subtract(parsedDp)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SurfaceWhite,
                        border = BorderStroke(1.dp, PaymentAmberBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Sisa tagihan tempo",
                                style = PosTypography.caption(OwnerAmberInk, FontWeight.Medium)
                            )
                            Text(
                                text = remaining.toRupiahText(),
                                style = PosTypography.price(OwnerAmberInk)
                            )
                        }
                    }
                }
            }
        }

        PaymentMethod.TUNAI -> Unit
    }
}

/**
 * Kartu pembangun pembayaran campur (split payment) hingga 5 baris metode.
 */
@Composable
fun PaymentSplitBuilderCard(
    state: CheckoutUiState,
    splitValidation: SplitPaymentValidationResult?,
    onAddSplitLine: (PaymentMethod) -> Unit,
    onRemoveSplitLine: (String) -> Unit,
    onSplitLineMethodChanged: (String, PaymentMethod) -> Unit,
    onSplitLineAmountChanged: (String, String) -> Unit,
    onSplitLineReferenceChanged: (String, String) -> Unit,
    onSplitDpModeChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    PaymentSectionCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Rincian bayar campur",
                    style = PosTypography.section(OwnerTextPrimary)
                )
                Text(
                    text = "Bagi nominal ke 2 atau lebih metode bayar",
                    style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
                )
            }

            if (state.splitPaymentLines.size < 5) {
                TextButton(
                    onClick = { onAddSplitLine(PaymentMethod.TRANSFER) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "+ Tambah",
                        style = PosTypography.caption(OwnerGreenInk, FontWeight.SemiBold)
                    )
                }
            }
        }

        state.splitPaymentLines.forEachIndexed { index, line ->
            Surface(
                shape = RoundedCornerShape(PosMetrics.ControlRadius),
                color = OwnerPageBg,
                border = BorderStroke(1.dp, OwnerCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Pembayaran #${index + 1}",
                            style = PosTypography.caption(OwnerTextPrimary, FontWeight.SemiBold)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val otherPaid = state.splitPaymentLines
                                .filter { it.id != line.id }
                                .fold(BigDecimal.ZERO) { acc, other ->
                                    acc.add(parseWholeRupiahInput(other.amountInput) ?: BigDecimal.ZERO)
                                }
                            val remaining = state.finalTotal.subtract(otherPaid).coerceAtLeast(BigDecimal.ZERO)
                            val currentAmt = parseWholeRupiahInput(line.amountInput) ?: BigDecimal.ZERO
                            if (remaining > BigDecimal.ZERO && remaining.compareTo(currentAmt) != 0) {
                                Text(
                                    text = "Isi sisa",
                                    style = PosTypography.caption(OwnerGreenInk, FontWeight.SemiBold),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(SurfaceWhite)
                                        .border(1.dp, PaymentSelectedBorder, RoundedCornerShape(6.dp))
                                        .clickable {
                                            onSplitLineAmountChanged(
                                                line.id,
                                                remaining.stripTrailingZeros().toPlainString()
                                            )
                                        }
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            if (state.splitPaymentLines.size > 1) {
                                IconButton(
                                    onClick = { onRemoveSplitLine(line.id) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Hapus metode",
                                        tint = OwnerTextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOfNotNull(
                            PaymentMethod.TUNAI,
                            PaymentMethod.TRANSFER,
                            PaymentMethod.QRIS.takeIf { state.canUseQris },
                        ).forEach { m ->
                            val isSelected = line.method == m
                            Surface(
                                onClick = { onSplitLineMethodChanged(line.id, m) },
                                shape = RoundedCornerShape(8.dp),
                                color = SurfaceWhite,
                                border = BorderStroke(
                                    if (isSelected) 1.5.dp else 1.dp,
                                    if (isSelected) PaymentSelectedBorder else OwnerCardBorder
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = m.displayName(),
                                    style = PosTypography.caption(
                                        color = if (isSelected) OwnerGreenInk else OwnerTextPrimary,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    PaymentCurrencyInputBox(
                        value = line.amountInput,
                        onValueChange = { onSplitLineAmountChanged(line.id, it) },
                        containerColor = SurfaceWhite
                    )

                    if (line.method == PaymentMethod.QRIS) {
                        Text(text = QRIS_CHECK_MONEY_REMINDER, style = PosTypography.caption(OwnerAmberInk, FontWeight.Medium))
                    }
                    if (line.method != PaymentMethod.TUNAI) {
                        PaymentCompactInputField(
                            value = line.reference,
                            onValueChange = { onSplitLineReferenceChanged(line.id, it) },
                            placeholder = "No. referensi / bukti (opsional)"
                        )
                    }
                }
            }
        }

        Surface(
            onClick = { onSplitDpModeChanged(!state.isSplitDpMode) },
            shape = RoundedCornerShape(10.dp),
            color = SurfaceWhite,
            border = BorderStroke(
                if (state.isSplitDpMode) 1.5.dp else 1.dp,
                if (state.isSplitDpMode) PaymentAmberBorder else OwnerCardBorder
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Catat sisa sebagai DP / Piutang",
                        style = PosTypography.bodyMedium(
                            if (state.isSplitDpMode) OwnerAmberInk else OwnerTextPrimary
                        )
                    )
                    Text(
                        text = "Wajib pilih pelanggan terdaftar bila diaktifkan",
                        style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
                    )
                }
                Switch(
                    checked = state.isSplitDpMode,
                    onCheckedChange = onSplitDpModeChanged,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = SurfaceWhite,
                        checkedTrackColor = Brand,
                        uncheckedThumbColor = SurfaceWhite,
                        uncheckedTrackColor = ChipBg
                    )
                )
            }
        }

        val summary = splitValidation ?: SplitPaymentValidationResult()
        val hasError = summary.error != null
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = SurfaceWhite,
            border = BorderStroke(1.5.dp, if (hasError) PaymentErrorBorder else PaymentSelectedBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CartCalculationRow("Total masuk", summary.totalTendered.toRupiahText())
                val summaryError = summary.error
                when {
                    summaryError != null -> {
                        Text(
                            text = summaryError,
                            style = PosTypography.caption(FieldErrorColor, FontWeight.SemiBold)
                        )
                    }

                    state.isSplitDpMode -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Sisa piutang / tempo",
                                style = PosTypography.caption(OwnerAmberInk, FontWeight.Medium)
                            )
                            Text(
                                text = summary.remainingReceivable.toRupiahText(),
                                style = PosTypography.price(OwnerAmberInk)
                            )
                        }
                    }

                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Kembalian",
                                style = PosTypography.caption(OwnerGreenInk, FontWeight.Medium)
                            )
                            Text(
                                text = summary.changeAmount.toRupiahText(),
                                style = PosTypography.price(OwnerGreenInk)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Kartu pemilih pelanggan untuk transaksi pembayaran.
 */
@Composable
fun PaymentCustomerSectionCard(
    state: CheckoutUiState,
    isCustomerRequired: Boolean,
    onOpenCustomerPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeCust = state.selectedCustomer
    val isMissingRequired = isCustomerRequired && activeCust == null

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            onClick = onOpenCustomerPicker,
            shape = RoundedCornerShape(PosMetrics.CardRadius),
            color = SurfaceWhite,
            border = BorderStroke(
                width = if (isMissingRequired || activeCust != null) 1.5.dp else 1.dp,
                color = when {
                    isMissingRequired -> PaymentErrorBorder
                    activeCust != null -> PaymentSelectedBorder
                    else -> OwnerCardBorder
                }
            ),
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("payment-customer-card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(OwnerPageBg),
                        contentAlignment = Alignment.Center
                    ) {
                        if (activeCust != null) {
                            Text(
                                text = activeCust.name.take(2).uppercase(),
                                style = PosTypography.caption(OwnerGreenInk, FontWeight.Bold)
                            )
                        } else {
                            Icon(
                                imageVector = OwnerIcons.Customers,
                                contentDescription = null,
                                tint = if (isMissingRequired) FieldErrorColor else OwnerTextMuted,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = activeCust?.name ?: "Pilih pelanggan",
                            style = PosTypography.bodyMedium(OwnerTextPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (activeCust != null) {
                                val cat = if (activeCust.isContractor) "Kontraktor" else "Pelanggan Biasa"
                                val phone = activeCust.phone?.ifBlank { "Tanpa telepon" } ?: "Tanpa telepon"
                                "$cat · $phone"
                            } else if (isCustomerRequired) {
                                "Wajib untuk metode ${state.selectedPaymentMethod.displayName()}"
                            } else {
                                "Opsional · Transaksi umum"
                            },
                            style = PosTypography.caption(
                                color = if (isMissingRequired) FieldErrorColor else OwnerTextMuted,
                                fontWeight = FontWeight.Normal
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Icon(
                    imageVector = OwnerIcons.ChevronRight,
                    contentDescription = null,
                    tint = OwnerTextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (isCustomerRequired && activeCust != null) {
            CustomerCreditInspectorCard(
                customer = activeCust,
                currentBillTotal = state.finalTotal
            )
        }
    }
}

/**
 * Kartu pengaturan pengiriman armada yang dapat dibuka tutup (expandable).
 */
@Composable
fun PaymentDeliverySectionCard(
    state: CheckoutUiState,
    onToggleDelivery: (Boolean) -> Unit,
    onDeliveryFeeChanged: (String) -> Unit,
    onDeliveryAddressChanged: (String) -> Unit,
    onDeliveryCourierChanged: (String) -> Unit,
    onDeliveryFleetChanged: (String) -> Unit,
    onDeliveryRecipientPhoneChanged: (String) -> Unit,
    onDeliveryVehiclePlateChanged: (String) -> Unit,
    onDeliverySpecialInstructionsChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    PaymentSectionCard(
        borderColor = if (state.isDeliveryEnabled) PaymentSelectedBorder else OwnerCardBorder,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(OwnerPageBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocalShipping,
                        contentDescription = null,
                        tint = if (state.isDeliveryEnabled) OwnerGreenInk else OwnerTextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = "Pengiriman armada",
                        style = PosTypography.bodyMedium(OwnerTextPrimary)
                    )
                    Text(
                        text = if (state.isDeliveryEnabled) "Diantar ke alamat pembeli" else "Bawa pulang sendiri",
                        style = PosTypography.caption(
                            color = if (state.isDeliveryEnabled) OwnerGreenInk else OwnerTextMuted,
                            fontWeight = FontWeight.Normal
                        )
                    )
                }
            }

            Switch(
                checked = state.isDeliveryEnabled,
                onCheckedChange = onToggleDelivery,
                modifier = Modifier.testTag("payment-delivery-switch"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = SurfaceWhite,
                    checkedTrackColor = Brand,
                    uncheckedThumbColor = SurfaceWhite,
                    uncheckedTrackColor = ChipBg
                )
            )
        }

        AnimatedVisibility(
            visible = state.isDeliveryEnabled,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HorizontalDivider(color = OwnerDivider, modifier = Modifier.padding(vertical = 2.dp))

                Text(
                    text = "Jenis armada",
                    style = PosTypography.caption(OwnerTextMuted, FontWeight.SemiBold)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FleetOptions.forEach { fleet ->
                        val isSelected = state.deliveryFleet.equals(fleet, ignoreCase = true)
                        Surface(
                            onClick = { onDeliveryFleetChanged(if (isSelected) "" else fleet) },
                            shape = RoundedCornerShape(PosMetrics.ControlRadius),
                            color = SurfaceWhite,
                            border = BorderStroke(
                                if (isSelected) 1.5.dp else 1.dp,
                                if (isSelected) PaymentSelectedBorder else OwnerCardBorder
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = fleet,
                                style = PosTypography.caption(
                                    color = if (isSelected) OwnerGreenInk else OwnerTextPrimary,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                PaymentCompactInputField(
                    value = state.deliveryFeeInput,
                    onValueChange = onDeliveryFeeChanged,
                    placeholder = "Biaya pengiriman (ongkir)",
                    leadingText = "Rp",
                    keyboardType = KeyboardType.Number
                )

                PaymentCompactInputField(
                    value = state.deliveryAddress,
                    onValueChange = onDeliveryAddressChanged,
                    placeholder = "Alamat pengiriman & patokan proyek",
                    leadingIcon = Icons.Outlined.LocationOn
                )

                PaymentCompactInputField(
                    value = state.deliveryRecipientPhone,
                    onValueChange = onDeliveryRecipientPhoneChanged,
                    placeholder = "No. telepon / WhatsApp penerima",
                    leadingIcon = Icons.Outlined.Phone,
                    keyboardType = KeyboardType.Phone
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaymentCompactInputField(
                        value = state.deliveryCourier,
                        onValueChange = onDeliveryCourierChanged,
                        placeholder = "Nama supir",
                        leadingIcon = OwnerIcons.Customers,
                        modifier = Modifier.weight(1f)
                    )
                    PaymentCompactInputField(
                        value = state.deliveryVehiclePlate,
                        onValueChange = onDeliveryVehiclePlateChanged,
                        placeholder = "No. plat / nopol",
                        leadingIcon = Icons.Outlined.Description,
                        modifier = Modifier.weight(1f)
                    )
                }

                PaymentCompactInputField(
                    value = state.deliverySpecialInstructions,
                    onValueChange = onDeliverySpecialInstructionsChanged,
                    placeholder = "Instruksi lapangan / catatan supir",
                    leadingIcon = Icons.Outlined.Edit
                )
            }
        }
    }
}

/**
 * Panel ringkasan pesanan dan aksi pembayaran pada sisi kanan layar tablet.
 */
@Composable
fun PaymentTabletSummaryPane(
    state: CheckoutUiState,
    isSubmitEnabled: Boolean,
    onOpenHoldCartDialog: () -> Unit,
    onSubmitPayment: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxHeight(),
        color = SurfaceWhite,
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Ringkasan tagihan",
                    style = PosTypography.section(OwnerTextPrimary)
                )

                // Ringkasan item pesanan agar kasir tablet tetap melihat daftar item yang dibayar
                Surface(
                    shape = RoundedCornerShape(PosMetrics.ControlRadius),
                    color = OwnerPageBg,
                    border = BorderStroke(1.dp, OwnerCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.cartItems.forEachIndexed { index, item ->
                            if (index > 0) {
                                HorizontalDivider(color = OwnerDivider)
                            }
                            val lineGross = item.unitPrice.multiply(item.quantity)
                            val discountAmt = estimateDiscountAmount(lineGross, item.discountRequest)
                            val lineNet = lineGross.subtract(discountAmt).coerceAtLeast(BigDecimal.ZERO)
                            val unit = item.unitName.ifBlank { "pcs" }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.productName,
                                        style = PosTypography.bodyMedium(OwnerTextPrimary),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.quantity.toQuantityText()} $unit × ${item.unitPrice.toRupiahText()}",
                                        style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = lineNet.toRupiahText(),
                                    style = PosTypography.price(OwnerTextPrimary)
                                )
                            }
                        }
                    }
                }

                if (hasPaymentBreakdown(state)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PaymentBreakdownRows(state = state)
                    }
                }
            }

            HorizontalDivider(color = OwnerLine, thickness = 1.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.isAwaitingApproval) {
                    PaymentApprovalWarningBanner()
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = "Total bayar",
                        style = PosTypography.section(OwnerTextPrimary)
                    )
                    Text(
                        text = state.finalTotal.toRupiahText(),
                        style = PosTypography.total(OwnerTextPrimary)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.cartItems.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onOpenHoldCartDialog,
                            modifier = Modifier
                                .height(PosMetrics.MinTouchTarget)
                                .testTag("payment-tablet-hold-button"),
                            shape = RoundedCornerShape(PosMetrics.ControlRadius),
                            border = BorderStroke(1.dp, OwnerCardBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = SurfaceWhite,
                                contentColor = OwnerTextPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PauseCircleOutline,
                                contentDescription = null,
                                tint = OwnerAmberInk,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Tahan",
                                style = PosTypography.bodyMedium(OwnerTextPrimary)
                            )
                        }
                    }

                    PaymentPrimarySubmitButton(
                        label = paymentActionButtonLabel(state),
                        isLoading = state.isLoading || state.isPreviewLoading,
                        enabled = isSubmitEnabled,
                        onClick = onSubmitPayment,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * Footer sticky pembayaran untuk layar ponsel (tanpa dekorasi chrome non-standar).
 */
@Composable
fun PaymentStickyBottomBar(
    state: CheckoutUiState,
    isSubmitEnabled: Boolean,
    onSubmitPayment: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = SurfaceWhite,
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = OwnerLine, thickness = 1.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = "Total bayar",
                            style = PosTypography.caption(OwnerTextMuted, FontWeight.Medium)
                        )
                        if (state.totalDiscount > BigDecimal.ZERO) {
                            Text(
                                text = "Hemat ${state.totalDiscount.toRupiahText()}",
                                style = PosTypography.caption(OwnerGreenInk, FontWeight.SemiBold)
                            )
                        }
                    }
                    Text(
                        text = state.finalTotal.toRupiahText(),
                        style = PosTypography.total(OwnerTextPrimary)
                    )
                }

                PaymentPrimarySubmitButton(
                    label = paymentActionButtonLabel(state),
                    isLoading = state.isLoading || state.isPreviewLoading,
                    enabled = isSubmitEnabled,
                    onClick = onSubmitPayment,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * Banner peringatan saat diskon transaksi memerlukan persetujuan Owner atau Manager.
 */
@Composable
fun PaymentApprovalWarningBanner(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(PosMetrics.ControlRadius),
        color = SurfaceWhite,
        border = BorderStroke(1.5.dp, PaymentErrorBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = FieldErrorColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Diskon melebihi batas kasir. Minta persetujuan pemilik.",
                style = PosTypography.caption(FieldErrorColor, FontWeight.SemiBold)
            )
        }
    }
}

@Composable
private fun PaymentPrimarySubmitButton(
    label: String,
    isLoading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .height(PosMetrics.MinTouchTarget)
            .testTag("payment-submit-button"),
        shape = RoundedCornerShape(PosMetrics.ControlRadius),
        colors = ButtonDefaults.buttonColors(
            containerColor = Brand,
            contentColor = OnBrand,
            disabledContainerColor = ChipBg,
            disabledContentColor = OwnerTextMuted
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = OnBrand,
                strokeWidth = 2.dp
            )
        } else {
            Text(
                text = label,
                style = PosTypography.bodyMedium(Color.Unspecified).copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun PaymentSectionCard(
    modifier: Modifier = Modifier,
    borderColor: Color = OwnerCardBorder,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(PosMetrics.CardRadius),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
private fun PaymentCurrencyInputBox(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = OwnerPageBg,
) {
    Surface(
        shape = RoundedCornerShape(PosMetrics.ControlRadius),
        color = containerColor,
        border = BorderStroke(1.dp, OwnerCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Rp",
                style = PosTypography.section(OwnerTextMuted),
                modifier = Modifier.padding(end = 8.dp)
            )
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = {
                    Text(
                        text = "0",
                        style = PosTypography.section(OwnerTextMuted)
                    )
                },
                textStyle = ownerTextStyle(
                    fontSize = 19.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = OwnerTextPrimary,
                    tabularNumbers = true
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent
                )
            )
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Hapus nominal",
                        tint = OwnerTextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PaymentQuickPresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(PosMetrics.ControlRadius),
        color = SurfaceWhite,
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) PaymentSelectedBorder else OwnerCardBorder
        ),
        shadowElevation = 0.dp,
        modifier = modifier.height(PosMetrics.MinTouchTarget)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = PosTypography.caption(
                    color = if (selected) OwnerGreenInk else OwnerTextPrimary,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PaymentInfoNoticeCard(
    icon: ImageVector,
    title: String,
    body: String,
    iconBg: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
    containerColor: Color = SurfaceWhite,
    borderColor: Color = OwnerCardBorder,
    titleColor: Color = OwnerTextPrimary,
) {
    Surface(
        shape = RoundedCornerShape(PosMetrics.CardRadius),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = PosTypography.bodyMedium(titleColor)
                )
                Text(
                    text = body,
                    style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
                )
            }
        }
    }
}

@Composable
private fun PaymentCompactInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingText: String? = null,
    leadingIcon: ImageVector? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = {
            Text(
                text = placeholder,
                style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
            )
        },
        leadingIcon = when {
            leadingText != null -> {
                {
                    Text(
                        text = leadingText,
                        style = PosTypography.caption(OwnerTextMuted, FontWeight.SemiBold)
                    )
                }
            }

            leadingIcon != null -> {
                {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = OwnerTextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            else -> null
        },
        textStyle = PosTypography.body(OwnerTextPrimary),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        singleLine = true,
        shape = RoundedCornerShape(PosMetrics.ControlRadius),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = SurfaceWhite,
            unfocusedContainerColor = OwnerPageBg,
            focusedBorderColor = Brand,
            unfocusedBorderColor = OwnerCardBorder
        ),
        modifier = modifier.fillMaxWidth()
    )
}
