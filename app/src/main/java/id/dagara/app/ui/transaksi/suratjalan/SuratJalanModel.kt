package id.dagara.app.ui.transaksi.suratjalan

import id.dagara.app.data.local.document.DocumentSessionStore
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.printer.DeliveryOrderFormatter
import id.dagara.app.ui.transaksi.detail.ReceiptDocumentStatus
import id.dagara.app.ui.transaksi.detail.formatReceiptTimestamp
import id.dagara.app.ui.transaksi.detail.resolveReceiptDocumentStatus
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private val SJ_ID_LOCALE = Locale.forLanguageTag("id-ID")
private val SJ_QTY_FMT = DecimalFormat("0.####", DecimalFormatSymbols(SJ_ID_LOCALE))

const val SURAT_JALAN_EMPTY_LABEL = "Belum diisi"
const val SURAT_JALAN_MISSING_ADDRESS_MESSAGE = "Isi alamat kirim dulu, atau pilih Ambil sendiri."
const val SURAT_JALAN_SELF_PICKUP_SUBTITLE = "Tanpa alamat, sopir, dan ongkos kirim"
const val SURAT_JALAN_FEE_HELPER = "Hanya dicatat di surat jalan, tidak menambah total struk."
const val SURAT_JALAN_FOOTER_NOTE = "Barang diterima dalam kondisi baik dan lengkap."
const val SURAT_JALAN_VOIDED_REASON = "Struk ini sudah dibatalkan, sehingga surat jalan tidak dapat dicetak atau dikirim."
const val SURAT_JALAN_REFUNDED_REASON = "Struk ini sudah direfund, sehingga surat jalan tidak dapat dicetak atau dikirim."

/**
 * Draf isian Surat Jalan per struk. Disimpan di [DocumentSessionStore] (terikat tenant)
 * agar bertahan saat pindah tab atau layar diputar, dan otomatis bersih saat pindah usaha / keluar.
 */
data class SuratJalanDraft(
    val recipientName: String = "",
    val recipientPhone: String = "",
    val address: String = "",
    val selectedFleet: String = "",
    val driverName: String = "",
    val vehiclePlate: String = "",
    /**
     * Disimpan hanya untuk input formulir Ongkos kirim (angka mentah tanpa titik/Rp).
     * Tidak pernah dimasukkan ke [SuratJalanData], pratinjau, PDF, thermal, atau WhatsApp.
     */
    val deliveryFeeInput: String = "",
    val instructions: String = "",
    val checkedItemIndices: Set<Int> = emptySet(),
) {
    val isSelfPickup: Boolean
        get() = selectedFleet.trim().equals(DocumentBusinessProfile.SELF_PICKUP_LABEL, ignoreCase = true)

    val canPrint: Boolean
        get() = isSelfPickup || address.trim().isNotEmpty()

    companion object {
        fun draftKey(transactionId: String): String = "suratjalan:${transactionId.trim()}"

        fun loadOrCreate(
            tenantId: String?,
            tx: CashTransactionDetail,
            profile: DocumentBusinessProfile,
            customerPhone: String? = null,
        ): SuratJalanDraft {
            val existing = DocumentSessionStore.getDraft<SuratJalanDraft>(tenantId, draftKey(tx.id))
            if (existing != null) {
                return if (customerPhone != null && existing.recipientPhone.isBlank()) {
                    existing.copy(recipientPhone = customerPhone.trim())
                } else {
                    existing
                }
            }
            return fromTransaction(tx, profile, customerPhone)
        }

        fun save(tenantId: String?, transactionId: String, draft: SuratJalanDraft) {
            DocumentSessionStore.putDraft(tenantId, draftKey(transactionId), draft)
        }

        fun fromTransaction(
            tx: CashTransactionDetail,
            profile: DocumentBusinessProfile,
            customerPhone: String? = null,
        ): SuratJalanDraft {
            val fleetOptions = profile.effectiveFleetOptions()
            val parsed = DeliveryOrderFormatter.parseDeliveryInfo(tx.notes)
            val customerNameClean = tx.customerName?.trim().orEmpty()
            val isWalkIn = customerNameClean.isEmpty() || customerNameClean.equals("Pelanggan umum", ignoreCase = true)
            val defaultRecipient = if (isWalkIn) "" else customerNameClean
            val defaultPhone = parsed.recipientPhone?.trim()?.takeIf(String::isNotEmpty)
                ?: customerPhone?.trim().orEmpty()
            val rawFeeDigits = parsed.deliveryFeeText?.filter(Char::isDigit).orEmpty()

            val parsedFleetAndDriver = resolveParsedFleetAndDriver(parsed.courier, fleetOptions)
            val cleanInstructions = parsed.specialInstructions?.trim()?.takeIf(String::isNotEmpty)
                ?: tx.notes
                    ?.replace(Regex("""\[PENGIRIMAN\].*"""), "")
                    ?.trim()
                    .orEmpty()

            return SuratJalanDraft(
                recipientName = defaultRecipient,
                recipientPhone = defaultPhone,
                address = parsed.address?.trim().orEmpty(),
                selectedFleet = parsedFleetAndDriver.first,
                driverName = parsedFleetAndDriver.second,
                vehiclePlate = normalizePlateInput(parsed.vehiclePlate.orEmpty()),
                deliveryFeeInput = rawFeeDigits,
                instructions = cleanInstructions,
                checkedItemIndices = emptySet(),
            )
        }

        private fun resolveParsedFleetAndDriver(
            rawCourier: String?,
            fleetOptions: List<String>,
        ): Pair<String, String> {
            val clean = rawCourier?.trim().orEmpty()
            val defaultFleet = fleetOptions.firstOrNull() ?: DocumentBusinessProfile.SELF_PICKUP_LABEL
            if (clean.isEmpty()) return defaultFleet to ""

            if (clean.equals(DocumentBusinessProfile.SELF_PICKUP_LABEL, ignoreCase = true)) {
                return DocumentBusinessProfile.SELF_PICKUP_LABEL to ""
            }
            val matchedFleet = fleetOptions.firstOrNull { opt ->
                clean.contains(opt, ignoreCase = true)
            }
            if (matchedFleet != null) {
                val remainder = clean
                    .replace(Regex(Regex.escape(matchedFleet), RegexOption.IGNORE_CASE), "")
                    .trim(' ', '·', '-', '(', ')')
                return matchedFleet to remainder
            }
            val parts = clean.split("·").map(String::trim).filter(String::isNotEmpty)
            return if (parts.size >= 2) {
                parts.first() to parts.drop(1).joinToString(" · ")
            } else {
                defaultFleet to clean
            }
        }
    }
}

