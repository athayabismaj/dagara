package id.dagara.app.ui.cashier.session.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.LockClock
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.auth.DotsPattern
import id.dagara.app.ui.auth.RingsPattern
import id.dagara.app.ui.cash.CashMovementItem
import id.dagara.app.ui.cash.CashReconciliationUiState
import id.dagara.app.ui.checkout.components.PosMetrics
import id.dagara.app.ui.checkout.components.PosTypography
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.components.AppModalSecondaryButton
import id.dagara.app.ui.components.AppSheetFooterContainer
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.components.notifications.LocalOfflineStatus
import id.dagara.app.ui.components.notifications.LocalStatusDetailNavigator
import id.dagara.app.ui.components.notifications.OfflineMicroIndicator
import id.dagara.app.ui.dashboard.owner.OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.OwnerVectorIcon
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.dashboard.owner.rememberGreenHeaderStatusBarTopDp
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerCardBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerHeaderGlass
import id.dagara.app.ui.theme.OwnerHeaderGlassBorder
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerLine
import id.dagara.app.ui.theme.OwnerOnGreenMuted
import id.dagara.app.ui.theme.OwnerOnGreenStatLabel
import id.dagara.app.ui.theme.OwnerOnlineDot
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.OwnerPositiveGreen
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class ShiftBreakdownMetrics(
    val tunaiCount: Int,
    val qrisCount: Int,
    val transferCount: Int,
    val tempoCount: Int,
    val tunaiTotal: BigDecimal,
    val qrisTotal: BigDecimal,
    val transferTotal: BigDecimal,
    val tempoTotal: BigDecimal,
    val totalOmzet: BigDecimal,
)

private fun computeShiftBreakdownMetrics(uiState: CashReconciliationUiState): ShiftBreakdownMetrics {
    val salesTx = uiState.transactions.filterNot {
        it.type.equals("EXPENSE", ignoreCase = true) || it.type.equals("CASH_IN", ignoreCase = true)
    }
    val tunaiTx = salesTx.filter { tx ->
        tx.paymentMethods.any { it.contains("TUNAI", ignoreCase = true) }
    }
    val qrisTx = salesTx.filter { tx ->
        tx.paymentMethods.any { it.contains("QRIS", ignoreCase = true) }
    }
    val transferTx = salesTx.filter { tx ->
        tx.paymentMethods.any { it.contains("TRANSFER", ignoreCase = true) }
    }
    val tempoTx = salesTx.filter { tx ->
        tx.paymentMethods.any {
            it.contains("HUTANG", ignoreCase = true) || it.contains("TEMPO", ignoreCase = true)
        }
    }

    val tunaiTotal = if (tunaiTx.isNotEmpty()) {
        tunaiTx.sumOf { it.paidAmount.min(it.total) }
    } else {
        uiState.cashSales
    }
    val qrisTotal = qrisTx.sumOf { it.total }
    val transferTotal = transferTx.sumOf { it.total }
    val tempoTotal = tempoTx.sumOf { it.total }

    return ShiftBreakdownMetrics(
        tunaiCount = tunaiTx.size,
        qrisCount = qrisTx.size,
        transferCount = transferTx.size,
        tempoCount = tempoTx.size,
        tunaiTotal = tunaiTotal,
        qrisTotal = qrisTotal,
        transferTotal = transferTotal,
        tempoTotal = tempoTotal,
        totalOmzet = tunaiTotal.add(qrisTotal).add(transferTotal).add(tempoTotal),
    )
}

private fun formatTimestamp(isoDate: String?): String {
    if (isoDate.isNullOrBlank()) return "-"
    return try {
        val dt = OffsetDateTime.parse(isoDate)
        dt.format(DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("id-ID")))
    } catch (_: Throwable) {
        isoDate.take(5)
    }
}

