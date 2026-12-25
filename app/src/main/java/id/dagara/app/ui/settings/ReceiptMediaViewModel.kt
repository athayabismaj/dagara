package id.dagara.app.ui.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.media.ReceiptMediaKind
import id.dagara.app.data.media.ReceiptMediaLocalCache
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.StoreSettingsRepository
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.common.viewModelFactory
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class ReceiptMediaUiState(
    val isLoaded: Boolean = false,
    val showLogoOnReceipt: Boolean = false,
    val logoUrl: String? = null,
    val logoFilePath: String? = null,
    val qrisUrl: String? = null,
    val qrisFilePath: String? = null,
    val isQrUnreadable: Boolean = false,
    val isLogoBusy: Boolean = false,
    val isQrisBusy: Boolean = false,
    val error: String? = null,
    val message: String? = null,
)

/** Logo struk dan gambar QRIS outlet. Keduanya disimpan sendiri, terpisah dari isian teks. */
internal class ReceiptMediaViewModel(
    private val repository: StoreSettingsRepository,
    private val localSettings: LocalAppSettingsDataSource,
    private val mediaCache: ReceiptMediaLocalCache?,
    private val tenantIdProvider: () -> String?,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ReceiptMediaUiState())
    val uiState: StateFlow<ReceiptMediaUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            when (val result = repository.getStoreSettings()) {
                is RepositoryResult.Success -> applySaved(result.data.showLogoOnReceipt, result.data.outletId)
                else -> _uiState.update {
                    it.copy(error = result.settingsError("Gambar struk gagal dimuat. Periksa koneksi lalu coba lagi."))
                }
            }
        }
    }

    fun uploadLogo(context: Context, uri: Uri) {
        if (_uiState.value.isLogoBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLogoBusy = true, error = null, message = null) }
            val (bytes, name) = readImage(context, uri, ReceiptMediaKind.LOGO)
            val result = repository.uploadReceiptLogo(bytes, name)
            _uiState.update {
                if (result is RepositoryResult.Success) {
                    it.copy(
                        isLogoBusy = false,
                        logoUrl = result.data.url ?: it.logoUrl,
                        logoFilePath = result.data.localFilePath ?: it.logoFilePath,
                        message = "Logo struk berhasil diunggah.",
                    )
                } else {
                    it.copy(isLogoBusy = false, error = result.settingsError("Logo struk gagal diunggah karena koneksi bermasalah."))
                }
            }
        }
    }

    fun deleteLogo() {
        if (_uiState.value.isLogoBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLogoBusy = true, error = null, message = null) }
            val result = repository.deleteReceiptLogo()
            _uiState.update {
                if (result is RepositoryResult.Success) {
                    it.copy(isLogoBusy = false, logoUrl = null, logoFilePath = null, message = "Logo struk berhasil dihapus.")
                } else {
                    it.copy(isLogoBusy = false, error = result.settingsError("Logo struk gagal dihapus karena koneksi bermasalah."))
                }
            }
        }
    }

    fun setShowLogo(show: Boolean) {
        val previous = _uiState.value
        if (previous.isLogoBusy || !previous.isLoaded) return
        _uiState.update { it.copy(showLogoOnReceipt = show, isLogoBusy = true, error = null, message = null) }
        viewModelScope.launch {
            when (val result = repository.setShowLogoOnReceipt(show)) {
                is RepositoryResult.Success -> {
                    applySaved(result.data.showLogoOnReceipt, result.data.outletId)
                    val shown = result.data.showLogoOnReceipt
                    _uiState.update {
                        it.copy(message = if (shown) "Logo akan ditampilkan di struk." else "Logo disembunyikan dari struk.")
                    }
                }
                else -> _uiState.update {
                    it.copy(
                        showLogoOnReceipt = previous.showLogoOnReceipt,
                        isLogoBusy = false,
                        error = result.settingsError("Pengaturan logo struk gagal disimpan karena koneksi bermasalah."),
                    )
                }
            }
        }
    }

    fun uploadQris(context: Context, uri: Uri) {
        if (_uiState.value.isQrisBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isQrisBusy = true, error = null, message = null) }
            val (bytes, name) = readImage(context, uri, ReceiptMediaKind.QRIS)
            val result = repository.uploadQris(bytes, name)
            _uiState.update {
                if (result is RepositoryResult.Success) {
                    val unreadable = result.data.warnings.any { code -> code.equals(QR_NOT_DETECTED, ignoreCase = true) }
                    it.copy(
                        isQrisBusy = false,
                        qrisUrl = result.data.url ?: it.qrisUrl,
                        qrisFilePath = result.data.localFilePath ?: it.qrisFilePath,
                        isQrUnreadable = unreadable,
                        message = if (unreadable) null else "Gambar QRIS berhasil diunggah.",
                    )
                } else {
                    it.copy(isQrisBusy = false, error = result.settingsError("Gambar QRIS gagal diunggah karena koneksi bermasalah."))
                }
            }
        }
    }

    fun deleteQris() {
        if (_uiState.value.isQrisBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isQrisBusy = true, error = null, message = null) }
            val result = repository.deleteQris()
            _uiState.update {
                if (result is RepositoryResult.Success) {
                    it.copy(
                        isQrisBusy = false,
                        qrisUrl = null,
                        qrisFilePath = null,
                        isQrUnreadable = false,
                        message = "Gambar QRIS berhasil dihapus.",
                    )
                } else {
                    it.copy(isQrisBusy = false, error = result.settingsError("Gambar QRIS gagal dihapus karena koneksi bermasalah."))
                }
            }
        }
    }

    fun dismissQrWarning() = _uiState.update { it.copy(isQrUnreadable = false) }

    fun clearMessage() = _uiState.update { it.copy(message = null, error = null) }

    private suspend fun applySaved(showLogo: Boolean, settingsOutletId: String?) {
        val extras = runSuspendCatching { localSettings.getReceiptIdentityExtras() }.getOrNull()
        val tenantId = tenantIdProvider() ?: runSuspendCatching { localSettings.getActiveTenantId() }.getOrNull()
        val outletId = settingsOutletId?.takeIf(String::isNotBlank) ?: extras?.outletId
        val savedFile = { kind: ReceiptMediaKind ->
            outletId?.takeIf(String::isNotBlank)?.let { mediaCache?.getFile(tenantId, it, kind)?.absolutePath }
        }
        val logoFile = savedFile(ReceiptMediaKind.LOGO)
        val qrisFile = savedFile(ReceiptMediaKind.QRIS)
        _uiState.update {
            it.copy(
                isLoaded = true,
                isLogoBusy = false,
                showLogoOnReceipt = showLogo,
                logoUrl = if (extras != null) extras.receiptLogoUrl else it.logoUrl,
                qrisUrl = if (extras != null) extras.qrisUrl else it.qrisUrl,
                logoFilePath = logoFile,
                qrisFilePath = qrisFile,
                error = null,
            )
        }
    }

    private suspend fun readImage(context: Context, uri: Uri, kind: ReceiptMediaKind): Pair<ByteArray, String?> =
        withContext(Dispatchers.IO) {
            runSuspendCatching { readReceiptMediaUploadBytes(context, uri, kind) }.getOrElse { ByteArray(0) to null }
        }

    companion object {
        private const val QR_NOT_DETECTED = "QR_NOT_DETECTED"

        fun factory(
            repository: StoreSettingsRepository,
            localSettings: LocalAppSettingsDataSource,
            mediaCache: ReceiptMediaLocalCache?,
            tenantIdProvider: () -> String?,
        ): ViewModelProvider.Factory = viewModelFactory {
            ReceiptMediaViewModel(repository, localSettings, mediaCache, tenantIdProvider)
        }
    }
}

/** Dibaca sampai sedikit di atas batas ukuran supaya berkas terlalu besar ditolak dengan pesan yang tepat. */
private fun readReceiptMediaUploadBytes(
    context: Context,
    uri: Uri,
    kind: ReceiptMediaKind,
): Pair<ByteArray, String?> {
    val resolver = context.contentResolver
    val fileName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
    val maxRead = kind.maxBytes + 16
    val bytes = resolver.openInputStream(uri)?.use { stream ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < maxRead) {
            val read = stream.read(buf, 0, minOf(buf.size, maxRead - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        out.toByteArray()
    } ?: ByteArray(0)
    return bytes to fileName
}
