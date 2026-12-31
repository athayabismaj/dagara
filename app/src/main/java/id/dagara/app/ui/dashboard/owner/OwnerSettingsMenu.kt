package id.dagara.app.ui.dashboard.owner

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Percent
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.automirrored.outlined.Rule
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.dashboard.admin.AdminDestination

/** Isi halaman Pengaturan pemilik. [destination] `null` = tindakan, bukan halaman. */
internal enum class OwnerSettingsItemId(val destination: AdminDestination?) {
    STORE_IDENTITY(AdminDestination.StoreSettings),
    TAX(AdminDestination.TaxSettings),
    PAYMENT(AdminDestination.PaymentSettings),
    RECEIPT_APPEARANCE(AdminDestination.ReceiptSettings),
    DOCUMENTS(AdminDestination.DocumentSettings),
    CASHIER_DISCOUNT(AdminDestination.CashierDiscount),
    CASH_ROUNDING(AdminDestination.CashRounding),
    BUSINESS_HOURS(AdminDestination.BusinessHours),
    USERS_ACCESS(AdminDestination.UserManagement),
    CASHIER_DEVICES(AdminDestination.CashierDevices),
    DEVICES_PRINTER(AdminDestination.DeviceSettings),
    APP_LOCK(AdminDestination.AppLock),
    ACTIVITY_HISTORY(AdminDestination.OperationalAudit),
    SYNC(AdminDestination.SyncCenter),
    SYNC_REVIEWS(AdminDestination.SyncReviews),
    DATA_IMPORT(AdminDestination.ImportData),
    DATA_EXPORT(AdminDestination.ExportData),
    PROFILE(AdminDestination.Profile),
    ACTIVE_SESSIONS(AdminDestination.ActiveSessions),
    HELP(AdminDestination.Help),
    SETUP_GUIDE(AdminDestination.SetupGuide),
    ABOUT(AdminDestination.About),
    LOGOUT_ALL_DEVICES(null),
}

@Immutable
internal data class OwnerSettingsRowModel(
    val id: OwnerSettingsItemId,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val badgeText: String? = null,
    val badgeTone: OwnerSettingsBadgeTone = OwnerSettingsBadgeTone.NONE,
    val isDanger: Boolean = false,
)

internal enum class OwnerSettingsBadgeTone {
    NONE,
    WARNING,
    SUCCESS,
    PLAIN,
}

@Immutable
internal data class OwnerSettingsSectionModel(
    val title: String,
    val items: List<OwnerSettingsRowModel>,
)

