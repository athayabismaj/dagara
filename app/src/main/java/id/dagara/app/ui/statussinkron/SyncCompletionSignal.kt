package id.dagara.app.ui.statussinkron

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow

/**
 * Satu event setiap kali tombol sinkron masuk ke [SyncButtonMode.DONE] dari keadaan lain, yaitu saat
 * semua perubahan berhasil terkirim. Keadaan awal DONE (mis. halaman dibuka saat centang masih tampil)
 * tidak dihitung, agar layar tidak memuat ulang dua kali.
 */
internal fun syncSucceededEvents(modes: Flow<SyncButtonMode>): Flow<Unit> = flow {
    var previous: SyncButtonMode? = null
    modes.distinctUntilChanged().collect { mode ->
        if (mode == SyncButtonMode.DONE && previous != null && previous != SyncButtonMode.DONE) emit(Unit)
        previous = mode
    }
}

/**
 * Memanggil [onSucceeded] setiap kali sinkron selesai berhasil. Hanya membaca keadaan tombol sinkron;
 * tidak memicu atau mengubah sinkronisasi.
 */
@Composable
internal fun OnSyncSucceeded(onSucceeded: () -> Unit) {
    val controller = LocalSyncButtonController.current ?: return
    val callback by rememberUpdatedState(onSucceeded)
    LaunchedEffect(controller) {
        syncSucceededEvents(snapshotFlow { controller.state.mode }).collect { callback() }
    }
}
