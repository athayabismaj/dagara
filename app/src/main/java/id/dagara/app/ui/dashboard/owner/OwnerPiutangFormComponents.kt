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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.Receivable
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

@Immutable
internal data class ReceivableSummaryLedgerLine(
    val label: String,
    val value: String,
    val valueColor: Color = Ink,
    val valueWeight: FontWeight = FontWeight.Medium,
    val testTag: String? = null
)

internal fun formatReceivableFormDate(raw: String): String {
    val date = runCatching { LocalDate.parse(raw.trim().take(10)) }.getOrNull() ?: return raw
    return formatIndonesianDateShort(date)
}

internal fun computeReceivableTenorDays(debtDate: String, dueDate: String): Long = runCatching {
    val start = LocalDate.parse(debtDate.trim().take(10))
    val end = LocalDate.parse(dueDate.trim().take(10))
    ChronoUnit.DAYS.between(start, end).coerceAtLeast(0L)
}.getOrDefault(0L)

@Composable
internal fun ReceivableQuickAmountRow(
    currentDigits: String,
    onDigitsChanged: (String) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    val chips = remember {
        listOf(
            "50 rb" to 50_000L,
            "100 rb" to 100_000L,
            "500 rb" to 500_000L,
            "1 jt" to 1_000_000L
        )
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        chips.forEach { (label, stepAmount) ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceWhite)
                    .border(1.dp, OwnerBorder, RoundedCornerShape(10.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            val current = parseWholeRupiahInput(currentDigits) ?: BigDecimal.ZERO
                            val updated = current.add(BigDecimal.valueOf(stepAmount))
                            onDigitsChanged(updated.toPlainString())
                        }
                    )
                    .padding(horizontal = 6.dp, vertical = 8.dp)
                    .testTag("$testTagPrefix-${stepAmount}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+$label",
                    style = ownerTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun ReceivableDatePairFields(
    debtDateLabel: String,
    debtDate: String,
    dueDate: String,
    tenorDays: Long,
    onPickDebtDate: () -> Unit,
    onPickDueDate: () -> Unit,
    debtDateTestTag: String,
    dueDateTestTag: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        DateReadOnlyField(
            label = debtDateLabel,
            displayValue = formatReceivableFormDate(debtDate),
            placeholder = "Pilih tanggal",
            helperText = null,
            onClick = onPickDebtDate,
            testTag = debtDateTestTag,
            modifier = Modifier.weight(1f)
        )
        DateReadOnlyField(
            label = "Jatuh tempo",
            displayValue = formatReceivableFormDate(dueDate),
            placeholder = "Pilih tanggal",
            helperText = "Tenor $tenorDays hari",
            onClick = onPickDueDate,
            testTag = dueDateTestTag,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
internal fun ReceivableFormLedgerSummary(
    title: String,
    lines: List<ReceivableSummaryLedgerLine>,
    finalLabel: String,
    finalValue: String,
    finalValueColor: Color = Brand,
    finalTestTag: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = ownerTextStyle(
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            ),
            modifier = Modifier
                .cssLineBoxHeight(20.dp)
                .semantics { heading() }
        )

        Spacer(modifier = Modifier.height(6.dp))

        lines.forEachIndexed { index, line ->
            ReceivableLedgerRow(
                label = line.label,
                value = line.value,
                valueColor = line.valueColor,
                valueWeight = line.valueWeight,
                valueTestTag = line.testTag
            )
            if (index < lines.lastIndex) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(OwnerDivider)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(OwnerBorder)
        )

        ReceivableLedgerRow(
            label = finalLabel,
            value = finalValue,
            labelWeight = FontWeight.SemiBold,
            labelColor = Ink,
            valueColor = finalValueColor,
            valueWeight = FontWeight.Bold,
            valueSize = 16.sp,
            valueTestTag = finalTestTag
        )
    }
}

@Composable
private fun ReceivableLedgerRow(
    label: String,
    value: String,
    labelWeight: FontWeight = FontWeight.Normal,
    labelColor: Color = Muted,
    valueColor: Color = Ink,
    valueWeight: FontWeight = FontWeight.Medium,
    valueSize: androidx.compose.ui.unit.TextUnit = 15.sp,
    valueTestTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = labelWeight,
                color = labelColor
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(min = 110.dp)
                .cssLineBoxHeight(20.dp)
        )
        Text(
            text = value,
            style = ownerTextStyle(
                fontSize = valueSize,
                lineHeight = 20.sp,
                fontWeight = valueWeight,
                color = valueColor,
                tabularNumbers = true
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier
                .weight(1f)
                .let { if (valueTestTag != null) it.testTag(valueTestTag) else it }
        )
    }
}

internal fun sampleReferenceOwnerReceivableCustomer(): Customer = Customer(
    id = "cust-1",
    name = "TB Sumber Rejeki",
    phone = "0800-0000-0000",
    address = "Jl. Merdeka No. 12",
    isContractor = true,
    creditLimit = BigDecimal("25000000"),
    paymentTermDays = 14,
    isActive = true,
    createdAt = "2026-01-10T08:00:00Z",
    updatedAt = "2026-12-01T08:00:00Z"
)

internal fun formatReceivableShortDate(
    raw: String?,
    today: LocalDate = LocalDate.now(ZoneId.of("Asia/Jakarta"))
): String {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return "-"
    val date = runCatching { LocalDate.parse(trimmed.take(10)) }.getOrNull() ?: return trimmed.take(10)
    return when {
        date.isEqual(today) -> "hari ini"
        date.year == today.year -> "${date.dayOfMonth} ${indonesianShortMonth(date.monthValue)}"
        else -> formatIndonesianDateShort(date)
    }
}

@Composable
internal fun OwnerFinanceActionPill(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    minHeight: Dp = 40.dp
) {
    Row(
        modifier = modifier
            .heightIn(min = minHeight)
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceWhite)
            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OwnerVectorIcon(
            imageVector = icon,
            tint = OwnerTextPrimary,
            size = 15.dp
        )
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerTextPrimary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.cssLineBoxHeight(16.dp)
        )
    }
}

