package id.dagara.app.data.printer.label

import android.content.Context
import android.content.SharedPreferences
import id.dagara.app.data.session.SessionUser
import id.dagara.app.domain.pricing.LabelPrice
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Pemilik antrean label: satu pengguna di satu usaha. */
data class LabelOwner(val tenantId: String, val userId: String)

/** `null` bila usaha atau penggunanya tidak dikenal; antreannya tidak boleh tercampur dengan milik orang lain. */
fun SessionUser.labelOwner(): LabelOwner? {
    val tenant = tenantId?.takeIf(String::isNotBlank) ?: return null
    val user = userId?.takeIf(String::isNotBlank) ?: return null
    return LabelOwner(tenant, user)
}

/** Isi label seperti saat dicetak, supaya bisa dibandingkan dengan data terbaru ketika dilanjutkan. */
@Serializable
data class LabelQueueItem(
    val productId: String,
    val productName: String,
    val sku: String,
    val unitName: String,
    /** Kosong untuk label "Barcode + SKU". */
    val amount: Long? = null,
    val originalAmount: Long? = null,
    val taxNote: String? = null,
    val withBarcode: Boolean = true,
    val copies: Int,
)

@Serializable
data class LabelQueue(
    val id: String,
    val createdAtMillis: Long,
    val storeName: String,
    /** `false` = cara teks, untuk printer yang tidak bisa mencetak gambar. */
    val asImage: Boolean,
    val items: List<LabelQueueItem>,
    /** Jumlah label yang sudah diterima printer, dihitung dari label pertama. */
    val sent: Int = 0,
) {
    val total: Int get() = items.sumOf(LabelQueueItem::copies)
    val isPriced: Boolean get() = items.any { it.amount != null }

    /** Produk dan nomor salinan untuk label ke-[number] (mulai 1), mis. "label 2 dari 3". */
    fun positionOf(number: Int): LabelPosition? {
        var before = 0
        items.forEachIndexed { index, item ->
            if (number in before + 1..before + item.copies) {
                // Produk yang harganya berubah di tengah cetakan tercatat dua kali; salinannya tetap dihitung bersambung.
                val earlier = items.take(index).filter { it.productId == item.productId }.sumOf(LabelQueueItem::copies)
                return LabelPosition(item, number - before + earlier, items.filter { it.productId == item.productId }.sumOf(LabelQueueItem::copies))
            }
            before += item.copies
        }
        return null
    }

    /** Tiap isi antrean dan berapa labelnya yang sudah terkirim. */
    fun sentCopies(): List<Pair<LabelQueueItem, Int>> {
        var before = 0
        return items.map { item -> (item to (sent - before).coerceIn(0, item.copies)).also { before += item.copies } }
    }

    /** Mengubah isi label yang belum terkirim; `null` = tidak jadi dicetak. Yang sudah terkirim tetap tercatat apa adanya. */
    fun mapUnsent(transform: (LabelQueueItem) -> LabelQueueItem?): LabelQueue {
        val changed = sentCopies().flatMap { (item, printed) ->
            val rest = item.copies - printed
            listOfNotNull(
                item.copy(copies = printed).takeIf { printed > 0 },
                if (rest > 0) transform(item.copy(copies = rest)) else null,
            )
        }
        val merged = changed.fold(emptyList<LabelQueueItem>()) { done, item ->
            val last = done.lastOrNull()
            if (last != null && last.copy(copies = item.copies) == item) done.dropLast(1) + item.copy(copies = last.copies + item.copies)
            else done + item
        }
        return copy(items = merged)
    }
}

/** Salinan ke-[copy] dari [copies] label produk ini. */
data class LabelPosition(val item: LabelQueueItem, val copy: Int, val copies: Int)

fun LabelQueueItem.toContent(storeName: String) = LabelContent(
    storeName = storeName,
    productName = productName,
    sku = sku,
    unitName = unitName,
    price = amount?.let { LabelPrice(it, originalAmount, taxNote) },
    withBarcode = withBarcode,
)

/** Menyimpan cetakan yang belum selesai supaya bisa dilanjutkan setelah aplikasi tertutup. */
interface LabelQueueStore {
    fun load(owner: LabelOwner): LabelQueue?
    fun save(owner: LabelOwner, queue: LabelQueue)
    fun saveProgress(owner: LabelOwner, sent: Int)
    fun clear(owner: LabelOwner)

    /** Saat keluar akun: antrean semua pemilik dihapus. Cara cetak tetap diingat karena milik perangkat. */
    fun clearAll()

    /** Cara cetak yang dipilih di perangkat ini. */
    var printsAsImage: Boolean
}

class PreferencesLabelQueueStore(
    private val preferences: SharedPreferences,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : LabelQueueStore {
    constructor(context: Context) : this(context.getSharedPreferences("label_print_queue", Context.MODE_PRIVATE))

    private val json = Json { ignoreUnknownKeys = true }

    override fun load(owner: LabelOwner): LabelQueue? {
        val saved = preferences.getString(queueKey(owner), null) ?: return null
        val queue = try {
            json.decodeFromString<LabelQueue>(saved)
        } catch (_: SerializationException) {
            null
        }
        val sent = preferences.getInt(sentKey(owner), 0)
        val age = nowMillis() - (queue?.createdAtMillis ?: 0)
        if (queue == null || age !in -MAX_AGE_MILLIS..MAX_AGE_MILLIS || sent >= queue.total) {
            clear(owner)
            return null
        }
        return queue.copy(sent = sent.coerceAtLeast(0))
    }

    override fun save(owner: LabelOwner, queue: LabelQueue) {
        preferences.edit()
            .putString(queueKey(owner), json.encodeToString(LabelQueue.serializer(), queue))
            .putInt(sentKey(owner), queue.sent)
            .apply()
    }

    override fun saveProgress(owner: LabelOwner, sent: Int) {
        // Antrean bisa baru saja dihapus karena keluar akun; jangan tinggalkan sisa catatannya.
        if (preferences.contains(queueKey(owner))) preferences.edit().putInt(sentKey(owner), sent).apply()
    }

    override fun clear(owner: LabelOwner) {
        preferences.edit().remove(queueKey(owner)).remove(sentKey(owner)).apply()
    }

    override fun clearAll() {
        val editor = preferences.edit()
        preferences.all.keys.filter { it != KEY_AS_IMAGE }.forEach(editor::remove)
        editor.apply()
    }

    override var printsAsImage: Boolean
        get() = preferences.getBoolean(KEY_AS_IMAGE, true)
        set(value) = preferences.edit().putBoolean(KEY_AS_IMAGE, value).apply()

    private fun queueKey(owner: LabelOwner) = "queue|${owner.tenantId}|${owner.userId}"

    private fun sentKey(owner: LabelOwner) = "sent|${owner.tenantId}|${owner.userId}"

    private companion object {
        const val KEY_AS_IMAGE = "as_image"
        const val MAX_AGE_MILLIS = 24L * 60 * 60 * 1000
    }
}
