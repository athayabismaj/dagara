package id.dagara.app.ui.dashboard.owner

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Discount
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Percent
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import id.dagara.app.data.remote.AppVersionInfo
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.settings.SettingsRowValue
import id.dagara.app.ui.settings.businessHoursValue
import id.dagara.app.ui.settings.cashRoundingValue
import id.dagara.app.ui.settings.cashierDiscountValue
import id.dagara.app.ui.settings.dataDeliveryValue
import id.dagara.app.ui.settings.documentsValue
import id.dagara.app.ui.settings.paymentValue
import id.dagara.app.ui.settings.printerValue
import id.dagara.app.ui.settings.screenLockValue
import id.dagara.app.ui.settings.taxValue

/** Baris Pengaturan pemilik, urut seperti di layar. [destination] `null` = tidak membuka halaman. */
internal enum class OwnerSettingsItemId(val destination: AdminDestination?) {
    STORE_IDENTITY(AdminDestination.StoreSettings),
    BUSINESS_HOURS(AdminDestination.BusinessHours),
    PAYMENT(AdminDestination.PaymentSettings),
    CASHIER_DISCOUNT(AdminDestination.CashierDiscount),
    CASH_ROUNDING(AdminDestination.CashRounding),
    TAX(AdminDestination.TaxSettings),
    RECEIPT_APPEARANCE(AdminDestination.ReceiptSettings),
    DOCUMENTS(AdminDestination.DocumentSettings),
    DEVICES_PRINTER(AdminDestination.DeviceSettings),
    EMPLOYEES(AdminDestination.UserManagement),
    CASHIER_DEVICES(AdminDestination.CashierDevices),
    ACTIVITY_HISTORY(AdminDestination.OperationalAudit),
    PROFILE(AdminDestination.Profile),
    APP_LOCK(AdminDestination.AppLock),
    SYNC(AdminDestination.SyncCenter),
    DATA_TRANSFER(AdminDestination.DataTransfer),
    HELP(AdminDestination.Help),

    /** Meminta konfirmasi keluar akun. */
    LOGOUT(null),
}

@Immutable
internal data class OwnerSettingsRowModel(
    val id: OwnerSettingsItemId,
    val title: String,
    /** `null` = namanya sudah cukup. */
    val subtitle: String?,
    val icon: ImageVector,
    /** `null` = belum diketahui atau memang tidak punya nilai; barisnya cukup menampilkan penjelasan. */
    val value: SettingsRowValue? = null,
)

@Immutable
internal data class OwnerSettingsSectionModel(
    val title: String,
    val items: List<OwnerSettingsRowModel>,
)

