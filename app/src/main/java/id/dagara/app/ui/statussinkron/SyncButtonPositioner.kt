package id.dagara.app.ui.statussinkron

import android.content.Context
import androidx.compose.ui.geometry.Rect

/** Posisi diingat terpisah per kelas tata letak (sama dengan batas shell Beranda). */
enum class SyncButtonLayoutClass {
    PHONE,
    TABLET_PORTRAIT,
    TABLET_LANDSCAPE;

    companion object {
        fun fromWidthDp(widthDp: Float): SyncButtonLayoutClass = when {
            widthDp < 600f -> PHONE
            widthDp < 1000f -> TABLET_PORTRAIT
            else -> TABLET_LANDSCAPE
        }
    }
}

enum class SyncButtonSide { LEFT, RIGHT }

/** Sisi tepi dan jarak atas tombol (dp, dalam koordinat lapisan tombol). */
data class SyncButtonPosition(val side: SyncButtonSide, val top: Float)

/**
 * Batas gerak tombol, semua dalam dp di koordinat lapisan tombol.
 * @param contentStart tepi kiri area isi (tablet: tepi kanan rel/sidebar; HP 0).
 * @param contentEnd tepi kanan area tombol (lebar layar, atau tepi kiri panel tetap di kanan).
 * @param headerBottom bawah header (sudah termasuk strip Offline bila tampil).
 * @param bottomLimit atas bilah bawah (HP) atau bawah layar di atas bilah navigasi sistem (tablet).
 * @param fab kotak FAB di HP; null bila halaman tidak punya FAB (dipakai area FAB standar).
 */
data class SyncButtonBounds(
    val width: Float,
    val height: Float,
    val contentStart: Float = 0f,
    val contentEnd: Float = width,
    val headerBottom: Float,
    val bottomLimit: Float,
    val fab: Rect? = null,
    val layoutClass: SyncButtonLayoutClass = SyncButtonLayoutClass.fromWidthDp(width),
) {
    val isPhone: Boolean get() = layoutClass == SyncButtonLayoutClass.PHONE

    /** FAB yang dihindari di tepi kanan HP: FAB terdaftar, atau area FAB standar (56, kanan 16, 16 di atas bilah bawah). */
    val effectiveFab: Rect?
        get() = when {
            !isPhone -> null
            fab != null -> fab
            else -> Rect(
                left = width - SyncButtonPositioner.EDGE - STANDARD_FAB,
                top = bottomLimit - SyncButtonPositioner.EDGE - STANDARD_FAB,
                right = width - SyncButtonPositioner.EDGE,
                bottom = bottomLimit - SyncButtonPositioner.EDGE,
            )
        }

    private companion object {
        const val STANDARD_FAB = 56f
    }
}

object SyncButtonPositioner {
    const val SIZE = 48f
    const val EDGE = 16f
    const val HEADER_GAP = 12f
    const val BOTTOM_GAP = 16f
    const val FAB_GAP = 12f
    const val KEY_STEP = 24f
    const val DRAG_SLOP = 6f

    /** Letak awal: kiri. HP: tengahnya sejajar tengah FAB; tablet: kiri bawah area isi. */
    fun initial(bounds: SyncButtonBounds): SyncButtonPosition {
        val fab = bounds.effectiveFab
        val top = if (fab != null) fab.center.y - SIZE / 2f else bounds.bottomLimit - BOTTOM_GAP - SIZE
        return clamp(SyncButtonPosition(SyncButtonSide.LEFT, top), bounds)
    }

    fun x(side: SyncButtonSide, bounds: SyncButtonBounds): Float = when (side) {
        SyncButtonSide.LEFT -> bounds.contentStart + EDGE
        SyncButtonSide.RIGHT -> bounds.contentEnd - EDGE - SIZE
    }

    fun minTop(bounds: SyncButtonBounds): Float = bounds.headerBottom + HEADER_GAP

    fun maxTop(side: SyncButtonSide, bounds: SyncButtonBounds): Float {
        var limit = bounds.bottomLimit - BOTTOM_GAP - SIZE
        val fab = bounds.effectiveFab
        if (side == SyncButtonSide.RIGHT && fab != null) {
            limit = minOf(limit, fab.top - FAB_GAP - SIZE)
        }
        return limit
    }

    /** Dijepit ke batas: tidak melewati header, bilah bawah, dan (kanan HP) FAB. */
    fun clamp(position: SyncButtonPosition, bounds: SyncButtonBounds): SyncButtonPosition {
        val min = minTop(bounds)
        val max = maxOf(min, maxTop(position.side, bounds))
        return position.copy(top = position.top.coerceIn(min, max))
    }

    /** Dilepas setelah diseret: menempel ke tepi kiri/kanan terdekat dari titik tengah tombol. */
    fun snap(centerX: Float, top: Float, bounds: SyncButtonBounds): SyncButtonPosition {
        val middle = (bounds.contentStart + bounds.contentEnd) / 2f
        val side = if (centerX < middle) SyncButtonSide.LEFT else SyncButtonSide.RIGHT
        return clamp(SyncButtonPosition(side, top), bounds)
    }

    /** Papan ketik: kiri/kanan pindah ke tepi itu, atas/bawah menggeser 24. */
    fun moveByKey(position: SyncButtonPosition, key: SyncButtonKey, bounds: SyncButtonBounds): SyncButtonPosition {
        val moved = when (key) {
            SyncButtonKey.LEFT -> position.copy(side = SyncButtonSide.LEFT)
            SyncButtonKey.RIGHT -> position.copy(side = SyncButtonSide.RIGHT)
            SyncButtonKey.UP -> position.copy(top = position.top - KEY_STEP)
            SyncButtonKey.DOWN -> position.copy(top = position.top + KEY_STEP)
        }
        return clamp(moved, bounds)
    }
}

enum class SyncButtonKey { LEFT, RIGHT, UP, DOWN }

/** Penyimpan posisi tombol (sisi dan jarak atas) per kelas tata letak. Bukan data sensitif. */
interface SyncButtonPositionStore {
    fun load(layoutClass: SyncButtonLayoutClass): SyncButtonPosition?
    fun save(layoutClass: SyncButtonLayoutClass, position: SyncButtonPosition)
}

class InMemorySyncButtonPositionStore : SyncButtonPositionStore {
    private val positions = mutableMapOf<SyncButtonLayoutClass, SyncButtonPosition>()
    override fun load(layoutClass: SyncButtonLayoutClass): SyncButtonPosition? = positions[layoutClass]
    override fun save(layoutClass: SyncButtonLayoutClass, position: SyncButtonPosition) {
        positions[layoutClass] = position
    }
}

class SharedPrefsSyncButtonPositionStore(context: Context) : SyncButtonPositionStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(layoutClass: SyncButtonLayoutClass): SyncButtonPosition? {
        val key = layoutClass.name.lowercase()
        val side = prefs.getString("sync_button_${key}_side", null)
            ?.let { runCatching { SyncButtonSide.valueOf(it) }.getOrNull() }
            ?: return null
        if (!prefs.contains("sync_button_${key}_top")) return null
        return SyncButtonPosition(side, prefs.getFloat("sync_button_${key}_top", 0f))
    }

    override fun save(layoutClass: SyncButtonLayoutClass, position: SyncButtonPosition) {
        val key = layoutClass.name.lowercase()
        prefs.edit()
            .putString("sync_button_${key}_side", position.side.name)
            .putFloat("sync_button_${key}_top", position.top)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "dagara_ui_prefs"
    }
}