private fun formatFullDateTime(isoDate: String?): String {
    if (isoDate.isNullOrBlank()) return "-"
    return try {
        val dt = OffsetDateTime.parse(isoDate)
        dt.format(DateTimeFormatter.ofPattern("dd MMM yyyy · HH:mm", Locale.forLanguageTag("id-ID")))
    } catch (_: Throwable) {
        isoDate
    }
}

/**
 * Header hero hijau bergaya SaaS Owner untuk halaman Kas & Shift di ponsel dan tablet.
 */
@Composable
fun KasHeroHeader(
    hasActiveSession: Boolean,
    openedAt: String?,
    isOfflineLocal: Boolean,
    sessionNumber: String? = null,
    onLockClick: (() -> Unit)? = null,
    omzet: BigDecimal = BigDecimal.ZERO,
    transactionCount: Long = 0L,
    expectedCash: BigDecimal = BigDecimal.ZERO,
    isPrivacyHidden: Boolean = false,
    onTogglePrivacy: () -> Unit = {},
    showDetailAction: Boolean = true,
    onClickDetail: () -> Unit = {},
    isTablet: Boolean = false,
    isLoading: Boolean = false,
) {
    val statusBarTopDp = rememberGreenHeaderStatusBarTopDp(minTopDp = 24.dp)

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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = statusBarTopDp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(start = 18.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Kas Shift",
                        style = PosTypography.title(OnBrand).copy(
                            fontSize = 20.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.01).em
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!hasActiveSession) {
                        Text(
                            text = "Shift belum dibuka",
                            style = PosTypography.caption(OwnerOnGreenMuted, FontWeight.Normal),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (!isLoading) {
                        Row(
                            modifier = Modifier.padding(top = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(OwnerOnlineDot),
                            )
                            Text(
                                text = listOfNotNull(
                                    "Shift berjalan",
                                    sessionNumber?.takeIf(String::isNotBlank),
                                    "Mulai ${formatTimestamp(openedAt)}",
                                ).joinToString(" · "),
                                style = PosTypography.caption(OwnerOnGreenMuted, FontWeight.Normal),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OfflineMicroIndicator(
                        offlineStatus = LocalOfflineStatus.current,
                        isLocalModeFallback = isOfflineLocal,
                        onClick = LocalStatusDetailNavigator.current,
                        iconOnly = true,
                    )

                    if (onLockClick != null) {
                        Box(
                            modifier = Modifier
                                .size(PosMetrics.MinTouchTarget)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = onLockClick)
                                .semantics { contentDescription = "Kunci Layar (PIN)" },
                            contentAlignment = Alignment.Center
                        ) {
                            OwnerVectorIcon(
                                imageVector = OwnerIcons.LockClosed,
                                tint = OnBrand,
                                size = 20.dp
                            )
                        }
                    }
                }
            }

            if (hasActiveSession && !isLoading) {
                KasHeaderBalanceCard(
                    omzet = omzet,
                    transactionCount = transactionCount,
                    expectedCash = expectedCash,
                    isPrivacyHidden = isPrivacyHidden,
                    onTogglePrivacy = onTogglePrivacy,
                    showDetailAction = showDetailAction,
                    onClickDetail = onClickDetail,
                    isTablet = isTablet,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 18.dp),
                )
            }
        }
    }
}

