package id.dagara.app.ui.products

import androidx.compose.ui.graphics.Color
import id.dagara.app.ui.theme.TbAmber
import id.dagara.app.ui.theme.TbBackground
import id.dagara.app.ui.theme.TbError
import id.dagara.app.ui.theme.TbGreen
import id.dagara.app.ui.theme.TbGreenDark
import id.dagara.app.ui.theme.TbOutline
import id.dagara.app.ui.theme.TbSurface
import id.dagara.app.ui.theme.TbSurfaceMuted
import id.dagara.app.ui.theme.TbText
import id.dagara.app.ui.theme.TbTextMuted
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

internal val ProductBackground = TbBackground
internal val ProductSurface = TbSurface
internal val ProductPrimary = TbGreen
internal val ProductPrimaryDark = TbGreenDark
internal val ProductText = TbText
internal val ProductMuted = TbTextMuted
internal val ProductLine = TbOutline
internal val ProductSoft = TbSurfaceMuted
internal val ProductDanger = TbError
internal val ProductWarning = TbAmber
internal val ProductInfo = Color(0xFF2563EB)

internal fun String.numericInput(): String {
    return filter { char -> char.isDigit() || char == '.' || char == ',' }
}

internal fun BigDecimal.moneyText(): String {
    val formatter = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID"))
    formatter.maximumFractionDigits = 0
    return formatter.format(this)
}

internal fun BigDecimal.quantityText(): String {
    return setScale(0, java.math.RoundingMode.HALF_UP).toPlainString()
}
