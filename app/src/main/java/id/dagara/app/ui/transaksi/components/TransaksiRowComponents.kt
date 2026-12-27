package id.dagara.app.ui.transaksi.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.PurchaseSummary
import id.dagara.app.ui.common.LocalBusinessZone
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.KeuanganDateTile
import id.dagara.app.ui.keuangan.shared.dateIn
import id.dagara.app.ui.keuangan.shared.formatTimeDot
import id.dagara.app.ui.keuangan.shared.parseLocalDate
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.TransaksiStatusDisplay
import id.dagara.app.ui.transaksi.formatRoundedRupiah
import id.dagara.app.ui.transaksi.formatSaleMethodsLabel
import id.dagara.app.ui.transaksi.isWalkInCustomer
import id.dagara.app.ui.transaksi.purchaseSubtitle
import id.dagara.app.ui.transaksi.resolvePurchaseStatusDisplay
import id.dagara.app.ui.transaksi.resolveSaleStatusDisplay
import id.dagara.app.ui.transaksi.saleRowTitle
import java.time.LocalDate

/**
 * Baris transaksi penjualan (tinggi min 68dp, tanpa panah chevron) sesuai `SPESIFIKASI.md` poin 5–6.
 * Pelanggan umum berjudul nomor struk (angka rata lebar) dengan metode & jam di depan keterangan.
 */
@Composable
internal fun TransaksiSaleRow(
    transaction: CashTransaction,
    today: LocalDate,
    showDateTile: Boolean,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    status: TransaksiStatusDisplay = resolveSaleStatusDisplay(transaction.status, colors),
) {
    val walkIn = isWalkInCustomer(transaction.customerName)
    val title = saleRowTitle(transaction)
    val method = formatSaleMethodsLabel(transaction.paymentMethods)
    val zone = LocalBusinessZone.current
    val time = formatTimeDot(transaction.createdAt, zone)
    val subtitle = if (walkIn) "$method · $time · Pelanggan umum" else "$method · $time"
    val date = dateIn(zone, transaction.createdAt)

    TransaksiBaseRow(
        title = title,
        titleTabular = walkIn,
        subtitle = subtitle,
        amountText = formatRoundedRupiah(transaction.total),
        status = status,
        date = date,
        today = today,
        showDateTile = showDateTile,
        isTablet = isTablet,
        colors = colors,
        onClick = onClick,
        modifier = modifier.testTag("transaksi-sale-row-${transaction.id}"),
    )
}

/**
 * Baris nota pembelian (tinggi min 68dp, tanpa panah chevron) sesuai `SPESIFIKASI.md` poin 5–6.
 */
@Composable
internal fun TransaksiPurchaseRow(
    purchase: PurchaseSummary,
    today: LocalDate,
    showDateTile: Boolean,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = resolvePurchaseStatusDisplay(
        status = purchase.status ?: purchase.payableStatus,
        remainingAmount = purchase.remainingAmount,
        dueDate = purchase.dueDate,
        today = today,
        colors = colors,
    )
    val date = parseLocalDate(purchase.receivedAt.ifBlank { purchase.createdAt })

    TransaksiBaseRow(
        title = purchase.supplierName.ifBlank { "Supplier" },
        titleTabular = false,
        subtitle = purchaseSubtitle(purchase),
        amountText = formatRoundedRupiah(purchase.total),
        status = status,
        date = date,
        today = today,
        showDateTile = showDateTile,
        isTablet = isTablet,
        colors = colors,
        onClick = onClick,
        modifier = modifier.testTag("transaksi-purchase-row-${purchase.id}"),
    )
}

@Composable
private fun TransaksiBaseRow(
    title: String,
    titleTabular: Boolean,
    subtitle: String,
    amountText: String,
    status: TransaksiStatusDisplay,
    date: LocalDate?,
    today: LocalDate,
    showDateTile: Boolean,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val horizontalPad = if (isTablet) 20.dp else 16.dp
    val contentAlpha = if (status.isStruckThrough) 0.72f else 1f

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = horizontalPad, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showDateTile) {
            KeuanganDateTile(
                date = date,
                today = today,
                isMuted = status.isStruckThrough,
                colors = colors,
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(
            modifier = Modifier.weight(1f).alpha(contentAlpha),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = keuanganTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.teks,
                    tabularNumbers = titleTabular,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = keuanganTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.teksKedua,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = amountText,
                style = keuanganTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = if (status.isStruckThrough) FontWeight.Medium else FontWeight.SemiBold,
                    color = if (status.isStruckThrough) colors.teksKedua else colors.teks,
                    tabularNumbers = true,
                ).copy(
                    textDecoration = if (status.isStruckThrough) TextDecoration.LineThrough else TextDecoration.None,
                ),
                maxLines = 1,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (status.showDot) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(status.color),
                    )
                }
                Text(
                    text = status.label,
                    style = keuanganTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = if (status.showDot) FontWeight.SemiBold else FontWeight.Medium,
                        color = status.color,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}