@Composable
private fun KasHeaderBalanceCard(
    omzet: BigDecimal,
    transactionCount: Long,
    expectedCash: BigDecimal,
    isPrivacyHidden: Boolean,
    onTogglePrivacy: () -> Unit,
    showDetailAction: Boolean,
    onClickDetail: () -> Unit,
    isTablet: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = OwnerHeaderGlass,
        border = BorderStroke(1.dp, OwnerHeaderGlassBorder),
        shadowElevation = 0.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        if (isTablet) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1.25f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Estimasi kas di laci",
                            style = PosTypography.caption(OwnerOnGreenMuted, FontWeight.SemiBold),
                        )
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = onTogglePrivacy)
                                .semantics { contentDescription = "Sembunyikan / Tampilkan angka" }
                                .testTag("kas-privacy-toggle"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isPrivacyHidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = null,
                                tint = OwnerOnGreenMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    Text(
                        text = if (isPrivacyHidden) "Rp ••••••" else expectedCash.toRupiahText(),
                        style = ownerTextStyle(
                            fontSize = 28.sp,
                            lineHeight = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = OnBrand,
                            tabularNumbers = true,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(54.dp)
                        .background(OwnerHeaderGlassBorder),
                )

                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Omzet shift",
                            style = PosTypography.caption(OwnerOnGreenStatLabel, FontWeight.Normal),
                        )
                        Text(
                            text = if (isPrivacyHidden) "Rp ••••••" else omzet.toRupiahText(),
                            style = PosTypography.price(OwnerPositiveGreen),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Transaksi",
                            style = PosTypography.caption(OwnerOnGreenStatLabel, FontWeight.Normal),
                        )
                        Text(
                            text = "$transactionCount transaksi",
                            style = PosTypography.price(OnBrand),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Estimasi kas di laci",
                                style = PosTypography.caption(OwnerOnGreenMuted, FontWeight.SemiBold),
                            )
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button, onClick = onTogglePrivacy)
                                    .semantics { contentDescription = "Sembunyikan / Tampilkan angka" }
                                    .testTag("kas-privacy-toggle"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isPrivacyHidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = null,
                                    tint = OwnerOnGreenMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }

                        if (showDetailAction) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button, onClick = onClickDetail)
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("kas-open-breakdown-btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "Rincian",
                                    style = PosTypography.caption(OnBrand, FontWeight.SemiBold),
                                )
                                Icon(
                                    imageVector = Icons.Outlined.ChevronRight,
                                    contentDescription = null,
                                    tint = OnBrand,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }

                    Text(
                        text = if (isPrivacyHidden) "Rp ••••••" else expectedCash.toRupiahText(),
                        style = ownerTextStyle(
                            fontSize = 28.sp,
                            lineHeight = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = OnBrand,
                            tabularNumbers = true,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                HorizontalDivider(color = OwnerHeaderGlassBorder, thickness = 1.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Omzet shift",
                            style = PosTypography.caption(OwnerOnGreenStatLabel, FontWeight.Normal),
                        )
                        Text(
                            text = if (isPrivacyHidden) "Rp ••••••" else omzet.toRupiahText(),
                            style = PosTypography.price(OwnerPositiveGreen),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .width(1.dp)
                            .height(30.dp)
                            .background(OwnerHeaderGlassBorder),
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Transaksi",
                            style = PosTypography.caption(OwnerOnGreenStatLabel, FontWeight.Normal),
                        )
                        Text(
                            text = "$transactionCount transaksi",
                            style = PosTypography.price(OnBrand),
                            maxLines = 1,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Kartu ringkasan kas shift bergaya SaaS putih bersih tanpa teks kapital penuh maupun metrik ganda.
 */
@Composable
fun KasShiftHeroCard(
    omzet: BigDecimal,
    transactionCount: Long,
    expectedCash: BigDecimal,
    isPrivacyHidden: Boolean = false,
    onTogglePrivacy: () -> Unit = {},
    showDetailAction: Boolean = true,
    onClickDetail: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(PosMetrics.CardRadius),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, OwnerCardBorder),
        shadowElevation = 0.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Estimasi kas di laci",
                        style = PosTypography.caption(OwnerTextMuted, FontWeight.SemiBold)
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onTogglePrivacy)
                            .semantics { contentDescription = "Sembunyikan / Tampilkan angka" }
                            .testTag("kas-privacy-toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPrivacyHidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = null,
                            tint = OwnerTextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                if (showDetailAction) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClick = onClickDetail)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("kas-open-breakdown-btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Rincian",
                            style = PosTypography.caption(OwnerGreenInk, FontWeight.SemiBold)
                        )
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = OwnerGreenInk,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Text(
                text = if (isPrivacyHidden) "Rp ••••••" else expectedCash.toRupiahText(),
                style = ownerTextStyle(
                    fontSize = 28.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = OwnerTextPrimary,
                    tabularNumbers = true
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            HorizontalDivider(color = OwnerDivider, thickness = 1.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Omzet shift",
                        style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
                    )
                    Text(
                        text = if (isPrivacyHidden) "Rp ••••••" else omzet.toRupiahText(),
                        style = PosTypography.price(OwnerGreenInk),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .width(1.dp)
                        .height(32.dp)
                        .background(OwnerDivider)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Transaksi",
                        style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
                    )
                    Text(
                        text = "$transactionCount transaksi",
                        style = PosTypography.price(OwnerTextPrimary),
                        maxLines = 1,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }
}

/**
 * Panel aksi operasional kas: Kas In/Out, Cetak Slip, dan satu tombol utama Tutup Shift.
 */
@Composable
fun KasShiftActionPanel(
    onKasMasukKeluarClick: () -> Unit,
    onPrintShiftSlipClick: () -> Unit,
    onTutupShiftClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            KasUtilityOutlinedButton(
                label = "Kas In/Out",
                icon = Icons.Outlined.SwapVert,
                onClick = onKasMasukKeluarClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("kas-expense-btn")
            )
            KasUtilityOutlinedButton(
                label = "Cetak Slip",
                icon = OwnerIcons.Printer,
                onClick = onPrintShiftSlipClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("kas-print-slip-btn")
            )
        }
        KasCloseShiftPrimaryButton(
            onClick = onTutupShiftClick,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("kas-close-shift-btn")
        )
    }
}

/**
 * Kartu rincian metode pembayaran & arus kas laci inline untuk sisi kiri tampilan tablet.
 */
@Composable
fun KasShiftBreakdownCard(
    uiState: CashReconciliationUiState,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(PosMetrics.CardRadius),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, OwnerCardBorder),
        shadowElevation = 0.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            KasBreakdownSectionContent(
                uiState = uiState,
                showTotalsFooter = false
            )
        }
    }
}

