package com.tbterminal.app.ui.terminal

import com.tbterminal.app.data.local.receipt.TerminalReceiptSequenceManager
import com.tbterminal.app.data.local.receipt.TerminalSyncResult
import com.tbterminal.app.data.model.PosTerminalDto
import org.junit.Assert.assertEquals
import org.junit.Test

class TerminalGateDecisionTest {
    private val deviceId = "android-abc123"

    @Test
    fun registeredOnServer_allowsPos() {
        val state = resolveTerminalGate(
            TerminalSyncResult.Synced(PosTerminalDto("t1", "03", deviceId), 0, 0),
            cachedTerminalCode = null,
            deviceId = deviceId,
        )
        assertEquals(TerminalGateState.Registered("03"), state)
    }

    @Test
    fun unregisteredOnServer_blocksPos_evenWithStaleCache() {
        val state = resolveTerminalGate(
            TerminalSyncResult.Unregistered("x"),
            cachedTerminalCode = "01",
            deviceId = deviceId,
        )
        assertEquals(TerminalGateState.Unregistered(deviceId), state)
    }

    @Test
    fun inactiveOnServer_blocksPos_withClearOwnerMessage() {
        val msg = TerminalReceiptSequenceManager.TERMINAL_INACTIVE_MESSAGE
        val state = resolveTerminalGate(
            TerminalSyncResult.Inactive(msg),
            cachedTerminalCode = "01",
            deviceId = deviceId,
        )
        assertEquals(TerminalGateState.Inactive(msg, deviceId), state)
    }

    @Test
    fun serverUnreachable_withCachedCode_continuesOffline() {
        val state = resolveTerminalGate(
            TerminalSyncResult.Failed("NETWORK_UNAVAILABLE", "offline"),
            cachedTerminalCode = "02",
            deviceId = deviceId,
        )
        assertEquals(TerminalGateState.Registered("02"), state)
    }

    @Test
    fun serverUnreachable_withoutCachedCode_showsErrorAndBlocks() {
        val state = resolveTerminalGate(
            TerminalSyncResult.Failed("NETWORK_UNAVAILABLE", "offline"),
            cachedTerminalCode = null,
            deviceId = deviceId,
        )
        assertEquals(TerminalGateState.Error("offline", deviceId), state)
    }

    @Test
    fun terminalErrorMessages_followBackendCodes() {
        val fallback = "fallback"
        assertEquals(
            "Kode terminal ini sudah dipakai perangkat lain. Pilih kode lain.",
            TerminalReceiptSequenceManager.terminalErrorMessage("TERMINAL_CODE_TAKEN", fallback),
        )
        assertEquals(
            "Perangkat ini sudah terdaftar sebagai terminal lain.",
            TerminalReceiptSequenceManager.terminalErrorMessage("TERMINAL_DEVICE_ALREADY_REGISTERED", fallback),
        )
        assertEquals(
            "Batas jumlah terminal pada paket usaha sudah tercapai.",
            TerminalReceiptSequenceManager.terminalErrorMessage("PLAN_LIMIT_REACHED", fallback),
        )
        assertEquals(fallback, TerminalReceiptSequenceManager.terminalErrorMessage("SOMETHING_ELSE", fallback))
    }
}
