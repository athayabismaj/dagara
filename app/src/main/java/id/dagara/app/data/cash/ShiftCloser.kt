package id.dagara.app.data.cash

import id.dagara.app.data.local.cashsession.LocalCashSessionResult
import id.dagara.app.data.local.cashsession.LocalCashSessionService
import id.dagara.app.data.local.database.CashSessionLocalDataSource
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal

sealed interface CloseShiftResult {
    /** Angkanya dari server. [byOther]: ternyata sudah ditutup lebih dulu, misalnya oleh pemilik; hitungan kasir tidak dipakai. */
    data class OnServer(val session: CashSession, val byOther: Boolean) : CloseShiftResult

    /** Tertutup di HP; penutupannya terkirim sendiri setelah data shift ini. */
    data class OnPhone(val session: LocalCashSessionEntity, val isUnreachable: Boolean) : CloseShiftResult
    data class Refused(val message: String) : CloseShiftResult
}

/**
 * Tutup shift. Seperti [ShiftOpener], penutupan ditulis ke HP dulu dengan satu identitas lalu langsung dikirim. Jawaban yang hilang
 * tidak menutup dua kali, dan shift berikutnya tetap bisa dibuka walau internet belum kembali.
 */
class ShiftCloser(
    private val repository: CashReconciliationRepository,
    private val sessions: CashSessionLocalDataSource?,
    private val shifts: LocalCashSessionService?,
    private val sendClosing: (suspend (shiftLocalId: Long) -> Boolean)?,
    private val matcher: ShiftMatcher? = null,
) {
    suspend fun close(localId: Long, countedCash: BigDecimal, note: String, isOffline: Boolean): CloseShiftResult {
        val service = shifts ?: return CloseShiftResult.Refused("Shift belum bisa ditutup di HP ini.")
        val serverId = service.find(localId)?.serverId?.takeIf(String::isNotBlank)
        var isUnreachable = isOffline
        if (!isOffline && serverId != null) {
            val askedAt = sessions?.now() ?: 0L
            when (val current = repository.getSessionById(serverId)) {
                is RepositoryResult.Success -> {
                    sessions?.mirrorRemoteSession(current.data, askedAt)
                    if (!current.data.status.equals("OPEN", ignoreCase = true)) return CloseShiftResult.OnServer(current.data, byOther = true)
                    matcher?.settle(localId)
                }
                else -> {
                    isUnreachable = ServerUnavailabilityClassifier.isServerUnavailable(current)
                    if (!isUnreachable) return CloseShiftResult.Refused(current.problem())
                }
            }
        }
        val closed = when (val saved = service.closeLocalSession(localId, countedCash, note)) {
            is LocalCashSessionResult.Success -> saved.session
            is LocalCashSessionResult.Failed -> return CloseShiftResult.Refused(saved.message)
        }
        val isSent = !isUnreachable && sendClosing?.invoke(localId) == true
        val onPhone = service.find(localId) ?: closed
        val askedAt = sessions?.now() ?: 0L
        val result = onPhone.serverId?.takeIf { isSent }?.let { repository.getSessionById(it) } as? RepositoryResult.Success
            ?: return CloseShiftResult.OnPhone(onPhone, isUnreachable)
        sessions?.mirrorRemoteSession(result.data, askedAt)
        return CloseShiftResult.OnServer(result.data, byOther = false)
    }

    private fun RepositoryResult<*>.problem(): String = (this as? RepositoryResult.Error)?.message ?: UserFacingErrorMapper.message()
}
