package id.dagara.app.data.local.model

object AppSettingKeys {
    const val DATA_MODE = "app_data_mode"
    /**
     * Cetak struk otomatis. Sengaja bukan `device_auto_print_receipt`: kunci lama itu tersimpan menyala di banyak HP tanpa
     * pernah dipilih kasir, jadi nilainya tidak boleh terbawa.
     */
    const val AUTO_PRINT_SALE = "device_auto_print_sale"
    const val PAPER_SIZE = "device_paper_size"
    const val PRINTER_CONNECTION_TYPE = "device_printer_connection_type"
    const val PRINTER_BLUETOOTH_ADDRESS = "device_printer_bluetooth_address"
    const val PRINTER_BLUETOOTH_NAME = "device_printer_bluetooth_name"
    const val PRINTER_AUTO_CUT = "device_printer_auto_cut"
    const val PRINTER_OPEN_DRAWER = "device_printer_open_drawer"
    const val AUTO_LOCK_MINUTES = "device_auto_lock_minutes"
    const val OWNER_BIOMETRIC_UNLOCK = "device_owner_biometric_unlock"
    const val IDLE_LAST_ACTIVITY_ELAPSED = "device_idle_last_activity_elapsed"
    const val IDLE_LAST_ACTIVITY_BOOT_COUNT = "device_idle_last_activity_boot_count"
    const val PIN_CONFIRMED_PREFIX = "device_pin_confirmed_"
    const val SCANNER_SOUND_FEEDBACK = "device_scanner_sound_feedback"
    const val SCANNER_VIBRATE_FEEDBACK = "device_scanner_vibrate_feedback"
    const val CACHED_STORE_NAME = "store_cached_name"
    const val CACHED_STORE_BRANCH_LABEL = "store_cached_branch_label"
    const val CACHED_STORE_ADDRESS = "store_cached_address"
    const val CACHED_STORE_PHONE = "store_cached_phone"
    const val CACHED_STORE_RECEIPT_HEADER = "store_cached_receipt_header"
    const val CACHED_STORE_RECEIPT_FOOTER = "store_cached_receipt_footer"
    const val CACHED_STORE_NPWP = "store_cached_npwp"
    const val CACHED_TAX_ENABLED = "store_cached_tax_enabled"
    const val CACHED_TAX_RATE = "store_cached_tax_rate"
    const val CACHED_TAX_MODE = "store_cached_tax_mode"
    const val CACHED_TAX_LABEL = "store_cached_tax_label"
    const val CACHED_CASH_ROUNDING_UNIT = "store_cached_cash_rounding_unit"
    const val CACHED_CASH_ROUNDING_RULE = "store_cached_cash_rounding_rule"
    const val SYNC_LAST_SUCCESS_PREFIX = "sync_last_success_at_"
    const val TRUSTED_CLOCK_SERVER_ANCHOR_MILLIS = "trusted_clock_server_anchor_millis"
    const val TRUSTED_CLOCK_ELAPSED_ANCHOR_MILLIS = "trusted_clock_elapsed_anchor_millis"
    const val TRUSTED_CLOCK_BOOT_COUNT = "trusted_clock_boot_count"
    const val TRUSTED_CLOCK_LAST_TRUSTED_MILLIS = "trusted_clock_last_trusted_millis"
    const val SYNC_TIME_CONFLICT_RECOVERED_PREFIX = "sync_time_conflict_recovered_"
    const val HISTORY_CACHE_LAST_RETENTION_MILLIS = "history_cache_last_retention_millis"
    const val LOCAL_DATA_LAST_RETENTION_MILLIS = "local_data_last_retention_millis"
    const val TERMINAL_CODE = "device_terminal_code"
    const val TERMINAL_LABEL = "device_terminal_label"
    const val TERMINAL_SYNCED_AT = "device_terminal_synced_at"
    const val OWNER_BALANCE_HIDDEN = "owner_balance_hidden"
    const val OWNER_SIDEBAR_COLLAPSED = "owner_sidebar_collapsed"
    /** Tab terakhir halaman Kategori & satuan di perangkat ini ("kategori"/"satuan"). */
    const val KATEGORI_SATUAN_LAST_TAB = "kategori_satuan_last_tab"
    const val OWNER_NOTIF_READ_PREFIX = "owner_notif_read_"
    const val ACTIVE_TENANT_ID = "active_tenant_id"
    const val ACTIVE_TENANT_CODE = "active_tenant_code"
    const val ACTIVE_TENANT_NAME = "active_tenant_name"
    const val OFFLINE_PIN_VALID_DAYS = "store_offline_pin_valid_days"
    const val LAST_CASHIER_TENANT_CODE = "device_last_cashier_tenant_code"
    const val LAST_LOGIN_MODE = "device_last_login_mode"

    // Fase 11b-1: delta sync katalog (/api/v1) & identitas struk dari GET /settings.
    const val DELTA_CURSOR_PREFIX = "delta_cursor_"
    /** Harga beli di katalog dikosongkan untuk kasir; pemilik yang masuk berikutnya mengisinya lagi. */
    const val PURCHASE_PRICES_CLEARED = "purchase_prices_cleared"
    const val CACHED_CASHIER_DISCOUNT_LIMIT_PCT = "cached_cashier_discount_limit_pct"
    const val CACHED_SHOW_LOGO_ON_RECEIPT = "cached_show_logo_on_receipt"
    const val CACHED_RECEIPT_LOGO_URL = "cached_receipt_logo_url"
    const val CACHED_QRIS_URL = "cached_qris_url"
    const val CACHED_RECEIPT_BANK_ACCOUNTS_JSON = "cached_receipt_bank_accounts_json"
    const val CACHED_OUTLET_ID = "cached_outlet_id"
    const val CACHED_DOCUMENT_SETTINGS_JSON = "cached_document_settings_json"
    const val CACHED_DOCUMENT_SETTINGS_TENANT_ID = "cached_document_settings_tenant_id"
    /** Ajakan membatalkan nota pembelian yang sudah ada gantinya, per usaha, pengguna, dan nota. */
    const val PURCHASE_VOID_REMINDER_PREFIX = "purchase_void_reminder_"
    /** Nama akun yang pernah masuk di HP ini, per pengguna. */
    const val DEVICE_USER_NAME_PREFIX = "device_user_name_"
    /** Jam buka terakhir dari server, per toko. */
    const val BUSINESS_HOURS_PREFIX = "business_hours_"
    /** Jawaban server bahwa toko sedang tutup, per toko. Sengaja tidak ikut terhapus saat ganti usaha. */
    const val SHOP_CLOSED_REFUSAL_PREFIX = "shop_closed_refusal_"
    /** Kiriman Buka shift online yang belum pasti, per kunci. Tidak ikut terhapus saat ganti usaha: tanpa ini shift bisa ganda. */
    const val ONLINE_SHIFT_OPENING_PREFIX = "online_shift_opening_"
    const val ONBOARDING_FULLSCREEN_SEEN_PREFIX = "onboarding_fullscreen_seen_"
}
