package id.dagara.app.ui.statussinkron

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

/** Bagian halaman yang tidak boleh ditutup tombol bundar sinkron. */
enum class SyncObstacleKind {
    /** Header halaman: tombol paling tinggi 12 di bawahnya. */
    HEADER,

    /** Bilah bawah (HP) atau bilah aksi bawah: tombol paling rendah 16 di atasnya. */
    BOTTOM_BAR,

    /** FAB di HP: di tepi kanan tombol paling rendah 12 di atasnya. */
    FAB,

    /** Rel/sidebar tablet: tepi kanannya menjadi tepi kiri area isi. */
    CONTENT_START,

    /** Panel tetap di kanan (keranjang POS tablet): tepi kirinya menjadi tepi kanan area tombol. */
    CONTENT_END,
}

/**
 * Pemegang keadaan tombol bundar sinkron untuk seluruh aplikasi: keadaan antrean, posisi per kelas
 * tata letak (diingat lewat [store]), kotak info terbuka, dan batas yang didaftarkan halaman.
 */
@Stable
class SyncButtonController(
    private val store: SyncButtonPositionStore,
    val onRetry: () -> Unit,
    val onOpenSyncPage: (() -> Unit)?,
) {
    var state by mutableStateOf(SyncIndicatorState())
    var boxOpen by mutableStateOf(false)

    private val positions = mutableStateMapOf<SyncButtonLayoutClass, SyncButtonPosition>()
    private val obstacles = mutableStateMapOf<Any, Pair<SyncObstacleKind, Rect>>()
    private val obstacleOrder = mutableStateListOf<Any>()

    /** Jumlah penutup layar (kunci PIN kasir) yang sedang tampil: selama itu tombol disembunyikan. */
    var suppressCount by mutableIntStateOf(0)
        internal set

    /** Jumlah shell yang memasang lapisan tombolnya sendiri (di bawah lapisan redup laci). */
    var shellLayerCount by mutableIntStateOf(0)
        internal set

    fun updateState(newState: SyncIndicatorState) {
        state = newState
        if (newState.mode == SyncButtonMode.HIDDEN || newState.mode == SyncButtonMode.DONE) boxOpen = false
    }

    fun positionFor(bounds: SyncButtonBounds): SyncButtonPosition {
        val saved = positions[bounds.layoutClass] ?: store.load(bounds.layoutClass)
        return SyncButtonPositioner.clamp(saved ?: SyncButtonPositioner.initial(bounds), bounds)
    }

    fun savePosition(layoutClass: SyncButtonLayoutClass, position: SyncButtonPosition) {
        positions[layoutClass] = position
        store.save(layoutClass, position)
    }

    fun reportObstacle(token: Any, kind: SyncObstacleKind, boundsInWindow: Rect) {
        if (!obstacles.containsKey(token)) obstacleOrder += token
        obstacles[token] = kind to boundsInWindow
    }

    fun removeObstacle(token: Any) {
        obstacles.remove(token)
        obstacleOrder.remove(token)
    }

    /**
     * Batas dari jenis [kind] dalam koordinat jendela (piksel). Bila beberapa terdaftar (header shell dan
     * header halaman, bilah bawah dan dok keranjang), dipakai yang paling membatasi: header terbawah,
     * bilah bawah teratas, rel terlebar, panel kanan terlebar; FAB terbaru.
     */
    fun obstacle(kind: SyncObstacleKind): Rect? {
        val rects = obstacleOrder.mapNotNull { token -> obstacles[token]?.takeIf { it.first == kind }?.second }
        if (rects.isEmpty()) return null
        return when (kind) {
            SyncObstacleKind.HEADER -> rects.maxBy { it.bottom }
            SyncObstacleKind.BOTTOM_BAR -> rects.minBy { it.top }
            SyncObstacleKind.CONTENT_START -> rects.maxBy { it.right }
            SyncObstacleKind.CONTENT_END -> rects.minBy { it.left }
            SyncObstacleKind.FAB -> rects.last()
        }
    }
}

val LocalSyncButtonController = compositionLocalOf<SyncButtonController?> { null }

/** Mendaftarkan elemen ini sebagai batas tombol bundar sinkron (header, bilah bawah, FAB, rel). */
fun Modifier.syncButtonObstacle(kind: SyncObstacleKind): Modifier = composed {
    val controller = LocalSyncButtonController.current ?: return@composed Modifier
    val token = remember { Any() }
    DisposableEffect(controller, token) {
        onDispose { controller.removeObstacle(token) }
    }
    Modifier.onGloballyPositioned { coordinates ->
        controller.reportObstacle(token, kind, coordinates.boundsInWindow())
    }
}

/**
 * Dipanggil shell yang memasang [SyncButtonLayer] sendiri (misalnya agar tombol berada di bawah
 * lapisan redup laci). Selama terpasang, lapisan cadangan di akar aplikasi tidak menggambar tombol.
 */
@Composable
internal fun RegisterShellSyncLayer(controller: SyncButtonController) {
    DisposableEffect(controller) {
        controller.shellLayerCount += 1
        onDispose { controller.shellLayerCount -= 1 }
    }
}

/** Menyembunyikan tombol bundar sinkron selama composable ini tampil (misalnya kunci layar PIN kasir). */
@Composable
fun SuppressSyncButton() {
    val controller = LocalSyncButtonController.current ?: return
    DisposableEffect(controller) {
        controller.suppressCount += 1
        controller.boxOpen = false
        onDispose { controller.suppressCount -= 1 }
    }
}