internal fun resolveReceivableInvoiceDisplayTitle(receivable: Receivable): String {
    val legacy = receivable.legacyInvoiceNumber?.trim().orEmpty()
    if (legacy.isNotEmpty()) return legacy
    val trx = receivable.transactionId?.trim().orEmpty()
    if (trx.isNotEmpty()) return trx
    val suffix = receivable.id.trim().takeLast(6).uppercase(Locale.ROOT)
    return when (receivable.source.trim().uppercase(Locale.ROOT)) {
        "OPENING_BALANCE" -> "Saldo awal ($suffix)"
        "ADJUSTMENT" -> "Penyesuaian ($suffix)"
        else -> "Nota $suffix"
    }
}

@Composable
internal fun DetailLedgerActionChip(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    isPrimary: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val containerColor = SurfaceWhite
    val borderColor = when {
        !enabled -> OwnerBorder
        isPrimary -> Brand
        else -> OwnerBorder
    }
    val contentColor = when {
        !enabled -> Muted
        isPrimary -> Brand
        else -> Ink
    }

    Row(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OwnerVectorIcon(
            imageVector = icon,
            tint = contentColor,
            size = 18.dp
        )
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.cssLineBoxHeight(18.dp)
        )
    }
}

@Composable
internal fun DetailLedgerDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(OwnerDivider)
    )
}

@Composable
internal fun DetailLedgerSummaryRow(
    label: String,
    value: String,
    labelWeight: FontWeight = FontWeight.Normal,
    labelColor: Color = Muted,
    valueColor: Color = Ink,
    valueWeight: FontWeight = FontWeight.Medium,
    valueSize: androidx.compose.ui.unit.TextUnit = 15.sp,
    valueTestTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = labelWeight,
                color = labelColor
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(min = 110.dp)
                .cssLineBoxHeight(20.dp)
        )
        Text(
            text = value,
            style = ownerTextStyle(
                fontSize = valueSize,
                lineHeight = 20.sp,
                fontWeight = valueWeight,
                color = valueColor,
                tabularNumbers = true
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier
                .weight(1f)
                .let { if (valueTestTag != null) it.testTag(valueTestTag) else it }
        )
    }
}

internal fun sampleReferenceOwnerReceivables(
    today: LocalDate = LocalDate.now(ZoneId.of("Asia/Jakarta"))
): List<Receivable> = listOf(
    Receivable(
        id = "rcv-1",
        customerId = "cust-1",
        customerName = "TB Sumber Rejeki",
        transactionId = "TRX-20261120-001",
        source = "SALE",
        amount = BigDecimal("2500000"),
        paidAmount = BigDecimal("750000"),
        remainingAmount = BigDecimal("1750000"),
        debtDate = today.minusDays(14).toString(),
        dueDate = today.minusDays(4).toString(),
        status = "PARTIAL",
        legacyInvoiceNumber = null,
        notes = null,
        createdBy = "owner-1",
        isActive = true,
        createdAt = "2026-11-18T10:00:00Z"
    ),
    Receivable(
        id = "rcv-2",
        customerId = "cust-1",
        customerName = "TB Sumber Rejeki",
        transactionId = "TRX-20261125-004",
        source = "SALE",
        amount = BigDecimal("1200000"),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal("1200000"),
        debtDate = today.minusDays(7).toString(),
        dueDate = today.plusDays(3).toString(),
        status = "UNPAID",
        legacyInvoiceNumber = null,
        notes = null,
        createdBy = "owner-1",
        isActive = true,
        createdAt = "2026-11-25T14:00:00Z"
    ),
    Receivable(
        id = "rcv-3",
        customerId = "cust-2",
        customerName = "CV Karya Mandiri",
        transactionId = "TRX-20261128-009",
        source = "SALE",
        amount = BigDecimal("1850000"),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal("1850000"),
        debtDate = today.minusDays(5).toString(),
        dueDate = today.toString(),
        status = "UNPAID",
        legacyInvoiceNumber = null,
        notes = null,
        createdBy = "owner-1",
        isActive = true,
        createdAt = "2026-11-28T09:15:00Z"
    ),
    Receivable(
        id = "rcv-4",
        customerId = "cust-3",
        customerName = "Pak Hendra",
        transactionId = "TRX-20261201-012",
        source = "SALE",
        amount = BigDecimal("950000"),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal("950000"),
        debtDate = today.minusDays(1).toString(),
        dueDate = today.plusDays(10).toString(),
        status = "UNPAID",
        legacyInvoiceNumber = null,
        notes = null,
        createdBy = "owner-1",
        isActive = true,
        createdAt = "2026-12-01T11:30:00Z"
    ),
    Receivable(
        id = "rcv-5",
        customerId = "cust-4",
        customerName = "Mandor Slamet",
        transactionId = "TRX-20261110-003",
        source = "SALE",
        amount = BigDecimal("1100000"),
        paidAmount = BigDecimal("1100000"),
        remainingAmount = BigDecimal.ZERO,
        debtDate = today.minusDays(22).toString(),
        dueDate = today.minusDays(8).toString(),
        status = "PAID",
        legacyInvoiceNumber = null,
        notes = null,
        createdBy = "owner-1",
        isActive = true,
        createdAt = "2026-11-10T08:00:00Z"
    )
)
