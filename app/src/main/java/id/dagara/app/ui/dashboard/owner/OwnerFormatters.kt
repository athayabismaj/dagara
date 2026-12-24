package id.dagara.app.ui.dashboard.owner

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

internal fun formatRupiahWhole(amount: BigDecimal): String {
    val safe = amount.coerceAtLeast(BigDecimal.ZERO).setScale(0, RoundingMode.HALF_UP)
    return "Rp ${formatThousandsDots(safe.toPlainString())}"
}

internal fun formatRupiahWhole(amount: Long): String {
    if (amount < 0L) {
        val positive = BigDecimal.valueOf(amount).abs().setScale(0, RoundingMode.HALF_UP)
        return "-Rp ${formatThousandsDots(positive.toPlainString())}"
    }
    return formatRupiahWhole(BigDecimal.valueOf(amount))
}

internal fun formatStockWhole(qty: BigDecimal): String =
    qty.coerceAtLeast(BigDecimal.ZERO).setScale(0, RoundingMode.HALF_UP).toPlainString()

internal fun formatIndonesianDateShort(date: LocalDate): String =
    "${date.dayOfMonth} ${indonesianShortMonth(date.monthValue)} ${date.year}"