data class SuratJalanLineItem(
    val number: Int,
    val name: String,
    val note: String?,
    val quantity: BigDecimal,
    val qtyText: String,
    val unitText: String,
)

/**
 * Data dokumen Surat Jalan murni untuk Pratinjau, PDF A5, Thermal (58/80 mm), dan WhatsApp.
 * Sengaja TIDAK memuat harga satuan, subtotal, total rupiah, modal (HPP), maupun laba.
 * [deliveryFeeText] hanya terisi bila bukan Ambil sendiri dan ongkos kirim > 0.
 */
data class SuratJalanData(
    val storeName: String,
    val branchLabel: String?,
    val suratJalanNumber: String,
    val invoiceNumber: String,
    val issuedAtText: String,
    val cashierName: String,
    val recipientName: String,
    val recipientPhone: String,
    val address: String,
    val isSelfPickup: Boolean,
    val fleetLabel: String,
    val driverName: String,
    val vehiclePlate: String,
    val deliveryFeeText: String? = null,
    val instructions: String?,
    val items: List<SuratJalanLineItem>,
    val totalMuatanText: String,
    val checkedItemIndices: Set<Int>,
    val status: ReceiptDocumentStatus,
    val blockedReason: String?,
) {
    val isBlocked: Boolean get() = blockedReason != null

    val hasAddressForPrint: Boolean
        get() = isSelfPickup || address.isNotBlank()

    val displayRecipientName: String get() = recipientName.ifBlank { SURAT_JALAN_EMPTY_LABEL }
    val isRecipientEmpty: Boolean get() = recipientName.isBlank()

    val displayRecipientPhone: String get() = recipientPhone.ifBlank { SURAT_JALAN_EMPTY_LABEL }
    val isRecipientPhoneEmpty: Boolean get() = recipientPhone.isBlank()

    val displayAddress: String get() = address.ifBlank { SURAT_JALAN_EMPTY_LABEL }
    val isAddressEmpty: Boolean get() = address.isBlank()

    val displayDriverName: String get() = driverName.ifBlank { SURAT_JALAN_EMPTY_LABEL }
    val isDriverEmpty: Boolean get() = driverName.isBlank()

    val displayVehiclePlate: String get() = vehiclePlate.ifBlank { SURAT_JALAN_EMPTY_LABEL }
    val isVehiclePlateEmpty: Boolean get() = vehiclePlate.isBlank()

    val driverSignatureName: String get() = if (isSelfPickup) "" else driverName.trim()
    val recipientSignatureName: String get() = recipientName.trim()
}

