package id.dagara.app.ui.settings

import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.components.notifications.NotifKind

internal val NEEDS_INTERNET = Notif(NotifKind.TERTAHAN, "Butuh internet", "Sambungkan dulu, lalu coba lagi")
internal val PASSWORD_CHANGED = Notif(NotifKind.BERHASIL, "Kata sandi diganti", "Pakai yang baru saat masuk lagi")
