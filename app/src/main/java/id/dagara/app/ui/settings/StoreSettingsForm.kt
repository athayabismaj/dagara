package id.dagara.app.ui.settings

import id.dagara.app.data.model.DocumentSettingsValidator
import id.dagara.app.data.model.StoreSettings
import id.dagara.app.data.model.UpdateStoreSettingsCommand
import id.dagara.app.ui.common.readNumber
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/** Halaman pengaturan toko. Tiap halaman hanya mengirim kolom miliknya sendiri. */
internal enum class StoreSettingsPage { IDENTITY, TAX, RECEIPT, DISCOUNT, ROUNDING }

internal enum class StoreSettingsField(val serverNames: Set<String>, val label: String) {
    NAME(setOf("name", "storename"), "Nama toko"),
    BRANCH_LABEL(setOf("branchlabel"), "Label cabang"),
    ADDRESS(setOf("address"), "Alamat toko"),
    PHONE(setOf("phone"), "Nomor telepon"),
    TAX_RATE(setOf("taxrate"), "Tarif pajak"),
    TAX_LABEL(setOf("taxlabel"), "Label pajak"),
    CASHIER_DISCOUNT(setOf("cashierdiscountlimitpct", "cashierdiscountlimitpercent"), "Batas diskon kasir"),
    ;

    companion object {
        fun fromServer(rawField: String): StoreSettingsField? {
            val normalized = rawField.trim().lowercase(Locale.ROOT).replace("_", "")
            return entries.firstOrNull { normalized in it.serverNames }
        }
    }
}

internal data class StoreSettingsForm(
    val storeName: String = "",
    val branchLabel: String = "",
    val address: String = "",
    val phone: String = "",
    val receiptHeader: String = "",
    val receiptFooter: String = "",
    val taxEnabled: Boolean = false,
    val taxRate: String = "11",
    val taxMode: String = "EXCLUDE",
    val taxLabel: String = "PPN",
    val cashRoundingUnit: Int = 0,
    val cashRoundingRule: String = "NEAREST",
    val cashierDiscountLimit: String = "10",
) {
    fun hasTaxChangesFrom(other: StoreSettingsForm): Boolean =
        taxEnabled != other.taxEnabled || taxMode != other.taxMode || decimalOrNull(taxRate) != decimalOrNull(other.taxRate)
}

internal fun StoreSettings.toForm() = StoreSettingsForm(
    storeName = storeName,
    branchLabel = branchLabel.orEmpty(),
    address = address.orEmpty(),
    phone = phone.orEmpty(),
    receiptHeader = receiptHeader.orEmpty(),
    receiptFooter = receiptFooter.orEmpty(),
    taxEnabled = taxEnabled,
    taxRate = taxRate.stripTrailingZeros().toPlainString(),
    taxMode = taxMode,
    taxLabel = taxLabel,
    cashRoundingUnit = cashRoundingUnit,
    cashRoundingRule = cashRoundingRule,
    cashierDiscountLimit = cashierDiscountLimitPercent.stripTrailingZeros().toPlainString(),
)

/** Batas nilai sama dengan backend (`validateUpdateSettingsInput`, `ValidateEntityName`). */
internal object StoreSettingsLimits {
    const val NAME = 150
    const val TAX_LABEL = 50
    const val DECIMALS = 2
    val PERCENT: ClosedRange<BigDecimal> = BigDecimal.ZERO..BigDecimal(100)
}

internal fun StoreSettingsForm.validate(page: StoreSettingsPage): Map<StoreSettingsField, String> = buildMap {
    when (page) {
        StoreSettingsPage.IDENTITY -> {
            if (storeName.isBlank()) {
                put(StoreSettingsField.NAME, "Nama toko tidak boleh kosong.")
            } else if (storeName.trim().characterCount() > StoreSettingsLimits.NAME) {
                put(StoreSettingsField.NAME, "Nama toko maksimal ${StoreSettingsLimits.NAME} huruf.")
            }
            DocumentSettingsValidator.validateBranchLabel(branchLabel)?.let { put(StoreSettingsField.BRANCH_LABEL, it) }
        }
        StoreSettingsPage.TAX -> {
            if (!isValidPercent(taxRate)) {
                put(StoreSettingsField.TAX_RATE, "Tarif pajak harus antara 0 - 100 dan maksimal 2 desimal.")
            }
            if (taxLabel.trim().characterCount() > StoreSettingsLimits.TAX_LABEL) {
                put(StoreSettingsField.TAX_LABEL, "Label pajak maksimal ${StoreSettingsLimits.TAX_LABEL} huruf.")
            }
        }
        StoreSettingsPage.RECEIPT, StoreSettingsPage.ROUNDING -> Unit
        StoreSettingsPage.DISCOUNT -> {
            if (!isValidPercent(cashierDiscountLimit)) {
                put(StoreSettingsField.CASHIER_DISCOUNT, "Batas diskon kasir harus antara 0 - 100 dan maksimal 2 desimal.")
            }
        }
    }
}

/** Panggil hanya setelah [validate] kosong. */
internal fun StoreSettingsForm.toCommand(page: StoreSettingsPage): UpdateStoreSettingsCommand = when (page) {
    StoreSettingsPage.IDENTITY -> UpdateStoreSettingsCommand(
        storeName = storeName.trim(),
        branchLabel = branchLabel.trim(),
        address = address.trim(),
        phone = phone.trim(),
    )
    StoreSettingsPage.TAX -> UpdateStoreSettingsCommand(
        taxEnabled = taxEnabled,
        taxRate = decimalOrNull(taxRate)?.setScale(StoreSettingsLimits.DECIMALS, RoundingMode.HALF_UP),
        taxMode = taxMode,
        taxLabel = taxLabel.trim().ifBlank { "PPN" },
    )
    StoreSettingsPage.RECEIPT -> UpdateStoreSettingsCommand(
        receiptHeader = receiptHeader.trim(),
        receiptFooter = receiptFooter.trim(),
    )
    StoreSettingsPage.DISCOUNT -> UpdateStoreSettingsCommand(
        cashierDiscountLimitPercent = decimalOrNull(cashierDiscountLimit)
            ?.setScale(StoreSettingsLimits.DECIMALS, RoundingMode.HALF_UP),
    )
    StoreSettingsPage.ROUNDING -> UpdateStoreSettingsCommand(
        cashRoundingUnit = cashRoundingUnit,
        cashRoundingRule = cashRoundingRule,
    )
}

private fun isValidPercent(raw: String): Boolean {
    val value = decimalOrNull(raw) ?: return false
    return value in StoreSettingsLimits.PERCENT && value.scale() <= StoreSettingsLimits.DECIMALS
}

private fun decimalOrNull(raw: String): BigDecimal? = readNumber(raw)

/** Server menghitung per karakter; `length` Kotlin menghitung emoji sebagai dua. */
private fun String.characterCount(): Int = codePointCount(0, length)
