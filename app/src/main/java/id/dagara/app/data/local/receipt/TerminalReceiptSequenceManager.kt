package id.dagara.app.data.local.receipt

import androidx.room.withTransaction
import id.dagara.app.data.local.database.CachedTerminalConfig
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalReceiptCounterEntity
import id.dagara.app.data.model.PosTerminalDto
import id.dagara.app.data.model.ReassignTerminalRequestDto
import id.dagara.app.data.model.ReassignTerminalResponseDto
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.remote.dto.TerminalV1Dto
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.CheckoutV1Api
import id.dagara.app.data.remote.v1.CreateTerminalRequestDto
import id.dagara.app.data.remote.v1.TerminalV1Api
import id.dagara.app.data.sync.TrustedOfflineClock
import id.dagara.app.data.sync.defaultElapsedRealtimeMillis
import java.time.LocalDate
import java.time.ZoneId

data class AllocatedReceiptNumber(
    val receiptNumber: String,
    val terminalCode: String,
    val dateWib: String,
    val sequence: Int,
    val issuedAtMillis: Long,
    val issuedAtIso: String,
)

sealed interface ReceiptAllocationResult {
    data class Success(val allocation: AllocatedReceiptNumber) : ReceiptAllocationResult
    data class TerminalNotRegistered(val message: String) : ReceiptAllocationResult
    data class TerminalInactive(val message: String) : ReceiptAllocationResult
    data class Failed(val message: String) : ReceiptAllocationResult
}

sealed interface TerminalSyncResult {
    data class Synced(
        val terminal: PosTerminalDto,
        val serverMaxSequence: Int,
        val effectiveLocalSequence: Int,
    ) : TerminalSyncResult

    data class Unregistered(val message: String) : TerminalSyncResult
    data class Inactive(val message: String) : TerminalSyncResult
    data class Failed(val code: String, val message: String) : TerminalSyncResult
}

sealed interface TerminalActionResult<out T> {
    data class Success<T>(val data: T) : TerminalActionResult<T>
    data class Error(val code: String, val message: String) : TerminalActionResult<Nothing>
}

/**
 * Pendaftaran terminal perangkat + counter nota `TRX-DDMMYYYY-TT-NNN` per terminal per
 * tanggal bisnis (zona usaha) — backend Go `/api/v1`:
 * - `GET /terminals/me`, `POST /terminals`, `GET /terminals`, `PUT /terminals/{code}/reassign`
 * - `GET /sales/receipt-sequence/next` untuk memulihkan counter (awal hari & setelah konflik).
 *
 * Counter lokal tetap satu urutan untuk online & offline; pemulihan memakai
 * `max(counter lokal, nota lokal, lastSequence server)` sehingga tidak pernah mundur.
 */
