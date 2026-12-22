package id.dagara.app.data.repository.v1

import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.model.DocumentSettings
import id.dagara.app.data.model.DocumentSettingsValidator
import id.dagara.app.data.model.DocumentValidationResult
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.dto.DocumentSettingsResponseDto
import id.dagara.app.data.remote.dto.UpdateDocumentSettingsRequestDto
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.SettingsV1Api
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.toRepositoryResult
import id.dagara.app.data.session.SessionManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface DocumentSettingsRepository {
    suspend fun getDocumentSettings(): RepositoryResult<DocumentSettings>
    suspend fun updateDocumentSettings(settings: DocumentSettings): RepositoryResult<DocumentSettings>
    suspend fun getCachedDocumentSettings(tenantId: String?): DocumentSettings? = null
}

class V1DocumentSettingsRepository(
    private val settingsApiProvider: () -> SettingsV1Api,
    private val localAppSettingsDataSource: LocalAppSettingsDataSource? = null,
    private val sessionManager: SessionManager? = null,
    private val tenantIdProvider: () -> String? = { sessionManager?.readSessionUser()?.tenantId },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DocumentSettingsRepository {

    private val settingsApi: SettingsV1Api
        get() = settingsApiProvider()

    override suspend fun getDocumentSettings(): RepositoryResult<DocumentSettings> =
        withContext(ioDispatcher) {
            val tenantId = resolveTenantId()
            safeApiCall { settingsApi.getDocumentSettings() }.toRepositoryResult { envelope ->
                val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                    code = "DOCUMENT_SETTINGS_EMPTY",
                    message = "Pengaturan dokumen tidak ditemukan di server.",
                )
                val mapped = dto.toDomain()
                persistLocally(tenantId, mapped)
                RepositoryResult.Success(mapped)
            }
        }

    override suspend fun updateDocumentSettings(
        settings: DocumentSettings,
    ): RepositoryResult<DocumentSettings> = withContext(ioDispatcher) {
        val validated = when (val v = DocumentSettingsValidator.validate(settings)) {
            is DocumentValidationResult.Valid -> v.settings
            is DocumentValidationResult.Invalid -> return@withContext RepositoryResult.Error(
                code = ApiErrorCodes.VALIDATION_ERROR,
                message = v.message,
            )
        }
        val tenantId = resolveTenantId()
        val requestJson = UpdateDocumentSettingsRequestDto(
            invoiceTerms = validated.invoiceTerms,
            invoiceFooter = validated.invoiceFooter,
            fleetOptions = validated.fleetOptions,
            driverInstructions = validated.driverInstructions,
        ).toExplicitJsonObject()

        safeApiCall { settingsApi.updateDocumentSettings(requestJson) }.toRepositoryResult { envelope ->
            val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                code = "DOCUMENT_SETTINGS_UPDATE_FAILED",
                message = "Pengaturan dokumen gagal diperbarui.",
            )
            val mapped = dto.toDomain()
            persistLocally(tenantId, mapped)
            RepositoryResult.Success(mapped)
        }
    }

    override suspend fun getCachedDocumentSettings(tenantId: String?): DocumentSettings? =
        withContext(ioDispatcher) {
            localAppSettingsDataSource?.getCachedDocumentSettings(tenantId)
        }

    private suspend fun resolveTenantId(): String? {
        return tenantIdProvider()?.trim()?.takeIf(String::isNotEmpty)
            ?: localAppSettingsDataSource?.getActiveTenantId()?.trim()?.takeIf(String::isNotEmpty)
    }

    private suspend fun persistLocally(tenantId: String?, settings: DocumentSettings) {
        val cleanTenant = tenantId?.trim()?.takeIf(String::isNotEmpty) ?: return
        runCatching {
            localAppSettingsDataSource?.setCachedDocumentSettings(cleanTenant, settings)
        }
    }

    private fun DocumentSettingsResponseDto.toDomain(): DocumentSettings = DocumentSettings(
        invoiceTerms = invoiceTerms.orEmpty().map(String::trim).filter(String::isNotEmpty),
        invoiceFooter = invoiceFooter?.trim()?.takeIf(String::isNotEmpty),
        fleetOptions = fleetOptions.orEmpty().map(String::trim).filter(String::isNotEmpty),
        driverInstructions = driverInstructions.orEmpty().map(String::trim).filter(String::isNotEmpty),
        updatedAt = updatedAt?.trim()?.takeIf(String::isNotEmpty),
    )
}