internal fun buildOwnerSettingsSections(state: OwnerSettingsUiState): List<OwnerSettingsSectionModel> {
    fun can(capability: AppCapability) = AppAccessPolicy.can(state.capabilities, capability)

    fun section(title: String, vararg rows: Pair<AppCapability, OwnerSettingsRowModel>) =
        OwnerSettingsSectionModel(title, rows.filter { (capability, _) -> can(capability) }.map { it.second })

    return listOf(
        section(
            "Toko",
            AppCapability.STORE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.STORE_IDENTITY, "Identitas toko", "Nama, alamat, dan nomor telepon", OwnerIcons.Storefront,
            ),
            AppCapability.STORE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.TAX, "Pajak", "Tarif dan cara hitung", Icons.Outlined.Percent,
            ),
            AppCapability.STORE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.PAYMENT, "Pembayaran", "QRIS dan rekening transfer", Icons.Outlined.AccountBalance,
            ),
            AppCapability.STORE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.RECEIPT_APPEARANCE, "Tampilan struk", "Logo, judul, dan catatan kaki", OwnerIcons.Receipt,
            ),
            AppCapability.STORE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.DOCUMENTS, "Faktur & surat jalan", "Ketentuan, armada, dan pesan sopir", OwnerIcons.DocumentReport,
            ),
            AppCapability.STORE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.CASHIER_DISCOUNT, "Diskon kasir", "Batas diskon tanpa izinmu", Icons.AutoMirrored.Outlined.Rule,
            ),
            AppCapability.STORE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.CASH_ROUNDING, "Pembulatan tunai", "Supaya mudah memberi kembalian", Icons.AutoMirrored.Outlined.Rule,
            ),
            AppCapability.STORE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.BUSINESS_HOURS, "Jam buka toko", "Kapan kasir bisa buka shift", Icons.Outlined.Schedule,
            ),
        ),
        section(
            "Karyawan & perangkat",
            AppCapability.USER_MANAGEMENT to OwnerSettingsRowModel(
                OwnerSettingsItemId.USERS_ACCESS, "Pengguna & akses", "Kasir, peran, dan PIN", OwnerIcons.UserSingle,
            ),
            AppCapability.MANAGE_CASHIER_DEVICES to OwnerSettingsRowModel(
                OwnerSettingsItemId.CASHIER_DEVICES, "Perangkat kasir", "Semua HP yang dipakai berjualan", Icons.Outlined.PhoneAndroid,
            ),
            AppCapability.DEVICE_SETTINGS to OwnerSettingsRowModel(
                id = OwnerSettingsItemId.DEVICES_PRINTER,
                title = "Printer & pemindai",
                subtitle = "Printer struk dan bunyi pemindai",
                icon = OwnerIcons.Printer,
                badgeText = if (state.isPrinterConfigured) null else "Atur",
                badgeTone = if (state.isPrinterConfigured) OwnerSettingsBadgeTone.NONE else OwnerSettingsBadgeTone.WARNING,
            ),
            AppCapability.AUDIT to OwnerSettingsRowModel(
                OwnerSettingsItemId.ACTIVITY_HISTORY, "Riwayat aktivitas", "Catatan perubahan data", OwnerIcons.ActivityClock,
            ),
        ),
        section(
            "Data",
            AppCapability.SYNC to OwnerSettingsRowModel(
                id = OwnerSettingsItemId.SYNC,
                title = "Pengiriman data",
                subtitle = "Data HP ini yang belum terkirim",
                icon = OwnerIcons.SyncArrows,
                badgeText = if (state.isSynced) "Terkirim" else "Menunggu",
                badgeTone = if (state.isSynced) OwnerSettingsBadgeTone.SUCCESS else OwnerSettingsBadgeTone.WARNING,
            ),
            AppCapability.SYNC to OwnerSettingsRowModel(
                id = OwnerSettingsItemId.SYNC_REVIEWS,
                title = "Perlu ditinjau",
                subtitle = "Data kasir yang butuh keputusanmu",
                icon = Icons.Outlined.Inbox,
                badgeText = state.pendingSyncReviewCount.takeIf { it > 0 }?.toString(),
                badgeTone = if (state.pendingSyncReviewCount > 0) OwnerSettingsBadgeTone.WARNING else OwnerSettingsBadgeTone.NONE,
            ),
            AppCapability.MANAGE_INVENTORY to OwnerSettingsRowModel(
                OwnerSettingsItemId.DATA_IMPORT, "Impor data", "Produk, pelanggan, supplier, dan saldo awal", OwnerIcons.Plus,
            ),
            AppCapability.FINANCIAL_ANALYTICS to OwnerSettingsRowModel(
                OwnerSettingsItemId.DATA_EXPORT, "Ekspor data", "Unduh laporan dalam format CSV", OwnerIcons.Download,
            ),
        ),
        section(
            "Akun",
            AppCapability.BACKOFFICE to OwnerSettingsRowModel(
                OwnerSettingsItemId.PROFILE, "Profil", "Nama, kata sandi, dan PIN", OwnerIcons.UserSingle,
            ),
            AppCapability.DEVICE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.APP_LOCK, "Kunci aplikasi", "Kunci otomatis dan sidik jari", Icons.Outlined.Lock,
            ),
            AppCapability.BACKOFFICE to OwnerSettingsRowModel(
                OwnerSettingsItemId.ACTIVE_SESSIONS, "Sesi login aktif", "HP yang sedang masuk ke akunmu", Icons.Outlined.Shield,
            ),
        ),
        section(
            "Bantuan",
            AppCapability.BACKOFFICE to OwnerSettingsRowModel(
                OwnerSettingsItemId.HELP, "Bantuan & dukungan", "Hubungi kami dan salin info aplikasi", Icons.AutoMirrored.Outlined.HelpOutline,
            ),
            AppCapability.STORE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.SETUP_GUIDE, "Panduan memulai", "Langkah menyiapkan toko", Icons.Outlined.Checklist,
            ),
            AppCapability.BACKOFFICE to OwnerSettingsRowModel(
                OwnerSettingsItemId.ABOUT, "Tentang Dagara", "Versi aplikasi", Icons.Outlined.Info,
            ),
        ),
        section(
            "Tindakan berbahaya",
            AppCapability.BACKOFFICE to OwnerSettingsRowModel(
                id = OwnerSettingsItemId.LOGOUT_ALL_DEVICES,
                title = "Keluar semua perangkat",
                subtitle = "Semua HP harus masuk lagi",
                icon = Icons.Outlined.Lock,
                isDanger = true,
            ),
        ),
    ).filter { it.items.isNotEmpty() }
}
