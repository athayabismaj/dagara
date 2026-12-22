package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import id.dagara.app.ui.components.offline.OfflineDataTimestampLabel
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.ui.salestransactions.AdminTransactionHistoryUiState
import id.dagara.app.ui.salestransactions.SalesSortOrder
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerQuickActionSurface
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale


import androidx.compose.foundation.shape.RoundedCornerShape
import id.dagara.app.ui.components.SkeletonBox
import id.dagara.app.ui.theme.OwnerDivider

private val salesHeroSymbols = DecimalFormatSymbols(Locale.forLanguageTag("id-ID")).apply {
    groupingSeparator = '.'
    decimalSeparator = ','
}

internal fun formatSalesHeroAmount(amount: BigDecimal): String {
    val formatter = DecimalFormat("#,##0", salesHeroSymbols)
    return formatter.format(amount.coerceAtLeast(BigDecimal.ZERO))
}

internal inline fun pickFittingSingleLineFontSize(
    candidatesSp: List<Float>,
    maxWidthPx: Int,
    measureWidthPx: (TextUnit) -> Int
): TextUnit {
    candidatesSp.forEach { sizeValue ->
        val candidate = sizeValue.sp
        if (measureWidthPx(candidate) <= maxWidthPx) {
            return candidate
        }
    }
    return candidatesSp.last().sp
}

internal fun formatSalesColumnCompactRupiah(amount: BigDecimal): String =
    formatRupiahCompact(amount.coerceAtLeast(BigDecimal.ZERO).toDouble())

internal fun formatHistoryCountLabel(count: Long, unit: String): String {
    val formatter = DecimalFormat("#,##0", salesHeroSymbols)
    return "${formatter.format(count.coerceAtLeast(0L))} $unit"
}


@Immutable
internal data class OwnerHistoryHeroMetric(
    val label: String,
    val value: String,
    val valueTestTag: String
)

/**
 * Ringkasan penjualan di header hijau (dipakai bersama keadaan kosong dan berisi data):
 * "Total penjualan", "Rp" + nominal penuh (mengecil otomatis hingga 28sp), garis 1dp putih 18%,
 * serta 3 kolom sama lebar (Total transaksi | Lunas | Hutang / DO).
 */

@Composable
internal fun OwnerHistoryHeroSummary(
    totalLabel: String,
    totalAmount: BigDecimal,
    totalTestTag: String,
    metrics: List<OwnerHistoryHeroMetric>,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    Column(modifier = modifier.fillMaxWidth()) {
        OwnerSecondaryAmountHeroSummary(
            label = totalLabel,
            amount = totalAmount,
            amountTestTag = totalTestTag,
            isTablet = isTablet
        )

        if (metrics.isNotEmpty()) {
            Spacer(modifier = Modifier.height(20.dp))

            GreenHeaderStatsCard(
                items = metrics.map { metric ->
                    GreenHeaderStatSpec(
                        label = metric.label,
                        value = metric.value,
                        valueTestTag = metric.valueTestTag
                    )
                },
                verticalPadding = if (isTablet) 14.dp else 16.dp,
                columnHorizontalPadding = if (metrics.size >= 3) 12.dp else 16.dp
            )
        }
    }
}

@Composable
internal fun ReceiptHairlineDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(OwnerDivider)
    )
}

@Composable
internal fun DetailStrukSkeleton() {
    Column(modifier = Modifier.fillMaxWidth()) {
        repeat(4) { index ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkeletonBox(
                    modifier = Modifier
                        .width(96.dp)
                        .height(14.dp),
                    shape = RoundedCornerShape(6.dp)
                )
                SkeletonBox(
                    modifier = Modifier
                        .width(136.dp)
                        .height(16.dp),
                    shape = RoundedCornerShape(6.dp)
                )
            }
            if (index < 3) ReceiptHairlineDivider()
        }

        Spacer(modifier = Modifier.height(32.dp))

        repeat(2) { index ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 52.dp)
                        .height(1.dp)
                        .background(OwnerDivider)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SkeletonBox(
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth(0.6f)
                            .height(16.dp),
                        shape = RoundedCornerShape(6.dp)
                    )
                    SkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth(0.4f)
                            .height(13.dp),
                        shape = RoundedCornerShape(6.dp)
                    )
                }
                SkeletonBox(
                    modifier = Modifier
                        .width(84.dp)
                        .height(15.dp),
                    shape = RoundedCornerShape(6.dp)
                )
            }
        }
    }
}