/**
 * Bottom sheet rincian metode pembayaran & arus kas laci untuk layar ponsel.
 */
@Composable
fun ShiftPaymentBreakdownBottomSheet(
    uiState: CashReconciliationUiState,
    onDismiss: () -> Unit,
) {
    val session = uiState.activeSession

    AppSheetModal(
        title = "Rincian Shift & Arus Kas",
        subtitle = "Mulai ${formatFullDateTime(session?.openedAt)}",
        onDismiss = onDismiss,
        maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
        footer = { isTablet ->
            AppSheetFooterContainer(isTablet = isTablet) {
                AppModalSecondaryButton(
                    text = "Tutup",
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            HorizontalDivider(color = OwnerDivider)

            KasBreakdownSectionContent(
                uiState = uiState,
                showTotalsFooter = false
            )
        }
    }
}

@Composable
private fun KasBreakdownSectionContent(
    uiState: CashReconciliationUiState,
    showTotalsFooter: Boolean = true,
) {
    val metrics = remember(uiState.transactions, uiState.cashSales) {
        computeShiftBreakdownMetrics(uiState)
    }
    val session = uiState.activeSession

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Metode pembayaran",
            style = PosTypography.bodyMedium(OwnerTextPrimary)
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PaymentMethodRow(
                icon = Icons.Outlined.Payments,
                title = "Tunai",
                count = metrics.tunaiCount,
                amount = metrics.tunaiTotal,
                accentColor = OwnerGreenInk
            )
            HorizontalDivider(color = OwnerDivider)
            PaymentMethodRow(
                icon = Icons.Outlined.QrCode2,
                title = "QRIS",
                count = metrics.qrisCount,
                amount = metrics.qrisTotal,
                accentColor = OwnerGreenInk
            )
            HorizontalDivider(color = OwnerDivider)
            PaymentMethodRow(
                icon = Icons.Outlined.AccountBalance,
                title = "Transfer Bank",
                count = metrics.transferCount,
                amount = metrics.transferTotal,
                accentColor = OwnerTextPrimary
            )
            HorizontalDivider(color = OwnerDivider)
            PaymentMethodRow(
                icon = OwnerIcons.Receipt,
                title = "Tempo / Hutang",
                count = metrics.tempoCount,
                amount = metrics.tempoTotal,
                accentColor = OwnerAmberInk
            )
            if (showTotalsFooter) {
                HorizontalDivider(color = OwnerLine)
                CashFlowRow(
                    label = "Total omzet penjualan",
                    value = metrics.totalOmzet.toRupiahText(),
                    color = OwnerGreenInk,
                    isBold = true
                )
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Arus kas laci",
            style = PosTypography.bodyMedium(OwnerTextPrimary)
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CashFlowRow("Modal awal", (session?.openingCash ?: BigDecimal.ZERO).toRupiahText(), OwnerTextPrimary)
            CashFlowRow("Penjualan tunai", "+${uiState.cashSales.toRupiahText()}", OwnerGreenInk)
            val totalIn = session?.totalCashIn?.takeIf { it > BigDecimal.ZERO } ?: uiState.totalCashIn
            if (totalIn > BigDecimal.ZERO) {
                CashFlowRow("Kas masuk", "+${totalIn.toRupiahText()}", OwnerGreenInk)
            }
            val totalOut = session?.totalExpenses?.takeIf { it > BigDecimal.ZERO } ?: uiState.totalCashOut
            if (totalOut > BigDecimal.ZERO) {
                CashFlowRow("Kas keluar", "-${totalOut.toRupiahText()}", FieldErrorColor)
            }
            if (showTotalsFooter) {
                HorizontalDivider(color = OwnerLine)
                CashFlowRow(
                    label = "Estimasi kas di laci",
                    value = uiState.systemCash.toRupiahText(),
                    color = OwnerGreenInk,
                    isBold = true
                )
            }
        }
    }
}

/**
 * Daftar aktivitas kas masuk dan kas keluar (petty cash) milik shift berjalan.
 */
@Composable
fun ShiftCashMovementsSection(
    movements: List<CashMovementItem>,
    initialVisibleCount: Int = 5,
    modifier: Modifier = Modifier,
) {
    var showAll by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Aktivitas kas shift ini",
                style = PosTypography.section(OwnerTextPrimary)
            )
            if (movements.isNotEmpty()) {
                Text(
                    text = "${movements.size} catatan",
                    style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
                )
            }
        }

        if (movements.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(PosMetrics.CardRadius),
                color = SurfaceWhite,
                border = BorderStroke(1.dp, OwnerCardBorder),
                shadowElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = SurfaceWhite,
                        border = BorderStroke(1.dp, OwnerCardBorder),
                        shadowElevation = 0.dp,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.SwapVert,
                                contentDescription = null,
                                tint = OwnerTextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = "Belum ada kas masuk atau kas keluar",
                        style = PosTypography.bodyMedium(OwnerTextPrimary),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Catat tambah modal kembalian atau pengeluaran laci lewat tombol Kas In/Out di atas.",
                        style = PosTypography.supporting(OwnerTextMuted),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            val hasOverflow = movements.size > initialVisibleCount
            val shown = remember(movements, initialVisibleCount, showAll) {
                if (showAll) movements else movements.take(initialVisibleCount)
            }
            Surface(
                shape = RoundedCornerShape(PosMetrics.CardRadius),
                color = SurfaceWhite,
                border = BorderStroke(1.dp, OwnerCardBorder),
                shadowElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    shown.forEachIndexed { index, item ->
                        CashMovementRow(item = item)
                        if (index < shown.lastIndex) {
                            HorizontalDivider(color = OwnerDivider, thickness = 1.dp)
                        }
                    }
                    if (hasOverflow) {
                        HorizontalDivider(color = OwnerDivider, thickness = 1.dp)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { showAll = !showAll }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (showAll) {
                                    "Tampilkan ringkas"
                                } else {
                                    "Tampilkan semua (${movements.size})"
                                },
                                style = PosTypography.caption(OwnerGreenInk, FontWeight.SemiBold)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Kartu tautan ringkas dari halaman Kas menuju halaman Riwayat Transaksi penuh.
 */
@Composable
fun ShiftTransactionHistoryLinkCard(
    transactionCount: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(PosMetrics.CardRadius),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, OwnerCardBorder),
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PosMetrics.CardRadius))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("kas-view-all-history")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(28.dp),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.Receipt,
                    tint = OwnerGreenInk,
                    size = 20.dp
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Buka Riwayat Transaksi Shift",
                    style = PosTypography.bodyMedium(OwnerTextPrimary).copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (transactionCount > 0L) {
                        "Lihat $transactionCount nota shift ini, cari struk, cetak ulang, atau void"
                    } else {
                        "Cari struk, filter shift lain, cetak ulang, atau void/refund"
                    },
                    style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = OwnerGreenInk,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun KasUtilityOutlinedButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(PosMetrics.ControlRadius),
        border = BorderStroke(1.dp, OwnerCardBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = SurfaceWhite,
            contentColor = OwnerTextPrimary
        ),
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = modifier.height(PosMetrics.MinTouchTarget)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = OwnerGreenInk,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = PosTypography.bodyMedium(OwnerTextPrimary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun KasCloseShiftPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(PosMetrics.ControlRadius),
        colors = ButtonDefaults.buttonColors(
            containerColor = Brand,
            contentColor = OnBrand
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
        contentPadding = PaddingValues(horizontal = 14.dp),
        modifier = modifier.height(PosMetrics.MinTouchTarget)
    ) {
        Icon(
            imageVector = Icons.Outlined.LockClock,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "Tutup Shift",
            style = PosTypography.bodyMedium(Color.Unspecified).copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PaymentMethodRow(
    icon: ImageVector,
    title: String,
    count: Int,
    amount: BigDecimal,
    accentColor: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(
                    text = title,
                    style = PosTypography.bodyMedium(OwnerTextPrimary)
                )
                Text(
                    text = "$count transaksi",
                    style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
                )
            }
        }
        Text(
            text = amount.toRupiahText(),
            style = PosTypography.price(if (amount > BigDecimal.ZERO) OwnerTextPrimary else OwnerTextMuted)
        )
    }
}

@Composable
private fun CashFlowRow(
    label: String,
    value: String,
    color: Color,
    isBold: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (isBold) PosTypography.bodyMedium(OwnerTextPrimary) else PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
        )
        Text(
            text = value,
            style = if (isBold) PosTypography.price(color) else PosTypography.caption(color, FontWeight.SemiBold)
        )
    }
}