class TerminalReceiptSequenceManager(
    private val database: TbTerminalDatabase,
    private val localAppSettingsDataSource: LocalAppSettingsDataSource,
    private val deviceIdProvider: () -> String,
    private val trustedOfflineClock: TrustedOfflineClock? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val elapsedRealtimeMillis: () -> Long = { defaultElapsedRealtimeMillis() },
    private val terminalApiProvider: (() -> TerminalV1Api)? = null,
    private val checkoutApiProvider: (() -> CheckoutV1Api)? = null,
    private val businessZoneProvider: () -> ZoneId = { ReceiptNumberFormatter.WIB_ZONE },
) {
    fun getDeviceId(): String = deviceIdProvider().trim()

    suspend fun getCachedTerminalConfig(): CachedTerminalConfig {
        return localAppSettingsDataSource.getTerminalConfig()
    }

    private fun zone(): ZoneId = runCatching { businessZoneProvider() }.getOrDefault(ReceiptNumberFormatter.WIB_ZONE)

    private suspend fun nowMillis(): Long = trustedOfflineClock?.nowMillis() ?: clockMillis()

    /**
     * Alokasi nomor berikutnya di dalam transaksi Room yang sudah terbuka
     * (dipakai `LocalCheckoutService` agar insert transaksi + counter atomik).
     */
    suspend fun allocateInsideCurrentTransaction(occurredAtMillis: Long): ReceiptAllocationResult {
        val terminalCode = localAppSettingsDataSource.getTerminalCode()
        if (!ReceiptNumberFormatter.isValidTerminalCode(terminalCode)) {
            return ReceiptAllocationResult.TerminalNotRegistered(TERMINAL_NOT_REGISTERED_MESSAGE)
        }
        val validCode = terminalCode!!
        val zone = zone()
        val date = ReceiptNumberFormatter.dateWibFromMillis(occurredAtMillis, zone)
        val dateWib = ReceiptNumberFormatter.isoDateWib(date)
        val counterDao = database.receiptCounterDao()
        val existing = counterDao.get(validCode, dateWib)
        val nextSeq = (existing?.lastSequence ?: 0) + 1
        if (nextSeq > MAX_DAILY_SEQUENCE) {
            return ReceiptAllocationResult.Failed(
                "Nomor nota hari ini sudah habis untuk kasir $validCode. Hubungi pemilik."
            )
        }
        counterDao.upsert(
            LocalReceiptCounterEntity(
                terminalCode = validCode,
                dateWib = dateWib,
                lastSequence = nextSeq,
                updatedAt = occurredAtMillis,
            )
        )
        return ReceiptAllocationResult.Success(
            AllocatedReceiptNumber(
                receiptNumber = ReceiptNumberFormatter.format(date, validCode, nextSeq),
                terminalCode = validCode,
                dateWib = dateWib,
                sequence = nextSeq,
                issuedAtMillis = occurredAtMillis,
                issuedAtIso = ReceiptNumberFormatter.toWibOffsetIso(occurredAtMillis, zone),
            )
        )
    }

    /**
     * Alokasi nomor sesaat sebelum `POST /sales/checkout`.
     * - Terminal belum tersimpan → cek server dulu.
     * - Belum ada counter untuk tanggal bisnis hari ini → pulihkan dari server (best effort).
     */
    suspend fun allocateForOnlineCheckout(): ReceiptAllocationResult {
        val needsSync = !ReceiptNumberFormatter.isValidTerminalCode(localAppSettingsDataSource.getTerminalCode())
        if (needsSync) {
            when (val res = syncFromServer()) {
                is TerminalSyncResult.Unregistered -> {
                    return ReceiptAllocationResult.TerminalNotRegistered(TERMINAL_NOT_REGISTERED_MESSAGE)
                }
                is TerminalSyncResult.Inactive -> {
                    return ReceiptAllocationResult.TerminalInactive(res.message)
                }
                is TerminalSyncResult.Failed -> {
                    if (!ReceiptNumberFormatter.isValidTerminalCode(localAppSettingsDataSource.getTerminalCode())) {
                        return ReceiptAllocationResult.TerminalNotRegistered(TERMINAL_NOT_REGISTERED_MESSAGE)
                    }
                }
                is TerminalSyncResult.Synced -> Unit
            }
        } else {
            val seqSync = ensureDailySequenceRecovered()
            if (seqSync is TerminalSyncResult.Inactive) {
                return ReceiptAllocationResult.TerminalInactive(seqSync.message)
            }
        }
        val issuedAtMillis = nowMillis()
        trustedOfflineClock?.advanceLastTrustedFloor(issuedAtMillis)
        return database.withTransaction {
            allocateInsideCurrentTransaction(issuedAtMillis)
        }
    }

    /** Awal hari bisnis: bila counter hari ini belum ada, ambil `lastSequence` server (abaikan kegagalan). */
    suspend fun ensureDailySequenceRecovered(): TerminalSyncResult? {
        val code = localAppSettingsDataSource.getTerminalCode()
        if (!ReceiptNumberFormatter.isValidTerminalCode(code)) return null
        val dateWib = ReceiptNumberFormatter.isoDateWib(ReceiptNumberFormatter.dateWibFromMillis(nowMillis(), zone()))
        if (database.receiptCounterDao().get(code!!, dateWib) != null) return null
        return recoverSequenceFromServer(code, minimumSequence = 0)
    }

    /**
     * Setelah `RECEIPT_NUMBER_CONFLICT`: pulihkan counter dari server dan pastikan nomor
     * berikutnya melewati nomor yang bentrok. Idempotency key upaya bayar TIDAK diganti
     * (backend me-rollback key saat aksi gagal).
     */
    suspend fun recoverAfterConflict(conflictingReceiptNumber: String?): TerminalSyncResult {
        val parsed = ReceiptNumberFormatter.parse(conflictingReceiptNumber)
        val code = parsed?.terminalCode ?: localAppSettingsDataSource.getTerminalCode()
        if (!ReceiptNumberFormatter.isValidTerminalCode(code)) {
            return TerminalSyncResult.Unregistered(TERMINAL_NOT_REGISTERED_MESSAGE)
        }
        return recoverSequenceFromServer(
            terminalCode = code!!,
            minimumSequence = parsed?.sequence ?: 0,
            minimumDateWib = parsed?.isoDateWib,
        )
    }

    /**
     * Mundurkan counter 1 langkah HANYA bila [receiptNumber] masih nomor terakhir untuk
     * (terminal, tanggal). Dipakai pada penolakan 4xx yang pasti (bukan ambigu).
     */
    suspend fun rollbackIfLatest(receiptNumber: String): Boolean {
        val parsed = ReceiptNumberFormatter.parse(receiptNumber) ?: return false
        val updatedAt = nowMillis()
        return database.withTransaction {
            database.receiptCounterDao().rollbackIfLatest(
                terminalCode = parsed.terminalCode,
                dateWib = parsed.isoDateWib,
                expectedSequence = parsed.sequence,
                updatedAt = updatedAt,
            ) > 0
        }
    }

    /** `GET /terminals/me`; bila terdaftar & aktif simpan konfigurasi lalu pulihkan counter. */
    suspend fun syncFromServer(): TerminalSyncResult {
        val api = terminalApiProvider?.invoke()
            ?: return TerminalSyncResult.Failed("API_UNAVAILABLE", "HP kasir belum bisa diperiksa. Coba lagi.")
        val deviceId = getDeviceId()
        if (deviceId.isBlank()) {
            return TerminalSyncResult.Failed("DEVICE_ID_REQUIRED", "HP ini belum bisa dikenali. Tutup aplikasi, buka lagi, lalu coba lagi.")
        }
        return when (val result = safeApiCall { api.getMyTerminal(deviceId = deviceId, deviceIdQuery = deviceId) }) {
            is NetworkResult.Success -> {
                val terminal = result.data.data
                val now = nowMillis()
                if (terminal == null) {
                    localAppSettingsDataSource.clearTerminalConfig(now)
                    TerminalSyncResult.Unregistered(TERMINAL_NOT_REGISTERED_MESSAGE)
                } else if (!terminal.isActive) {
                    TerminalSyncResult.Inactive(TERMINAL_INACTIVE_MESSAGE)
                } else {
                    localAppSettingsDataSource.setTerminalConfig(
                        terminalCode = terminal.terminalCode,
                        label = terminal.label,
                        syncedAtMillis = now,
                    )
                    when (val recovered = recoverSequenceFromServer(terminal.terminalCode, minimumSequence = 0)) {
                        is TerminalSyncResult.Synced -> recovered.copy(terminal = terminal.toPosTerminal())
                        is TerminalSyncResult.Inactive -> recovered
                        else -> TerminalSyncResult.Synced(
                            terminal = terminal.toPosTerminal(),
                            serverMaxSequence = 0,
                            effectiveLocalSequence = currentLocalSequence(terminal.terminalCode),
                        )
                    }
                }
            }
            is NetworkResult.Error -> {
                if (result.code.trim().uppercase() == ApiErrorCodes.TERMINAL_INACTIVE) {
                    TerminalSyncResult.Inactive(TERMINAL_INACTIVE_MESSAGE)
                } else {
                    TerminalSyncResult.Failed(result.code, result.message)
                }
            }
            is NetworkResult.Exception -> TerminalSyncResult.Failed(
                code = "NETWORK_UNAVAILABLE",
                message = UserFacingErrorMapper.message(code = "NETWORK_UNAVAILABLE"),
            )
        }
    }

    private suspend fun currentLocalSequence(terminalCode: String): Int {
        val dateWib = ReceiptNumberFormatter.isoDateWib(ReceiptNumberFormatter.dateWibFromMillis(nowMillis(), zone()))
        return database.receiptCounterDao().get(terminalCode, dateWib)?.lastSequence ?: 0
    }

    private suspend fun recoverSequenceFromServer(
        terminalCode: String,
        minimumSequence: Int,
        minimumDateWib: String? = null,
    ): TerminalSyncResult {
        val api = checkoutApiProvider?.invoke()
            ?: return TerminalSyncResult.Failed("API_UNAVAILABLE", "Nomor nota belum bisa diperiksa. Coba lagi.")
        val deviceId = getDeviceId()
        val zone = zone()
        val requestedDate = minimumDateWib
            ?: ReceiptNumberFormatter.isoDateWib(ReceiptNumberFormatter.dateWibFromMillis(nowMillis(), zone))
        val reqElapsed = elapsedRealtimeMillis()
        val result = safeApiCall { api.receiptSequenceNext(deviceId = deviceId, date = requestedDate) }
        val resElapsed = elapsedRealtimeMillis()

        return when (result) {
            is NetworkResult.Success -> {
                val dto = result.data.data
                    ?: return TerminalSyncResult.Failed("SEQUENCE_SYNC_FAILED", "Nomor nota belum bisa diperiksa. Coba lagi.")
                dto.serverTime?.takeIf(String::isNotBlank)?.let {
                    trustedOfflineClock?.recordServerSample(it, reqElapsed, resElapsed)
                }
                val now = nowMillis()
                val date = runCatching { LocalDate.parse(dto.date) }.getOrNull()
                    ?: runCatching { LocalDate.parse(requestedDate) }.getOrNull()
                    ?: ReceiptNumberFormatter.dateWibFromMillis(now, zone)
                val dateWib = ReceiptNumberFormatter.isoDateWib(date)
                val code = dto.terminalCode.takeIf(ReceiptNumberFormatter::isValidTerminalCode) ?: terminalCode
                val localTxMax = database.transactionDao()
                    .getTransactionCodesForDatePrefix("TRX-${ReceiptNumberFormatter.ddMMyyyy(date)}-$code-%")
                    .mapNotNull { ReceiptNumberFormatter.parse(it)?.sequence }
                    .maxOrNull() ?: 0
                val serverLast = dto.lastSequence.coerceIn(0L, MAX_DAILY_SEQUENCE.toLong()).toInt()

                var effectiveSeq = 0
                database.withTransaction {
                    val existing = database.receiptCounterDao().get(code, dateWib)
                    effectiveSeq = maxOf(existing?.lastSequence ?: 0, localTxMax, serverLast, minimumSequence)
                    database.receiptCounterDao().upsert(
                        LocalReceiptCounterEntity(
                            terminalCode = code,
                            dateWib = dateWib,
                            lastSequence = effectiveSeq,
                            updatedAt = now,
                        )
                    )
                }
                TerminalSyncResult.Synced(
                    terminal = PosTerminalDto(id = "", terminalCode = code, deviceId = deviceId),
                    serverMaxSequence = serverLast,
                    effectiveLocalSequence = effectiveSeq,
                )
            }
            is NetworkResult.Error -> {
                if (result.code.trim().uppercase() == ApiErrorCodes.TERMINAL_INACTIVE) {
                    TerminalSyncResult.Inactive(TERMINAL_INACTIVE_MESSAGE)
                } else {
                    TerminalSyncResult.Failed(result.code, result.message)
                }
            }
            is NetworkResult.Exception -> TerminalSyncResult.Failed(
                code = "NETWORK_UNAVAILABLE",
                message = UserFacingErrorMapper.message(code = "NETWORK_UNAVAILABLE"),
            )
        }
    }

    /** `GET /terminals` (OWNER). */
    suspend fun listAllTerminals(): TerminalActionResult<List<PosTerminalDto>> {
        val api = terminalApiProvider?.invoke()
            ?: return TerminalActionResult.Error("API_UNAVAILABLE", "Perangkat belum bisa diatur. Coba lagi.")
        return when (val result = safeApiCall { api.listTerminals() }) {
            is NetworkResult.Success -> TerminalActionResult.Success(result.data.data.orEmpty().map { it.toPosTerminal() })
            is NetworkResult.Error -> TerminalActionResult.Error(result.code, result.message)
            is NetworkResult.Exception -> TerminalActionResult.Error(
                code = "NETWORK_UNAVAILABLE",
                message = UserFacingErrorMapper.message(code = "NETWORK_UNAVAILABLE"),
            )
        }
    }

    /**
     * `POST /terminals` (OWNER) untuk deviceId perangkat ini. Kode error backend
     * (`TERMINAL_CODE_TAKEN`, `TERMINAL_DEVICE_ALREADY_REGISTERED`, `PLAN_LIMIT_REACHED`)
     * diteruskan apa adanya di [TerminalActionResult.Error.code].
     */
    suspend fun registerTerminal(
        terminalCode: String,
        label: String?,
    ): TerminalActionResult<PosTerminalDto> {
        val normalizedCode = terminalCode.trim()
        if (!ReceiptNumberFormatter.isValidTerminalCode(normalizedCode)) {
            return TerminalActionResult.Error(
                code = "INVALID_TERMINAL_CODE",
                message = "Kode perangkat harus 2 angka, dari 01 sampai 99.",
            )
        }
        val api = terminalApiProvider?.invoke()
            ?: return TerminalActionResult.Error("API_UNAVAILABLE", "Perangkat belum bisa diatur. Coba lagi.")
        val deviceId = getDeviceId()
        val request = CreateTerminalRequestDto(
            terminalCode = normalizedCode,
            deviceId = deviceId,
            label = label?.trim()?.takeIf(String::isNotBlank),
        )
        return when (val result = safeApiCall { api.registerTerminal(request) }) {
            is NetworkResult.Success -> {
                val terminal = result.data.data
                    ?: return TerminalActionResult.Error("REGISTER_TERMINAL_FAILED", "HP ini belum berhasil didaftarkan. Coba lagi.")
                localAppSettingsDataSource.setTerminalConfig(
                    terminalCode = terminal.terminalCode,
                    label = terminal.label,
                    syncedAtMillis = nowMillis(),
                )
                recoverSequenceFromServer(terminal.terminalCode, minimumSequence = 0)
                TerminalActionResult.Success(terminal.toPosTerminal())
            }
            is NetworkResult.Error -> TerminalActionResult.Error(result.code, terminalErrorMessage(result.code, result.message))
            is NetworkResult.Exception -> TerminalActionResult.Error(
                code = "NETWORK_UNAVAILABLE",
                message = UserFacingErrorMapper.message(code = "NETWORK_UNAVAILABLE"),
            )
        }
    }

    /** `PUT /terminals/{code}/reassign` (OWNER) ke deviceId perangkat ini. */
    suspend fun reassignTerminal(
        terminalCode: String,
        label: String?,
    ): TerminalActionResult<ReassignTerminalResponseDto> {
        val normalizedCode = terminalCode.trim()
        if (!ReceiptNumberFormatter.isValidTerminalCode(normalizedCode)) {
            return TerminalActionResult.Error(
                code = "INVALID_TERMINAL_CODE",
                message = "Kode perangkat harus 2 angka, dari 01 sampai 99.",
            )
        }
        val api = terminalApiProvider?.invoke()
            ?: return TerminalActionResult.Error("API_UNAVAILABLE", "Perangkat belum bisa diatur. Coba lagi.")
        val request = ReassignTerminalRequestDto(
            deviceId = getDeviceId(),
            label = label?.trim()?.takeIf(String::isNotBlank),
        )
        return when (val result = safeApiCall { api.reassignTerminal(normalizedCode, request) }) {
            is NetworkResult.Success -> {
                val payload = result.data.data
                    ?: return TerminalActionResult.Error("REASSIGN_TERMINAL_FAILED", "Kode belum berhasil dipindahkan. Coba lagi.")
                localAppSettingsDataSource.setTerminalConfig(
                    terminalCode = payload.terminal.terminalCode,
                    label = payload.terminal.label,
                    syncedAtMillis = nowMillis(),
                )
                recoverSequenceFromServer(payload.terminal.terminalCode, minimumSequence = 0)
                TerminalActionResult.Success(
                    ReassignTerminalResponseDto(
                        terminal = payload.terminal.toPosTerminal(),
                        previousDeviceId = payload.previousDeviceId,
                        warning = payload.warning,
                    )
                )
            }
            is NetworkResult.Error -> TerminalActionResult.Error(result.code, terminalErrorMessage(result.code, result.message))
            is NetworkResult.Exception -> TerminalActionResult.Error(
                code = "NETWORK_UNAVAILABLE",
                message = UserFacingErrorMapper.message(code = "NETWORK_UNAVAILABLE"),
            )
        }
    }

    companion object {
        const val MAX_DAILY_SEQUENCE = 999_999
        const val TERMINAL_NOT_REGISTERED_MESSAGE =
            "HP ini belum terdaftar sebagai HP kasir. Minta pemilik mendaftarkannya di Pengaturan, Perangkat kasir."
        const val TERMINAL_INACTIVE_MESSAGE =
            "HP ini dinonaktifkan oleh pemilik. Hubungi pemilik toko."

        /** Pesan berdasarkan `error.code` backend; fallback ke pesan yang sudah dipetakan. */
        fun terminalErrorMessage(code: String, fallback: String): String = when (code.uppercase()) {
            "TERMINAL_CODE_TAKEN" -> "Kode perangkat sudah dipakai HP lain. Pilih kode lain."
            "TERMINAL_DEVICE_ALREADY_REGISTERED" -> "HP ini sudah terdaftar dengan kode perangkat lain."
            "TERMINAL_INACTIVE" -> TERMINAL_INACTIVE_MESSAGE
            "PLAN_LIMIT_REACHED" -> "Batas jumlah perangkat kasir pada paket usaha sudah tercapai."
            else -> fallback
        }
    }
}

internal fun TerminalV1Dto.toPosTerminal(): PosTerminalDto = PosTerminalDto(
    id = id,
    terminalCode = terminalCode,
    deviceId = deviceId,
    label = label,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    outletId = outletId,
    lastSeenAt = lastSeenAt,
    appVersion = appVersion,
)
