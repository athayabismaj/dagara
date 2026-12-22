package id.dagara.app.data.repository.v1

import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.ReceiptIdentityExtras
import id.dagara.app.data.media.ReceiptMediaKind
import id.dagara.app.data.media.ReceiptMediaLocalCache
import id.dagara.app.data.media.ReceiptMediaSyncHelper
import id.dagara.app.data.media.ReceiptMediaValidationResult
import id.dagara.app.data.media.ReceiptMediaValidator
import id.dagara.app.data.model.StoreSettings
import id.dagara.app.data.model.UpdateStoreSettingsCommand
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.dto.SettingsDataDto
import id.dagara.app.data.remote.dto.UpdateSettingsV1RequestDto
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.safeUnitApiCall
import id.dagara.app.data.remote.v1.OutletV1Api
import id.dagara.app.data.remote.v1.OutletV1Dto
import id.dagara.app.data.remote.v1.SettingsV1Api
import id.dagara.app.data.remote.v1.UpdateOutletV1RequestDto
import id.dagara.app.data.remote.v1.UpdateTenantProfileV1RequestDto
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.toRepositoryResult
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.sync.catalog.CatalogSyncRepository
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

data class TenantProfile(
    val id: String,
    val code: String,
    val name: String,
    val timezone: String,
    val status: String,
)

data class ReceiptMediaUploadResult(
    val url: String? = null,
    val qrDetected: Boolean? = null,
    val warnings: List<String> = emptyList(),
    val localFilePath: String? = null,
)

interface StoreSettingsRepository {
    suspend fun getStoreSettings(): RepositoryResult<StoreSettings>

    suspend fun updateStoreSettings(command: UpdateStoreSettingsCommand): RepositoryResult<StoreSettings>

    suspend fun uploadReceiptLogo(
        bytes: ByteArray,
        fileName: String? = null,
    ): RepositoryResult<ReceiptMediaUploadResult> =
        RepositoryResult.Error("UNSUPPORTED", "Unggah logo struk tidak didukung.")

    suspend fun deleteReceiptLogo(): RepositoryResult<Unit> =
        RepositoryResult.Error("UNSUPPORTED", "Hapus logo struk tidak didukung.")

    suspend fun uploadQris(
        bytes: ByteArray,
        fileName: String? = null,
    ): RepositoryResult<ReceiptMediaUploadResult> =
        RepositoryResult.Error("UNSUPPORTED", "Unggah QRIS statis tidak didukung.")

    suspend fun deleteQris(): RepositoryResult<Unit> =
        RepositoryResult.Error("UNSUPPORTED", "Hapus QRIS statis tidak didukung.")

    suspend fun setShowLogoOnReceipt(show: Boolean): RepositoryResult<StoreSettings> =
        RepositoryResult.Error("UNSUPPORTED", "Pengaturan tampilan logo tidak didukung.")

    suspend fun updateTenantProfile(name: String): RepositoryResult<TenantProfile> =
        RepositoryResult.Error("UNSUPPORTED", "Pembaruan nama usaha tidak didukung.")
}