fun buildSuratJalanData(
    tx: CashTransactionDetail,
    profile: DocumentBusinessProfile,
    draft: SuratJalanDraft,
): SuratJalanData {
    val status = resolveReceiptDocumentStatus(tx)
    val blockedReason = when (status) {
        ReceiptDocumentStatus.DIBATALKAN -> SURAT_JALAN_VOIDED_REASON
        ReceiptDocumentStatus.DIREFUND -> SURAT_JALAN_REFUNDED_REASON
        else -> null
    }
    val receiptNo = tx.receiptNumber()
    val isSelfPickup = draft.isSelfPickup
    val fleetLabel = draft.selectedFleet.trim().ifBlank {
        profile.effectiveFleetOptions().firstOrNull() ?: DocumentBusinessProfile.SELF_PICKUP_LABEL
    }

    val lines = tx.items.mapIndexed { idx, item ->
        SuratJalanLineItem(
            number = idx + 1,
            name = item.productName.trim().ifBlank { "Barang" },
            note = item.note?.trim()?.takeIf(String::isNotEmpty),
            quantity = item.quantity,
            qtyText = formatSuratJalanQty(item.quantity),
            unitText = item.unitName?.trim()?.takeIf(String::isNotEmpty) ?: "unit",
        )
    }

    val checkedValid = draft.checkedItemIndices.filter { it in lines.indices }.toSet()
    val deliveryFeeLong = draft.deliveryFeeInput.filter(Char::isDigit).toLongOrNull() ?: 0L
    val deliveryFeeText = if (!isSelfPickup && deliveryFeeLong > 0L) {
        "Rp ${formatFeeDigitsForDisplay(deliveryFeeLong.toString())}"
    } else {
        null
    }

    return SuratJalanData(
        storeName = profile.cleanStoreName,
        branchLabel = profile.cleanBranchLabel,
        suratJalanNumber = "SJ-$receiptNo",
        invoiceNumber = receiptNo,
        issuedAtText = formatReceiptTimestamp(tx.createdAt),
        cashierName = tx.cashierName?.trim()?.takeIf(String::isNotEmpty) ?: "Kasir",
        recipientName = draft.recipientName.trim(),
        recipientPhone = draft.recipientPhone.trim(),
        // Ambil sendiri selalu menghapus alamat, sopir, nomor polisi, dan ongkos kirim walau sempat diisi.
        address = if (isSelfPickup) "" else draft.address.trim(),
        isSelfPickup = isSelfPickup,
        fleetLabel = fleetLabel,
        driverName = if (isSelfPickup) "" else draft.driverName.trim(),
        vehiclePlate = if (isSelfPickup) "" else normalizePlateInput(draft.vehiclePlate),
        deliveryFeeText = deliveryFeeText,
        instructions = draft.instructions.trim().takeIf(String::isNotEmpty),
        items = lines,
        totalMuatanText = formatTotalMuatan(lines),
        checkedItemIndices = checkedValid,
        status = status,
        blockedReason = blockedReason,
    )
}

/**
 * Format jumlah barang termasuk pecahan (mis. `2,5`, `0,75`, `10`) memakai koma desimal Indonesia.
 */
fun formatSuratJalanQty(qty: BigDecimal): String = SJ_QTY_FMT.format(qty)

/**
 * Menghitung ringkasan Total muatan TANPA menjumlahkan satuan yang berbeda menjadi satu angka.
 * - Satuan sama: `2 macam · 7,5 m³`
 * - Satuan berbeda: `3 macam · 2 zak, 2,5 m³, 1 btg`
 */
fun formatTotalMuatan(items: List<SuratJalanLineItem>): String {
    if (items.isEmpty()) return "0 macam"
    val grouped = linkedMapOf<String, Pair<String, BigDecimal>>()
    for (item in items) {
        val displayUnit = item.unitText.trim().ifBlank { "unit" }
        val key = displayUnit.lowercase(SJ_ID_LOCALE)
        val prev = grouped[key]
        if (prev == null) {
            grouped[key] = displayUnit to item.quantity
        } else {
            grouped[key] = prev.first to prev.second.add(item.quantity)
        }
    }
    val breakdown = grouped.values.joinToString(", ") { (unit, sum) ->
        "${formatSuratJalanQty(sum)} $unit"
    }
    return "${items.size} macam · $breakdown"
}

/**
 * Menambahkan instruksi cepat pada baris baru bila belum ada di dalam teks instruksi.
 */
fun appendInstructionLineIfAbsent(current: String, preset: String): String {
    val cleanPreset = preset.trim()
    if (cleanPreset.isEmpty()) return current
    if (hasInstructionPreset(current, cleanPreset)) return current
    val trimmedEnd = current.trimEnd()
    return if (trimmedEnd.isEmpty()) cleanPreset else "$trimmedEnd\n$cleanPreset"
}

fun hasInstructionPreset(current: String, preset: String): Boolean {
    val cleanPreset = preset.trim()
    if (cleanPreset.isEmpty()) return false
    return current.contains(cleanPreset, ignoreCase = true)
}

fun normalizePlateInput(raw: String): String =
    raw.trim().uppercase(Locale.US).replace(Regex("\\s+"), " ")

fun formatFeeDigitsForDisplay(rawDigits: String): String {
    val digits = rawDigits.filter(Char::isDigit).trimStart('0')
    if (digits.isEmpty()) return ""
    val value = digits.toLongOrNull() ?: return digits
    return DecimalFormat("#,###", DecimalFormatSymbols(SJ_ID_LOCALE)).format(value)
}

fun formatCheckedLoadingLabel(checkedCount: Int, totalCount: Int): String =
    if (checkedCount > 0) "$checkedCount dari $totalCount dicek" else "Centang saat dimuat"
