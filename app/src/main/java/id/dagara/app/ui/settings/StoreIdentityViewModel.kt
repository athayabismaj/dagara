package id.dagara.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.media.PreparedReceiptLogo
import id.dagara.app.data.media.ReceiptMediaKind
import id.dagara.app.data.media.ReceiptMediaLocalCache
import id.dagara.app.data.model.DocumentSettingsValidator
import id.dagara.app.data.model.StoreSettings
import id.dagara.app.data.model.UpdateStoreSettingsCommand
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.formatValidationReasonIndonesian
import id.dagara.app.data.remote.toValidationErrorDetail
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.StoreSettingsRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.common.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Satu baris yang bisa diubah di Identitas toko. */
internal enum class IdentityField(val label: String) {
    BUSINESS_NAME("Nama usaha"),
    STORE_NAME("Nama toko"),
    BRANCH("Nama cabang"),
    PHONE("Telepon"),
    ADDRESS("Alamat"),
}

internal data class StoreIdentityUiState(
    val isLoading: Boolean = true,
    /** Ada data untuk ditampilkan, dari server atau yang tersimpan di HP. */
    val isLoaded: Boolean = false,
    val loadError: String? = null,
    /** Server tidak menjawab; yang tampil data terakhir di HP. */
    val isStale: Boolean = false,
    val businessName: String = "",
    val storeName: String = "",
    val branchLabel: String = "",
    val phone: String = "",
    val address: String = "",
    val businessCode: String = "",
    val timezone: String = "",
    val logoUrl: String? = null,
    val logoFilePath: String? = null,
    /** Naik setiap logo diganti: berkasnya bernama sama, jadi gambar harus dibaca ulang. */
    val logoVersion: Int = 0,
    val isLogoBusy: Boolean = false,
    val logoError: String? = null,
    val editing: IdentityField? = null,
    /** Nilai saat lembar dibuka. */
    val opened: String = "",
    val draft: String = "",
    val fieldError: String? = null,
    val isSaving: Boolean = false,
) {
    fun value(field: IdentityField): String = when (field) {
        IdentityField.BUSINESS_NAME -> businessName
        IdentityField.STORE_NAME -> storeName
        IdentityField.BRANCH -> branchLabel
        IdentityField.PHONE -> phone
        IdentityField.ADDRESS -> address
    }
}

internal const val IDENTITY_NEEDS_INTERNET = "Butuh internet. Coba lagi setelah tersambung."
internal const val LOGO_UNREADABLE = "Berkas ini tidak bisa dibaca sebagai gambar. Pilih gambar lain."
internal const val LOGO_SWITCH_NOT_SAVED = "Logo terunggah, tetapi belum tampil di struk. Nyalakan \"Tampilkan logo\" di Tampilan struk."

