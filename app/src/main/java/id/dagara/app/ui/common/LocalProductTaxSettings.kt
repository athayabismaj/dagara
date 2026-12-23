package id.dagara.app.ui.common

import androidx.compose.runtime.staticCompositionLocalOf
import id.dagara.app.data.local.database.CachedStoreConfig
import id.dagara.app.domain.pricing.PricingSettings
import id.dagara.app.domain.pricing.TaxMode

/** Pengaturan pajak usaha saat ini, dipakai untuk menghitung margin dari isian yang sedang diketik. */
internal val LocalProductTaxSettings = staticCompositionLocalOf { PricingSettings() }

internal fun CachedStoreConfig.toProductTaxSettings(): PricingSettings = PricingSettings(
    taxEnabled = taxEnabled,
    taxRate = taxRate,
    taxMode = if (taxMode.equals("INCLUDE", ignoreCase = true)) TaxMode.INCLUDE else TaxMode.EXCLUDE,
)