internal fun buildOwnerSettingsSections(state: OwnerSettingsUiState): List<OwnerSettingsSectionModel> {
    fun section(title: String, vararg rows: Pair<AppCapability, OwnerSettingsRowModel>) = OwnerSettingsSectionModel(
        title = title,
        items = rows.filter { (capability, _) -> AppAccessPolicy.can(state.capabilities, capability) }.map { it.second },
    )

    val values = state.values
    val store = values.store
    val isOwner = state.role.trim().equals("OWNER", ignoreCase = true)
    return listOf(
        section(
            "Toko",
            AppCapability.STORE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.STORE_IDENTITY, "Identitas toko", "Nama, alamat, dan nomor telepon", OwnerIcons.Storefront,
                store?.let { SettingsRowValue(it.name) },
            ),
            AppCapability.STORE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.BUSINESS_HOURS, "Jam buka toko", "Kapan kasir bisa buka shift", Icons.Outlined.Schedule,
                values.hours?.let(::businessHoursValue),
            ),
        ),
        section(
            "Pembayaran",
            AppCapability.STORE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.PAYMENT, "Cara bayar", "QRIS dan rekening transfer", Icons.Outlined.AccountBalance,
                store?.let { values.activeAccountCount?.let { count -> paymentValue(store.hasQris, count) } },
            ),
            AppCapability.STORE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.CASHIER_DISCOUNT, "Diskon kasir", "Batas diskon tanpa izinmu", Icons.Outlined.Discount,
                store?.cashierDiscountLimit?.let(::cashierDiscountValue),
            ),
            AppCapability.STORE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.CASH_ROUNDING, "Pembulatan tunai", "Supaya mudah memberi kembalian", Icons.Outlined.Payments,
                store?.let { cashRoundingValue(it.cashRoundingUnit) },
            ),
            AppCapability.STORE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.TAX, "Pajak", "Tarif dan cara hitung", Icons.Outlined.Percent, store?.let(::taxValue),
            ),
        ),
        section(
            "Struk & printer",
            AppCapability.STORE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.RECEIPT_APPEARANCE, "Tampilan struk", "Logo, judul, dan catatan kaki", OwnerIcons.Receipt,
                store?.let { SettingsRowValue(if (it.hasReceiptLogo) "Dengan logo" else "Tanpa logo") },
            ),
            AppCapability.STORE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.DOCUMENTS, "Faktur & surat jalan", "Ketentuan, armada, dan pesan sopir", OwnerIcons.DocumentReport,
                values.documents?.let(::documentsValue),
            ),
            AppCapability.DEVICE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.DEVICES_PRINTER, "Printer & pemindai", "Printer struk dan bunyi pemindai", OwnerIcons.Printer,
                values.device?.let { printerValue(it, state.isPrinterFailing) },
            ),
        ),
        section(
            "Karyawan",
            AppCapability.USER_MANAGEMENT to OwnerSettingsRowModel(
                OwnerSettingsItemId.EMPLOYEES, "Daftar karyawan", "Kasir, peran, dan PIN", OwnerIcons.Customers,
                values.userCount?.let { SettingsRowValue("$it orang") },
            ),
            AppCapability.MANAGE_CASHIER_DEVICES to OwnerSettingsRowModel(
                OwnerSettingsItemId.CASHIER_DEVICES, "HP kasir", "HP yang boleh dipakai berjualan", Icons.Outlined.PhoneAndroid,
                values.cashierPhoneCount?.let { SettingsRowValue(if (it > 0) "$it HP" else "Belum ada") },
            ),
            AppCapability.AUDIT to OwnerSettingsRowModel(
                OwnerSettingsItemId.ACTIVITY_HISTORY, "Riwayat aktivitas", "Catatan perubahan data", OwnerIcons.ActivityClock,
            ),
        ),
        section(
            "Akun",
            AppCapability.BACKOFFICE to OwnerSettingsRowModel(
                OwnerSettingsItemId.PROFILE, "Profil", "Nama, kata sandi, dan PIN", OwnerIcons.UserSingle,
                SettingsRowValue(state.userName),
            ),
            AppCapability.DEVICE_SETTINGS to OwnerSettingsRowModel(
                OwnerSettingsItemId.APP_LOCK, "Kunci aplikasi", "Kunci otomatis dan sidik jari", Icons.Outlined.Lock,
                values.device?.let { screenLockValue(it, isOwner) },
            ),
        ),
        section(
            "Aplikasi",
            AppCapability.SYNC to OwnerSettingsRowModel(
                OwnerSettingsItemId.SYNC, "Sinkronisasi", state.syncSubtitle, OwnerIcons.SyncArrows,
                dataDeliveryValue(state.unsentCount, values.reviewCount, state.failedCount),
            ),
            AppCapability.DATA_TRANSFER to OwnerSettingsRowModel(
                OwnerSettingsItemId.DATA_TRANSFER, "Impor & ekspor data", "Dari dan ke Excel", OwnerIcons.Download,
            ),
            AppCapability.BACKOFFICE to OwnerSettingsRowModel(
                OwnerSettingsItemId.HELP, "Bantuan & info", "Panduan dan info HP ini", Icons.AutoMirrored.Outlined.HelpOutline,
                SettingsRowValue("Versi ${AppVersionInfo.versionName}"),
            ),
            AppCapability.BACKOFFICE to OwnerSettingsRowModel(
                OwnerSettingsItemId.LOGOUT, "Keluar", subtitle = null, icon = OwnerIcons.Logout,
            ),
        ),
    ).filter { it.items.isNotEmpty() }
}

/** Nilai barisnya dipakai untuk yang perlu ditinjau, jadi jumlah yang belum terkirim pindah ke penjelasannya. */
private val OwnerSettingsUiState.syncSubtitle: String
    get() = if (unsentCount > 0 && (values.reviewCount ?: 0) > 0) "$unsentCount data HP ini belum terkirim" else "Kirim data dan tinjau yang bermasalah"