class V1StoreSettingsRepository(
    private val settingsApiProvider: () -> SettingsV1Api,
    private val outletApiProvider: () -> OutletV1Api,
    private val localAppSettingsDataSource: LocalAppSettingsDataSource? = null,
    private val sessionManager: SessionManager? = null,
    private val receiptMediaLocalCache: ReceiptMediaLocalCache? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : StoreSettingsRepository {

    private val settingsApi: SettingsV1Api
        get() = settingsApiProvider()

    private val outletApi: OutletV1Api
        get() = outletApiProvider()

    override suspend fun getStoreSettings(): RepositoryResult<StoreSettings> =
        withContext(ioDispatcher) {
            safeApiCall { settingsApi.getSettings() }.toRepositoryResult { envelope ->
                val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                    code = "SETTINGS_FAILED",
                    message = "Pengaturan toko tidak ditemukan.",
                )
                val mapped = dto.toStoreSettings()
                persistLocally(dto, mapped)
                ReceiptMediaSyncHelper.syncOutletMediaBestEffort(
                    cache = receiptMediaLocalCache,
                    outletApi = outletApi,
                    tenantId = dto.tenantId,
                    outletId = dto.outlet.id,
                    receiptLogoUrl = dto.outlet.receiptLogoUrl,
                    qrisUrl = dto.outlet.qrisUrl,
                )
                RepositoryResult.Success(mapped)
            }
        }

    override suspend fun updateStoreSettings(
        command: UpdateStoreSettingsCommand,
    ): RepositoryResult<StoreSettings> = withContext(ioDispatcher) {
        val currentDtoRes = safeApiCall { settingsApi.getSettings() }.toRepositoryResult { envelope ->
            val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                code = "SETTINGS_FAILED",
                message = "Pengaturan saat ini gagal dimuat.",
            )
            RepositoryResult.Success(dto)
        }
        val currentDto = when (currentDtoRes) {
            is RepositoryResult.Success -> currentDtoRes.data
            is RepositoryResult.Error -> return@withContext currentDtoRes
            is RepositoryResult.Exception -> return@withContext currentDtoRes
        }

        val resolvedOutletId = resolveOutletId(currentDto.outlet.id)
            ?: return@withContext RepositoryResult.Error(
                code = "OUTLET_NOT_FOUND",
                message = "Outlet aktif tidak ditemukan.",
            )

        val settingsReq = UpdateSettingsV1RequestDto(
            cashierDiscountLimitPct = (command.cashierDiscountLimitPercent
                ?: BigDecimal.valueOf(currentDto.cashierDiscountLimitPct)).toDouble(),
            taxEnabled = command.taxEnabled ?: currentDto.taxEnabled,
            taxRate = (command.taxRate ?: BigDecimal.valueOf(currentDto.taxRate)).toDouble(),
            taxMode = normalizeTaxMode(command.taxMode ?: currentDto.taxMode),
            taxLabel = (command.taxLabel ?: currentDto.taxLabel).trim().ifBlank { DEFAULT_TAX_LABEL },
            npwp = command.storeNpwp ?: currentDto.npwp,
            cashRoundingUnit = command.cashRoundingUnit ?: currentDto.cashRoundingUnit,
            cashRoundingRule = normalizeCashRoundingRule(command.cashRoundingRule ?: currentDto.cashRoundingRule),
            offlinePinValidDays = command.offlinePinValidDays ?: currentDto.offlinePinValidDays,
            managerApprovalTtlMinutes = command.managerApprovalTtlMinutes
                ?: currentDto.managerApprovalTtlMinutes
                ?: DEFAULT_MANAGER_APPROVAL_TTL_MINUTES,
        )

        val updatedSettingsDto = when (
            val res = safeApiCall { settingsApi.updateSettings(settingsReq) }.toRepositoryResult { envelope ->
                val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                    code = "SETTINGS_UPDATE_FAILED",
                    message = "Pengaturan usaha gagal diperbarui.",
                )
                RepositoryResult.Success(dto)
            }
        ) {
            is RepositoryResult.Success -> res.data
            is RepositoryResult.Error -> return@withContext res
            is RepositoryResult.Exception -> return@withContext res
        }

        val outletReq = UpdateOutletV1RequestDto(
            name = command.storeName.trim(),
            address = command.address?.trim()?.takeIf { it.isNotEmpty() },
            phone = command.phone?.trim()?.takeIf { it.isNotEmpty() },
            receiptHeader = command.receiptHeader?.trim()?.takeIf { it.isNotEmpty() },
            receiptFooter = command.receiptFooter?.trim()?.takeIf { it.isNotEmpty() },
            showLogoOnReceipt = command.showLogoOnReceipt ?: currentDto.outlet.showLogoOnReceipt,
            branchLabel = if (command.branchLabelSet) {
                command.branchLabel?.trim().orEmpty()
            } else {
                null
            },
        )

        val updatedOutletDto = when (
            val res = safeApiCall { outletApi.updateOutlet(resolvedOutletId, outletReq) }
                .toRepositoryResult { envelope ->
                    val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                        code = "OUTLET_UPDATE_FAILED",
                        message = "Data outlet gagal diperbarui.",
                    )
                    RepositoryResult.Success(dto)
                }
        ) {
            is RepositoryResult.Success -> res.data
            is RepositoryResult.Error -> return@withContext res
            is RepositoryResult.Exception -> return@withContext res
        }

        val mergedDto = updatedSettingsDto.mergeOutlet(updatedOutletDto)
        val mapped = mergedDto.toStoreSettings()
        persistLocally(mergedDto, mapped)
        RepositoryResult.Success(mapped)
    }

    override suspend fun uploadReceiptLogo(
        bytes: ByteArray,
        fileName: String?,
    ): RepositoryResult<ReceiptMediaUploadResult> = uploadOutletMedia(
        kind = ReceiptMediaKind.LOGO,
        bytes = bytes,
        fileName = fileName,
        uploader = { outletId, part -> outletApi.uploadReceiptLogo(outletId, part) },
        urlSelector = { it.receiptLogoUrl },
    )

    override suspend fun deleteReceiptLogo(): RepositoryResult<Unit> = deleteOutletMedia(
        kind = ReceiptMediaKind.LOGO,
        deleter = { outletId -> outletApi.deleteReceiptLogo(outletId) },
    )

    override suspend fun uploadQris(
        bytes: ByteArray,
        fileName: String?,
    ): RepositoryResult<ReceiptMediaUploadResult> = uploadOutletMedia(
        kind = ReceiptMediaKind.QRIS,
        bytes = bytes,
        fileName = fileName,
        uploader = { outletId, part -> outletApi.uploadQris(outletId, part) },
        urlSelector = { it.qrisUrl },
    )

    override suspend fun deleteQris(): RepositoryResult<Unit> = deleteOutletMedia(
        kind = ReceiptMediaKind.QRIS,
        deleter = { outletId -> outletApi.deleteQris(outletId) },
    )

    override suspend fun setShowLogoOnReceipt(show: Boolean): RepositoryResult<StoreSettings> =
        withContext(ioDispatcher) {
            val settingsRes = safeApiCall { settingsApi.getSettings() }.toRepositoryResult { envelope ->
                val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                    code = "SETTINGS_FAILED",
                    message = "Pengaturan saat ini gagal dimuat.",
                )
                RepositoryResult.Success(dto)
            }
            val currentDto = when (settingsRes) {
                is RepositoryResult.Success -> settingsRes.data
                is RepositoryResult.Error -> return@withContext settingsRes
                is RepositoryResult.Exception -> return@withContext settingsRes
            }
            val outletId = resolveOutletId(currentDto.outlet.id)
                ?: return@withContext RepositoryResult.Error(
                    code = "OUTLET_NOT_FOUND",
                    message = "Outlet aktif tidak ditemukan.",
                )
            val req = UpdateOutletV1RequestDto(
                name = currentDto.outlet.name,
                address = currentDto.outlet.address,
                phone = currentDto.outlet.phone,
                receiptHeader = currentDto.outlet.receiptHeader,
                receiptFooter = currentDto.outlet.receiptFooter,
                showLogoOnReceipt = show,
            )
            val updatedOutlet = when (
                val res = safeApiCall { outletApi.updateOutlet(outletId, req) }.toRepositoryResult { envelope ->
                    val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                        code = "OUTLET_UPDATE_FAILED",
                        message = "Pengaturan logo struk gagal diperbarui.",
                    )
                    RepositoryResult.Success(dto)
                }
            ) {
                is RepositoryResult.Success -> res.data
                is RepositoryResult.Error -> return@withContext res
                is RepositoryResult.Exception -> return@withContext res
            }
            val merged = currentDto.mergeOutlet(updatedOutlet)
            val mapped = merged.toStoreSettings()
            persistLocally(merged, mapped)
            RepositoryResult.Success(mapped)
        }

    override suspend fun updateTenantProfile(name: String): RepositoryResult<TenantProfile> =
        withContext(ioDispatcher) {
            val cleanName = name.trim()
            when {
                cleanName.isEmpty() -> return@withContext RepositoryResult.Error(
                    code = ApiErrorCodes.VALIDATION_ERROR,
                    message = "Nama usaha tidak boleh kosong.",
                )
                cleanName.length > 150 -> return@withContext RepositoryResult.Error(
                    code = ApiErrorCodes.VALIDATION_ERROR,
                    message = "Nama usaha maksimal 150 karakter.",
                )
            }
            safeApiCall {
                settingsApi.updateTenantProfile(UpdateTenantProfileV1RequestDto(name = cleanName))
            }.toRepositoryResult { envelope ->
                val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                    code = "TENANT_UPDATE_FAILED",
                    message = "Profil usaha hasil pembaruan kosong.",
                )
                sessionManager?.readSessionUser()?.let { current ->
                    sessionManager.updateSessionUser(
                        current.copy(
                            tenantId = dto.id.ifBlank { current.tenantId },
                            tenantCode = dto.code.ifBlank { current.tenantCode },
                            tenantName = dto.name,
                            tenantTimezone = dto.timezone.ifBlank { current.tenantTimezone },
                            tenantStatus = dto.status.ifBlank { current.tenantStatus },
                        )
                    )
                }
                val cachedTenants = sessionManager?.readCachedOwnerTenants().orEmpty()
                if (cachedTenants.isNotEmpty()) {
                    val updatedList = cachedTenants.map { item ->
                        if (item.code.equals(dto.code, ignoreCase = true)) {
                            item.copy(name = dto.name, status = dto.status)
                        } else {
                            item
                        }
                    }
                    sessionManager?.saveCachedOwnerTenants(updatedList)
                }
                localAppSettingsDataSource?.let { ds ->
                    runCatching { ds.setActiveTenant(dto.id, dto.code, dto.name) }
                }
                RepositoryResult.Success(
                    TenantProfile(
                        id = dto.id,
                        code = dto.code,
                        name = dto.name,
                        timezone = dto.timezone,
                        status = dto.status,
                    )
                )
            }
        }

    private suspend fun uploadOutletMedia(
        kind: ReceiptMediaKind,
        bytes: ByteArray,
        fileName: String?,
        uploader: suspend (outletId: String, part: MultipartBody.Part) -> retrofit2.Response<id.dagara.app.data.remote.ApiEnvelope<OutletV1Dto>>,
        urlSelector: (OutletV1Dto) -> String?,
    ): RepositoryResult<ReceiptMediaUploadResult> = withContext(ioDispatcher) {
        val validated = when (val v = ReceiptMediaValidator.validate(bytes, kind, fileName)) {
            is ReceiptMediaValidationResult.Valid -> v
            is ReceiptMediaValidationResult.Invalid -> return@withContext RepositoryResult.Error(
                code = ApiErrorCodes.VALIDATION_ERROR,
                message = v.message,
            )
        }
        val (tenantId, outletId) = resolveTenantAndOutletIds()
        if (outletId.isBlank()) {
            return@withContext RepositoryResult.Error(
                code = ApiErrorCodes.OUTLET_NOT_FOUND,
                message = "Outlet aktif tidak ditemukan.",
            )
        }

        val requestBody = validated.bytes.toRequestBody(validated.mimeType.toMediaType())
        val part = MultipartBody.Part.createFormData("file", validated.fileName, requestBody)
        val result = safeApiCall { uploader(outletId, part) }.toRepositoryResult { envelope ->
            val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                code = "MEDIA_UPLOAD_FAILED",
                message = "Gagal mengunggah ${kind.displayLabel.lowercase()}.",
            )
            val savedFile = receiptMediaLocalCache?.save(
                tenantId = tenantId,
                outletId = dto.id.ifBlank { outletId },
                kind = kind,
                bytes = validated.bytes,
            )
            val uploadedUrl = urlSelector(dto)
            when (kind) {
                ReceiptMediaKind.LOGO -> localAppSettingsDataSource?.updateReceiptMediaState(
                    outletId = dto.id.ifBlank { outletId },
                    showLogoOnReceipt = dto.showLogoOnReceipt,
                    receiptLogoUrl = uploadedUrl,
                    clearLogoUrl = uploadedUrl.isNullOrBlank(),
                )
                ReceiptMediaKind.QRIS -> localAppSettingsDataSource?.updateReceiptMediaState(
                    outletId = dto.id.ifBlank { outletId },
                    qrisUrl = uploadedUrl,
                    clearQrisUrl = uploadedUrl.isNullOrBlank(),
                )
            }
            RepositoryResult.Success(
                ReceiptMediaUploadResult(
                    url = uploadedUrl,
                    qrDetected = dto.qrDetected,
                    warnings = dto.warnings.orEmpty(),
                    localFilePath = savedFile?.absolutePath,
                )
            )
        }
        mapMediaError(result, kind)
    }

    private suspend fun deleteOutletMedia(
        kind: ReceiptMediaKind,
        deleter: suspend (outletId: String) -> retrofit2.Response<Unit>,
    ): RepositoryResult<Unit> = withContext(ioDispatcher) {
        val (tenantId, outletId) = resolveTenantAndOutletIds()
        if (outletId.isBlank()) {
            return@withContext RepositoryResult.Error(
                code = ApiErrorCodes.OUTLET_NOT_FOUND,
                message = "Outlet aktif tidak ditemukan.",
            )
        }
        val result = safeUnitApiCall { deleter(outletId) }.toRepositoryResult {
            receiptMediaLocalCache?.delete(tenantId, outletId, kind)
            when (kind) {
                ReceiptMediaKind.LOGO -> localAppSettingsDataSource?.updateReceiptMediaState(
                    outletId = outletId,
                    clearLogoUrl = true,
                )
                ReceiptMediaKind.QRIS -> localAppSettingsDataSource?.updateReceiptMediaState(
                    outletId = outletId,
                    clearQrisUrl = true,
                )
            }
            RepositoryResult.Success(Unit)
        }
        mapMediaError(result, kind)
    }

    private fun <T> mapMediaError(
        result: RepositoryResult<T>,
        kind: ReceiptMediaKind,
    ): RepositoryResult<T> {
        if (result !is RepositoryResult.Error) return result
        val friendly = when (result.code.trim().uppercase()) {
            ApiErrorCodes.INVALID_FILE_TYPE ->
                "Format ${kind.displayLabel.lowercase()} tidak didukung. Gunakan gambar PNG atau JPEG."
            ApiErrorCodes.PAYLOAD_TOO_LARGE ->
                "Ukuran ${kind.displayLabel.lowercase()} melebihi batas maksimal (${kind.maxSizeLabel})."
            ApiErrorCodes.FEATURE_DISABLED ->
                "Fitur penyimpanan gambar belum diaktifkan di server."
            ApiErrorCodes.OUTLET_NOT_FOUND ->
                "Outlet aktif tidak ditemukan."
            else -> result.message
        }
        return result.copy(message = friendly)
    }

    private suspend fun resolveOutletId(hintOutletId: String? = null): String? {
        val fromHint = hintOutletId?.trim()?.takeIf(String::isNotEmpty)
        if (fromHint != null) return fromHint
        val fromSession = sessionManager?.readSessionUser()?.outletId?.trim()?.takeIf(String::isNotEmpty)
        if (fromSession != null) return fromSession
        val fromLocal = localAppSettingsDataSource?.getReceiptIdentityExtras()?.outletId?.trim()?.takeIf(String::isNotEmpty)
        if (fromLocal != null) return fromLocal
        val outletsRes = safeApiCall { outletApi.listOutlets() }
        return (outletsRes as? id.dagara.app.data.remote.NetworkResult.Success)
            ?.data?.data?.firstOrNull { it.isActive }?.id?.trim()?.takeIf(String::isNotEmpty)
    }

    private suspend fun resolveTenantAndOutletIds(): Pair<String?, String> {
        val session = sessionManager?.readSessionUser()
        val tenantId = session?.tenantId?.trim()?.takeIf(String::isNotEmpty)
            ?: localAppSettingsDataSource?.getActiveTenantId()
        val outletId = resolveOutletId().orEmpty()
        return tenantId to outletId
    }

    private suspend fun persistLocally(dto: SettingsDataDto, mapped: StoreSettings) {
        val ds = localAppSettingsDataSource ?: return
        runCatching {
            ds.setOfflinePinValidDays(dto.offlinePinValidDays)
            ds.setCachedStoreConfig(mapped)
            ds.setReceiptIdentityExtras(
                ReceiptIdentityExtras(
                    outletId = dto.outlet.id,
                    cashierDiscountLimitPct = BigDecimal.valueOf(dto.cashierDiscountLimitPct)
                        .setScale(2, RoundingMode.HALF_UP),
                    showLogoOnReceipt = dto.outlet.showLogoOnReceipt,
                    receiptLogoUrl = dto.outlet.receiptLogoUrl,
                    qrisUrl = dto.outlet.qrisUrl,
                    bankAccountsJson = CatalogSyncRepository.encodeBankAccounts(dto.outlet.bankAccounts),
                )
            )
        }
    }

    private fun SettingsDataDto.toStoreSettings(): StoreSettings {
        val sessionUser = sessionManager?.readSessionUser()
        val resolvedTenantName = sessionUser?.tenantName?.takeIf { it.isNotBlank() }
            ?: outlet.name
        val resolvedTimezone = sessionUser?.tenantTimezone?.takeIf { it.isNotBlank() }
            ?: "Asia/Jakarta"
        return StoreSettings(
            id = tenantId,
            storeName = outlet.name,
            address = outlet.address,
            phone = outlet.phone,
            branchLabel = outlet.branchLabel,
            receiptHeader = outlet.receiptHeader,
            receiptFooter = outlet.receiptFooter,
            printerSize = "58mm",
            cashierDiscountLimitPercent = BigDecimal.valueOf(cashierDiscountLimitPct)
                .setScale(2, RoundingMode.HALF_UP),
            taxEnabled = taxEnabled,
            taxRate = BigDecimal.valueOf(taxRate).setScale(2, RoundingMode.HALF_UP),
            taxMode = taxMode,
            taxLabel = taxLabel,
            storeNpwp = npwp,
            cashRoundingUnit = cashRoundingUnit,
            cashRoundingRule = cashRoundingRule,
            updatedAt = updatedAt,
            outletId = outlet.id,
            outletCode = outlet.code,
            showLogoOnReceipt = outlet.showLogoOnReceipt,
            offlinePinValidDays = offlinePinValidDays,
            managerApprovalTtlMinutes = managerApprovalTtlMinutes,
            tenantName = resolvedTenantName,
            tenantCode = sessionUser?.tenantCode.orEmpty(),
            timezone = resolvedTimezone,
        )
    }

    private fun SettingsDataDto.mergeOutlet(updated: OutletV1Dto): SettingsDataDto =
        copy(
            outlet = outlet.copy(
                id = updated.id,
                code = updated.code.ifBlank { outlet.code },
                name = updated.name,
                address = updated.address,
                phone = updated.phone,
                branchLabel = updated.branchLabel,
                receiptHeader = updated.receiptHeader,
                receiptFooter = updated.receiptFooter,
                showLogoOnReceipt = updated.showLogoOnReceipt,
                receiptLogoUrl = updated.receiptLogoUrl ?: outlet.receiptLogoUrl,
                qrisUrl = updated.qrisUrl ?: outlet.qrisUrl,
                bankAccounts = if (updated.bankAccounts.isNotEmpty()) updated.bankAccounts else outlet.bankAccounts,
            )
        )

    private companion object {
        const val DEFAULT_TAX_LABEL = "PPN"
        const val DEFAULT_MANAGER_APPROVAL_TTL_MINUTES = 5

        fun normalizeTaxMode(raw: String?): String =
            if (raw?.trim()?.uppercase() == "INCLUDE") "INCLUDE" else "EXCLUDE"

        fun normalizeCashRoundingRule(raw: String?): String = when (raw?.trim()?.uppercase()) {
            "DOWN" -> "DOWN"
            "UP" -> "UP"
            else -> "NEAREST"
        }
    }
}
