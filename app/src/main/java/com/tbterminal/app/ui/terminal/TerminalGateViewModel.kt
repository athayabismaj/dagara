package com.tbterminal.app.ui.terminal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tbterminal.app.data.local.receipt.ReceiptNumberFormatter
import com.tbterminal.app.data.local.receipt.TerminalReceiptSequenceManager
import com.tbterminal.app.data.local.receipt.TerminalSyncResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface TerminalGateState {
    data object Checking : TerminalGateState
    data class Registered(val terminalCode: String) : TerminalGateState
    data class Unregistered(val deviceId: String) : TerminalGateState
    data class Inactive(val message: String, val deviceId: String) : TerminalGateState
    data class Error(val message: String, val deviceId: String) : TerminalGateState
}

/**
 * Keputusan gate terminal (murni, bisa diuji):
 * - Server bilang terdaftar → lanjut.
 * - Server bilang belum terdaftar/nonaktif → POS diblokir (tanpa logout).
 * - Server tidak terjangkau → lanjut HANYA bila kode terminal tersimpan dari verifikasi sebelumnya
 *   (alur offline lama tetap berjalan); selain itu tampilkan error + coba lagi.
 */
internal fun resolveTerminalGate(
    syncResult: TerminalSyncResult,
    cachedTerminalCode: String?,
    deviceId: String,
): TerminalGateState = when (syncResult) {
    is TerminalSyncResult.Synced -> TerminalGateState.Registered(syncResult.terminal.terminalCode)
    is TerminalSyncResult.Unregistered -> TerminalGateState.Unregistered(deviceId)
    is TerminalSyncResult.Inactive -> TerminalGateState.Inactive(syncResult.message, deviceId)
    is TerminalSyncResult.Failed -> if (ReceiptNumberFormatter.isValidTerminalCode(cachedTerminalCode)) {
        TerminalGateState.Registered(cachedTerminalCode!!.trim())
    } else {
        TerminalGateState.Error(syncResult.message, deviceId)
    }
}

class TerminalGateViewModel(
    private val terminalManager: TerminalReceiptSequenceManager,
) : ViewModel() {
    private val _state = MutableStateFlow<TerminalGateState>(TerminalGateState.Checking)
    val state: StateFlow<TerminalGateState> = _state.asStateFlow()

    init {
        check()
    }

    fun check() {
        _state.update { TerminalGateState.Checking }
        viewModelScope.launch {
            val result = terminalManager.syncFromServer()
            val cached = terminalManager.getCachedTerminalConfig().terminalCode
            _state.value = resolveTerminalGate(result, cached, terminalManager.getDeviceId())
        }
    }
}
