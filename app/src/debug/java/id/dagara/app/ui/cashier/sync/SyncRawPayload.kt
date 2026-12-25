package id.dagara.app.ui.cashier.sync

import id.dagara.app.data.repository.CashierSyncItemUi

/** Isi kiriman mentah, hanya di aplikasi debug untuk pengembang. */
internal fun rawSyncPayload(item: CashierSyncItemUi): String? = item.payloadJson?.takeIf(String::isNotBlank)