/** Identitas toko: data tersimpan di HP tampil dulu, dan tiap simpan hanya mengubah satu data. */
internal class StoreIdentityViewModel(
    private val repository: StoreSettingsRepository,
    private val localSettings: LocalAppSettingsDataSource,
    private val mediaCache: ReceiptMediaLocalCache?,
    private val sessionProvider: () -> SessionUser?,
) : ViewModel() {
    private val _uiState = MutableStateFlow(StoreIdentityUiState())
    val uiState: StateFlow<StoreIdentityUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadError = null) }
            showSaved()
            when (val result = repository.getStoreSettings()) {
                is RepositoryResult.Success -> show(result.data)
                else -> _uiState.update {
                    if (it.isLoaded) {
                        it.copy(isLoading = false, isStale = true)
                    } else {
                        it.copy(isLoading = false, loadError = result.settingsError("Identitas toko gagal dimuat. Periksa internet, lalu coba lagi."))
                    }
                }
            }
        }
    }

    fun open(field: IdentityField) {
        _uiState.update { it.copy(editing = field, opened = it.value(field), draft = it.value(field), fieldError = null) }
    }

    fun type(text: String) = _uiState.update { it.copy(draft = text, fieldError = null) }

    fun close() = _uiState.update { if (it.isSaving) it else it.copy(editing = null, fieldError = null) }

    fun save() {
        val state = _uiState.value
        val field = state.editing ?: return
        if (state.isSaving) return
        val text = state.draft.trim()
        val invalid = field.check(text)
        if (invalid != null) {
            _uiState.update { it.copy(fieldError = invalid) }
            return
        }
        // Isian yang tidak diubah tidak dikirim, sehingga nilai lama tidak menimpa yang baru datang dari server.
        if (text == state.opened.trim() || text == state.value(field)) {
            close()
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, fieldError = null) }
            if (field == IdentityField.BUSINESS_NAME) saveBusinessName(text) else saveOutlet(field, text)
        }
    }

    private suspend fun saveBusinessName(name: String) {
        when (val result = repository.updateTenantProfile(name)) {
            is RepositoryResult.Success -> _uiState.update {
                it.copy(isSaving = false, editing = null, isStale = false, businessName = result.data.name)
            }
            else -> showSaveError(IdentityField.BUSINESS_NAME, result)
        }
    }

    /** Repository mengambil pengaturan terbaru dari server, lalu hanya mengganti kolom di perintah ini. */
    private suspend fun saveOutlet(field: IdentityField, text: String) {
        val command = when (field) {
            IdentityField.STORE_NAME -> UpdateStoreSettingsCommand(storeName = text)
            IdentityField.BRANCH -> UpdateStoreSettingsCommand(branchLabel = text)
            IdentityField.PHONE -> UpdateStoreSettingsCommand(phone = text)
            IdentityField.ADDRESS -> UpdateStoreSettingsCommand(address = text)
            IdentityField.BUSINESS_NAME -> error("Nama usaha bukan data toko")
        }
        when (val result = repository.updateStoreSettings(command)) {
            is RepositoryResult.Success -> {
                _uiState.update { it.copy(isSaving = false, editing = null) }
                show(result.data)
            }
            else -> showSaveError(field, result)
        }
    }

    private fun showSaveError(field: IdentityField, result: RepositoryResult<*>) {
        val detail = (result as? RepositoryResult.Error)
            ?.takeIf { it.code.equals(ApiErrorCodes.VALIDATION_ERROR, ignoreCase = true) }
            ?.let { it.details ?: it.parsedError?.details }
            ?.toValidationErrorDetail()
        val message = detail?.let {
            val label = StoreSettingsField.fromServer(it.field)?.label ?: field.label
            formatValidationReasonIndonesian(label, it.reason, it.index)
        } ?: result.saveError("${field.label} gagal disimpan. Coba lagi.")
        _uiState.update { it.copy(isSaving = false, fieldError = message) }
    }

    /**
     * [read] menyiapkan gambar pilihan; `null` = bukan gambar atau rusak.
     * Logo pertama langsung menyalakan "Tampilkan logo". Mengganti logo tidak menyentuh sakelar itu.
     */
    fun uploadLogo(read: suspend () -> PreparedReceiptLogo?) {
        if (_uiState.value.isLogoBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLogoBusy = true, logoError = null) }
            val error = upload(read)
            _uiState.update { it.copy(isLogoBusy = false, logoError = error) }
        }
    }

    /** Pesan kesalahan, atau `null` bila berhasil. */
    private suspend fun upload(read: suspend () -> PreparedReceiptLogo?): String? {
        val logo = runSuspendCatching { read() }.getOrNull() ?: return LOGO_UNREADABLE
        val fallback = "Logo gagal diunggah. Coba lagi."
        // Keadaan terbaru dari server, bukan simpanan HP, yang menentukan ini logo pertama atau pengganti.
        val latest = repository.getStoreSettings()
        if (latest !is RepositoryResult.Success) return latest.saveError(fallback)
        show(latest.data)
        val isFirst = _uiState.value.logoUrl == null

        val result = repository.uploadReceiptLogo(logo.bytes, logo.fileName)
        if (result !is RepositoryResult.Success) return result.saveError(fallback)
        _uiState.update {
            it.copy(
                logoUrl = result.data.url ?: it.logoUrl,
                logoFilePath = result.data.localFilePath ?: it.logoFilePath,
                logoVersion = it.logoVersion + 1,
            )
        }
        if (!isFirst || latest.data.showLogoOnReceipt) return null
        return if (repository.setShowLogoOnReceipt(true) is RepositoryResult.Success) null else LOGO_SWITCH_NOT_SAVED
    }

    fun deleteLogo() {
        if (_uiState.value.isLogoBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLogoBusy = true, logoError = null) }
            val result = repository.deleteReceiptLogo()
            _uiState.update {
                if (result is RepositoryResult.Success) {
                    it.copy(isLogoBusy = false, logoUrl = null, logoFilePath = null, logoVersion = it.logoVersion + 1)
                } else {
                    it.copy(isLogoBusy = false, logoError = result.saveError("Logo gagal dihapus. Coba lagi."))
                }
            }
        }
    }

    /** Nama toko wajib di server, jadi nama kosong berarti belum pernah sampai di HP ini. */
    private suspend fun showSaved() {
        val user = sessionProvider()
        val saved = runSuspendCatching { localSettings.getCachedStoreConfig(user?.tenantId) }.getOrNull()
        if (saved == null || saved.storeName.isBlank()) return
        _uiState.update {
            it.copy(
                isLoaded = true,
                businessName = user?.tenantName?.takeIf(String::isNotBlank) ?: saved.storeName,
                storeName = saved.storeName,
                branchLabel = saved.branchLabel.orEmpty(),
                phone = saved.phone.orEmpty(),
                address = saved.address.orEmpty(),
                businessCode = user?.tenantCode.orEmpty(),
                timezone = user?.tenantTimezone.orEmpty(),
            )
        }
        showSavedLogo()
    }

    private suspend fun show(settings: StoreSettings) {
        runSuspendCatching { localSettings.setCachedStoreConfig(settings) }
        _uiState.update {
            it.copy(
                isLoading = false,
                isLoaded = true,
                loadError = null,
                isStale = false,
                businessName = settings.tenantName.ifBlank { settings.storeName },
                storeName = settings.storeName,
                branchLabel = settings.branchLabel.orEmpty(),
                phone = settings.phone.orEmpty(),
                address = settings.address.orEmpty(),
                businessCode = settings.tenantCode,
                timezone = settings.timezone,
            )
        }
        showSavedLogo()
    }

    private suspend fun showSavedLogo() {
        val tenantId = sessionProvider()?.tenantId
        val extras = runSuspendCatching { localSettings.getReceiptIdentityExtras(tenantId) }.getOrNull() ?: return
        val file = extras.outletId?.takeIf(String::isNotBlank)
            ?.let { mediaCache?.getFile(tenantId, it, ReceiptMediaKind.LOGO) }
        _uiState.update { it.copy(logoUrl = extras.receiptLogoUrl, logoFilePath = file?.absolutePath) }
    }

    companion object {
        fun factory(
            repository: StoreSettingsRepository,
            localSettings: LocalAppSettingsDataSource,
            mediaCache: ReceiptMediaLocalCache?,
            sessionProvider: () -> SessionUser?,
        ): ViewModelProvider.Factory = viewModelFactory {
            StoreIdentityViewModel(repository, localSettings, mediaCache, sessionProvider)
        }
    }
}

/** Aturan yang sama dengan server; `null` = boleh disimpan. */
private fun IdentityField.check(text: String): String? = when (this) {
    IdentityField.BUSINESS_NAME, IdentityField.STORE_NAME -> when {
        text.isEmpty() -> "$label tidak boleh kosong."
        // Server menghitung per karakter; `length` Kotlin menghitung emoji sebagai dua.
        text.codePointCount(0, text.length) > StoreSettingsLimits.NAME -> "$label maksimal ${StoreSettingsLimits.NAME} huruf."
        else -> null
    }
    IdentityField.BRANCH -> DocumentSettingsValidator.validateBranchLabel(text)
    IdentityField.PHONE, IdentityField.ADDRESS -> null
}

/** Putus sebelum server menjawab dikenali dari kode kesalahan, bukan dari teks pesan. */
private fun RepositoryResult<*>.saveError(fallback: String): String {
    val noAnswer = ServerUnavailabilityClassifier.isServerUnavailable(this) &&
        (this as? RepositoryResult.Error)?.httpStatus == null
    return if (noAnswer) IDENTITY_NEEDS_INTERNET else settingsError(fallback)
}