@Composable
private fun CashMovementRow(item: CashMovementItem) {
    val metadata = remember(item.categoryLabel, item.createdAt, item.isPendingSync) {
        listOfNotNull(
            item.categoryLabel?.takeIf { it.isNotBlank() },
            formatTimestamp(item.createdAt),
            "Belum sinkron".takeIf { item.isPendingSync },
        ).joinToString(" · ")
    }
    val amountPrefix = if (item.isCashIn) "+" else "-"
    val amountColor = if (item.isCashIn) OwnerGreenInk else FieldErrorColor

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = item.title,
                style = PosTypography.bodyMedium(OwnerTextPrimary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CashMovementTypeBadge(isCashIn = item.isCashIn)
                if (metadata.isNotBlank()) {
                    Text(
                        text = "· $metadata",
                        style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = "$amountPrefix${item.amount.toRupiahText()}",
            style = PosTypography.price(amountColor),
            maxLines = 1
        )
    }
}

@Composable
private fun CashMovementTypeBadge(isCashIn: Boolean) {
    val (textColor, label) = if (isCashIn) {
        OwnerGreenInk to "Kas Masuk"
    } else {
        FieldErrorColor to "Kas Keluar"
    }

    Text(
        text = label,
        style = PosTypography.caption(textColor, FontWeight.SemiBold),
    )
}
