package id.dagara.app.data.local.isolation

import id.dagara.app.data.local.dao.CheckoutDraftDao
import id.dagara.app.data.local.database.DeviceUserNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** Transaksi diparkir milik satu akun di HP ini. Hanya nama dan jumlah; isinya tetap milik kasirnya. */
data class ParkedOrders(val cashierName: String?, val count: Int)

/** Pesanan parkir tidak pernah dikirim ke server, jadi HP ini satu-satunya tempatnya. */
internal suspend fun readParkedOrders(drafts: CheckoutDraftDao, names: DeviceUserNames): List<ParkedOrders> =
    drafts.getAll().mapNotNull { draft ->
        val count = draft.heldCartsJson?.takeIf(String::isNotBlank)?.let(::countParked) ?: 0
        if (count > 0) ParkedOrders(names.nameOf(draft.ownerUserId), count) else null
    }.sortedByDescending { it.count }

/** Yang tidak terbaca dihitung satu: lebih baik menahan daripada menghapus pesanan yang tidak dikenali. */
private fun countParked(heldCartsJson: String): Int =
    runCatching { Json.parseToJsonElement(heldCartsJson).jsonObject.getValue("carts").jsonArray.size }.getOrDefault(1)
