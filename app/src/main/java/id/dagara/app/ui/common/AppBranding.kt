package id.dagara.app.ui.common

import androidx.compose.runtime.staticCompositionLocalOf
import id.dagara.app.data.local.database.CachedStoreConfig
import id.dagara.app.data.local.database.CachedTerminalConfig
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.data.remote.dto.ReceiptBankAccountDto
import java.io.File

/**
 * Single source of truth for app-level product branding and neutral fallback labels
 * when store or terminal identity has not been configured yet.
 */
object AppBranding {
    const val PRODUCT_NAME = "Dagara"
    const val UNREGISTERED_TERMINAL_LABEL = "Belum terdaftar"
}

data class ReceiptIdentityUi(
    val outletId: String? = null,
    val showLogoOnReceipt: Boolean = false,
    val logoFile: File? = null,
    val receiptLogoUrl: String? = null,
    val qrisFile: File? = null,
    val qrisUrl: String? = null,
    val bankAccounts: List<ReceiptBankAccountDto> = emptyList(),
)

val LocalStoreIdentity = staticCompositionLocalOf { CachedStoreConfig() }
val LocalTerminalIdentity = staticCompositionLocalOf { CachedTerminalConfig() }
val LocalReceiptIdentity = staticCompositionLocalOf { ReceiptIdentityUi() }
val LocalDocumentProfile = staticCompositionLocalOf { DocumentBusinessProfile() }

fun CachedStoreConfig.displayStoreName(): String = storeName.trim()

fun CachedStoreConfig.displayReceiptTitle(): String {
    return storeName.trim().ifBlank { receiptHeader?.trim().orEmpty() }.uppercase()
}

fun CachedStoreConfig.displayReceiptSubtitle(): String {
    return receiptHeader?.trim()
        ?.takeIf { it.isNotBlank() && !it.equals(storeName.trim(), ignoreCase = true) }
        .orEmpty()
}

fun CachedStoreConfig.displayContactLine(): String {
    return listOfNotNull(
        address?.trim()?.takeIf(String::isNotBlank),
        phone?.trim()?.takeIf(String::isNotBlank),
    ).joinToString(" • ")
}

fun CachedTerminalConfig.displayTerminalCode(): String {
    return terminalCode?.trim()?.takeIf(String::isNotBlank) ?: AppBranding.UNREGISTERED_TERMINAL_LABEL
}

fun CachedTerminalConfig.displayTerminalLabel(storeName: String): String {
    val cleanLabel = label?.trim()?.takeIf(String::isNotBlank)
    if (cleanLabel != null) return cleanLabel
    val cleanCode = terminalCode?.trim()?.takeIf(String::isNotBlank)
    if (cleanCode != null) return cleanCode
    return storeName.trim().takeIf(String::isNotBlank) ?: AppBranding.UNREGISTERED_TERMINAL_LABEL
}
