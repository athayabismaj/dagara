package id.dagara.app.data.cash

/** Antrean tidak bergerak: pembukaan sudah diputuskan server, penutupan belum terkirim. */
internal object SilentShiftSender : ShiftSender {
    override suspend fun sendOpening(shiftLocalId: Long): ShiftSendResult = ShiftSendResult.Settled
    override suspend fun sendClosing(shiftLocalId: Long): Boolean = false
}
