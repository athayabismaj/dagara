package id.dagara.app.data.session

import android.util.Log
import id.dagara.app.BuildConfig

/** Sebab aplikasi terkunci. Hanya untuk log versi debug, supaya PIN yang diminta tanpa sebab yang jelas bisa ditelusuri. */
enum class LockReason(internal val label: String) {
    APP_OPENED("aplikasi baru dibuka"),
    STILL_LOCKED("belum dibuka sejak terakhir terkunci"),
    RESTARTED_OR_UPDATED("HP menyala ulang atau aplikasi diperbarui"),
    IDLE("diam melewati batas"),
    NO_ACTIVITY_RECORD("catatan aktivitas tidak ada"),
    OLD_ACTIVITY_RECORD("catatan aktivitas dari sebelum HP menyala ulang"),
    CHECK_FAILED("pemeriksaan gagal"),
    LOCK_BUTTON("tombol kunci"),
    TOO_MANY_ATTEMPTS("terlalu banyak salah saat mengganti PIN"),
    SIGNED_IN("baru masuk akun"),
    SIGNED_OUT("keluar akun"),
    SESSION_ENDED("sesi habis"),
    OTHER("lainnya"),
}

internal object LockLog {
    const val TAG = "KunciAplikasi"

    fun locked(reason: LockReason) {
        if (BuildConfig.DEBUG) runCatching { Log.i(TAG, "terkunci, alasan: ${reason.label}") }
    }

    /** Hanya jenis kesalahannya yang ditulis; pesannya bisa memuat isi data. */
    fun failure(action: String, error: Throwable) {
        runCatching { Log.w(TAG, "$action gagal: ${error.javaClass.simpleName}") }
    }
}
