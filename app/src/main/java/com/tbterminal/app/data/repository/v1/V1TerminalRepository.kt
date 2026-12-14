package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.local.receipt.toPosTerminal
import com.tbterminal.app.data.model.PosTerminalDto
import com.tbterminal.app.data.model.ReassignTerminalRequestDto
import com.tbterminal.app.data.model.ReassignTerminalResponseDto
import com.tbterminal.app.data.remote.safeApiCall
import com.tbterminal.app.data.remote.v1.CreateTerminalRequestDto
import com.tbterminal.app.data.remote.v1.TerminalDeviceHistoryV1Dto
import com.tbterminal.app.data.remote.v1.TerminalV1Api
import com.tbterminal.app.data.remote.v1.UpdateTerminalV1RequestDto
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.toRepositoryResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class TerminalDeviceHistoryItem(
    val id: String,
    val terminalId: String,
    val terminalCode: String,
    val deviceId: String,
    val validFrom: String,
    val validTo: String? = null,
    val changedBy: String? = null,
    val changedByName: String? = null,
    val createdAt: String,
)

data class TerminalDeviceHistoryPage(
    val items: List<TerminalDeviceHistoryItem>,
    val page: Int,
    val limit: Int,
    val total: Long,
    val totalPages: Int,
) {
    val hasMore: Boolean get() = page < totalPages
}

interface TerminalRepository {
    suspend fun getTerminals(): RepositoryResult<List<PosTerminalDto>>

    suspend fun getMyTerminal(deviceId: String? = null): RepositoryResult<PosTerminalDto?>

    suspend fun registerTerminal(
        terminalCode: String,
        label: String? = null,
        outletId: String? = null,
    ): RepositoryResult<PosTerminalDto>

    suspend fun updateTerminal(
        terminalCode: String,
        label: String? = null,
        isActive: Boolean? = null,
    ): RepositoryResult<PosTerminalDto>

    suspend fun reassignTerminal(
        terminalCode: String,
        deviceId: String? = null,
        label: String? = null,
    ): RepositoryResult<ReassignTerminalResponseDto>

    suspend fun getDeviceHistory(
        terminalCode: String,
        page: Int = 1,
        limit: Int = 20,
    ): RepositoryResult<TerminalDeviceHistoryPage>
}

class V1TerminalRepository(
    private val terminalApiProvider: () -> TerminalV1Api,
    private val deviceIdProvider: () -> String,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : TerminalRepository {

    private val terminalApi: TerminalV1Api
        get() = terminalApiProvider()

    override suspend fun getTerminals(): RepositoryResult<List<PosTerminalDto>> =
        withContext(ioDispatcher) {
            safeApiCall { terminalApi.listTerminals() }.toRepositoryResult { envelope ->
                val list = envelope.data?.map { it.toPosTerminal() }.orEmpty()
                RepositoryResult.Success(list.sortedBy { it.terminalCode })
            }
        }

    override suspend fun getMyTerminal(deviceId: String?): RepositoryResult<PosTerminalDto?> =
        withContext(ioDispatcher) {
            val resolvedDeviceId = deviceId?.trim()?.takeIf { it.isNotEmpty() }
                ?: deviceIdProvider().trim()
            safeApiCall {
                terminalApi.getMyTerminal(
                    deviceId = resolvedDeviceId,
                    deviceIdQuery = resolvedDeviceId.takeIf { it.isNotEmpty() },
                )
            }.toRepositoryResult { envelope ->
                RepositoryResult.Success(envelope.data?.toPosTerminal())
            }
        }

    override suspend fun registerTerminal(
        terminalCode: String,
        label: String?,
        outletId: String?,
    ): RepositoryResult<PosTerminalDto> = withContext(ioDispatcher) {
        val request = CreateTerminalRequestDto(
            terminalCode = terminalCode.trim(),
            deviceId = deviceIdProvider().trim(),
            label = label?.trim()?.takeIf { it.isNotEmpty() },
            outletId = outletId?.trim()?.takeIf { it.isNotEmpty() },
        )
        safeApiCall { terminalApi.registerTerminal(request) }.toRepositoryResult { envelope ->
            val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                code = "TERMINAL_CREATE_FAILED",
                message = "Data terminal hasil pendaftaran kosong.",
            )
            RepositoryResult.Success(dto.toPosTerminal())
        }
    }

    override suspend fun updateTerminal(
        terminalCode: String,
        label: String?,
        isActive: Boolean?,
    ): RepositoryResult<PosTerminalDto> = withContext(ioDispatcher) {
        val request = UpdateTerminalV1RequestDto(
            label = label?.trim(),
            isActive = isActive,
        )
        safeApiCall {
            terminalApi.updateTerminal(terminalCode.trim(), request)
        }.toRepositoryResult { envelope ->
            val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                code = "TERMINAL_UPDATE_FAILED",
                message = "Data terminal gagal diperbarui.",
            )
            RepositoryResult.Success(dto.toPosTerminal())
        }
    }

    override suspend fun reassignTerminal(
        terminalCode: String,
        deviceId: String?,
        label: String?,
    ): RepositoryResult<ReassignTerminalResponseDto> = withContext(ioDispatcher) {
        val resolvedDeviceId = deviceId?.trim()?.takeIf { it.isNotEmpty() }
            ?: deviceIdProvider().trim()
        val request = ReassignTerminalRequestDto(
            deviceId = resolvedDeviceId,
            label = label?.trim()?.takeIf { it.isNotEmpty() },
        )
        safeApiCall {
            terminalApi.reassignTerminal(terminalCode.trim(), request)
        }.toRepositoryResult { envelope ->
            val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                code = "TERMINAL_REASSIGN_FAILED",
                message = "Pemindahan kode terminal gagal dilakukan.",
            )
            RepositoryResult.Success(
                ReassignTerminalResponseDto(
                    terminal = dto.terminal.toPosTerminal(),
                    previousDeviceId = dto.previousDeviceId,
                    warning = dto.warning,
                )
            )
        }
    }

    override suspend fun getDeviceHistory(
        terminalCode: String,
        page: Int,
        limit: Int,
    ): RepositoryResult<TerminalDeviceHistoryPage> = withContext(ioDispatcher) {
        val safePage = page.coerceAtLeast(1)
        val safeLimit = limit.coerceIn(1, 100)
        safeApiCall {
            terminalApi.getTerminalDeviceHistory(
                code = terminalCode.trim(),
                page = safePage,
                limit = safeLimit,
            )
        }.toRepositoryResult { envelope ->
            val meta = envelope.paginationMeta()
            val items = envelope.data.orEmpty().map { it.toDomain() }
            RepositoryResult.Success(
                TerminalDeviceHistoryPage(
                    items = items,
                    page = meta?.page ?: safePage,
                    limit = meta?.limit ?: safeLimit,
                    total = meta?.total ?: items.size.toLong(),
                    totalPages = meta?.totalPages ?: 1,
                )
            )
        }
    }
}

private fun TerminalDeviceHistoryV1Dto.toDomain() = TerminalDeviceHistoryItem(
    id = id,
    terminalId = terminalId,
    terminalCode = terminalCode,
    deviceId = deviceId,
    validFrom = validFrom,
    validTo = validTo,
    changedBy = changedBy,
    changedByName = changedByName,
    createdAt = createdAt,
)
