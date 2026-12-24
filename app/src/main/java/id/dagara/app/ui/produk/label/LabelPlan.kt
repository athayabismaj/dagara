package id.dagara.app.ui.produk.label

import id.dagara.app.data.printer.label.LabelBarcode
import id.dagara.app.data.printer.label.LabelItem
import id.dagara.app.data.printer.label.LabelPaper
import id.dagara.app.data.printer.label.LabelQueue
import id.dagara.app.data.printer.label.LabelQueueItem
import id.dagara.app.data.printer.label.TextLabelEncoder
import id.dagara.app.data.printer.label.labelRupiah
import id.dagara.app.data.printer.label.toContent
import id.dagara.app.domain.pricing.LabelPrice
import id.dagara.app.domain.pricing.LabelPriceCalculator

/** Harga di label dan di daftar, atau `null` bila harga terbarunya tidak diketahui. */
internal fun LabelProduct.labelPrice(store: LabelStore): LabelPrice? =
    retail?.let { LabelPriceCalculator.calculate(it.normal, it.effective, store.tax) }

internal fun LabelProduct.toQueueItem(store: LabelStore, withPrice: Boolean, copies: Int): LabelQueueItem {
    val price = if (withPrice) labelPrice(store) else null
    return LabelQueueItem(id, name, sku, unitName, price?.amount, price?.originalAmount, price?.taxNote, copies = copies)
}

internal fun LabelQueue.toSheetItems(): List<LabelItem> = items.map { LabelItem(it.productId, it.toContent(storeName), it.copies) }

// region Barcode

internal enum class BarcodeProblem { TOO_LONG, UNSUPPORTED }

internal data class BarcodeIssue(val productId: String, val productName: String, val sku: String, val problem: BarcodeProblem)

internal fun barcodeProblem(sku: String, paper: LabelPaper, asImage: Boolean): BarcodeProblem? {
    val barcode = LabelBarcode.of(sku) ?: return BarcodeProblem.UNSUPPORTED
    val fits = if (asImage) paper.moduleFor(barcode) != null else TextLabelEncoder.fits(sku, paper)
    return BarcodeProblem.TOO_LONG.takeUnless { fits }
}

/** Produk yang barcode-nya tidak akan terbaca, hanya dari label yang belum terkirim. */
internal fun LabelQueue.barcodeIssues(paper: LabelPaper, asImage: Boolean): List<BarcodeIssue> =
    sentCopies().filter { (item, printed) -> item.withBarcode && printed < item.copies }.mapNotNull { (item, _) ->
        barcodeProblem(item.sku, paper, asImage)?.let { BarcodeIssue(item.productId, item.productName, item.sku, it) }
    }

// endregion

// region Perubahan data

/** Satu produk yang datanya berubah. [printedCopies] = label dengan data lama yang sudah terkirim ke printer. */
internal data class LabelChange(
    val productId: String,
    val productName: String,
    val lines: List<String>,
    val printedCopies: Int = 0,
    val unprintedCopies: Int = 0,
    val isGone: Boolean = false,
    /** Harga, diskon, atau pajaknya berubah, bukan hanya nama atau SKU. */
    val isPriceChanged: Boolean = false,
)

/** [taxLine] ditulis sekali karena pajak berlaku untuk semua produk. */
internal data class LabelChanges(val taxLine: String? = null, val products: List<LabelChange> = emptyList()) {
    val isEmpty: Boolean get() = taxLine == null && products.isEmpty()
}

/** Antrean yang sisanya memakai data terbaru, dan apa saja yang berbeda dari data sebelumnya. */
internal data class LabelRefresh(val queue: LabelQueue, val changes: LabelChanges)

/**
 * Sisa label memakai data [fresh] mulai label ke-[from]; produk yang sudah tidak ada dilewati. Label yang sudah
 * terkirim tetap tercatat dengan data lamanya, supaya produknya bisa disebutkan.
 */
internal fun LabelQueue.refreshed(fresh: LabelFresh, from: Int = sent + 1): LabelRefresh {
    fun latest(item: LabelQueueItem): LabelQueueItem? {
        val product = fresh.products[item.productId] ?: return null
        val new = product.toQueueItem(fresh.store, withPrice = item.amount != null, copies = item.copies)
        // "Cetak tanpa barcode" dipilih untuk SKU ini; SKU baru diperiksa lagi.
        return if (new.sku == item.sku) new.copy(withBarcode = item.withBarcode) else new
    }
    val queue = copy(storeName = fresh.store.name, sent = (from - 1).coerceIn(0, total)).mapUnsent(::latest)
    val taxNotes = items.mapNotNull { item -> latest(item)?.let { item.taxNote to it.taxNote } }.filter { (old, new) -> old != new }
    val changes = sentCopies().groupBy { (item, _) -> item.productId }.mapNotNull { (_, entries) ->
        changeOf(entries, latest(entries.last().first))
    }
    return LabelRefresh(
        queue = queue,
        changes = LabelChanges(
            taxLine = taxNotes.firstOrNull()?.let { (old, new) -> "Pajak: ${old ?: "tidak dipakai"} → ${new ?: "tidak dipakai"}" },
            // Yang sudah telanjur tercetak paling perlu diketahui.
            products = changes.sortedByDescending { it.printedCopies > 0 },
        ),
    )
}

private fun changeOf(entries: List<Pair<LabelQueueItem, Int>>, latest: LabelQueueItem?): LabelChange? {
    val last = entries.last().first
    val unprinted = entries.sumOf { (item, printed) -> item.copies - printed }
    if (latest == null) {
        if (unprinted == 0) return null
        return LabelChange(last.productId, last.productName, emptyList(), unprintedCopies = unprinted, isGone = true)
    }
    val outdated = entries.filter { (item, printed) -> printed > 0 && !item.hasSameText(latest) }
    val lines = (outdated.map { it.first } + last).distinctBy { it.copy(copies = 1) }.flatMap { differences(it, latest) }.distinct()
    if (lines.isEmpty() && outdated.isEmpty()) return null
    return LabelChange(
        productId = last.productId,
        productName = latest.productName,
        lines = lines,
        printedCopies = outdated.sumOf { it.second },
        unprintedCopies = unprinted,
        isPriceChanged = (outdated.map { it.first } + last).any { it.priceKey() != latest.priceKey() },
    )
}

private fun LabelQueueItem.priceKey() = Triple(amount, originalAmount, taxNote)

private fun LabelQueueItem.hasSameText(other: LabelQueueItem): Boolean =
    copy(copies = 1, withBarcode = true) == other.copy(copies = 1, withBarcode = true)

private fun differences(old: LabelQueueItem, new: LabelQueueItem): List<String> = buildList {
    if (old.amount != new.amount || old.originalAmount != new.originalAmount) add("Harga: ${priceText(old)} → ${priceText(new)}")
    if (old.sku != new.sku) add("SKU: ${old.sku} → ${new.sku}")
    if (old.productName != new.productName) add("Nama: ${old.productName} → ${new.productName}")
    if (old.unitName != new.unitName) add("Satuan: ${old.unitName} → ${new.unitName}")
}

private fun priceText(item: LabelQueueItem): String =
    labelRupiah(item.amount ?: 0) + item.originalAmount?.let { " (sebelum diskon ${labelRupiah(it)})" }.orEmpty()

// endregion
