package id.dagara.app.data.printer

import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.receiptNumber
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Formatter Surat Jalan / Bukti Pengiriman Barang (Delivery Order)
 * untuk printer thermal Bluetooth / USB (ESC/POS), dokumen resmi PDF (A5/A4),
 * dan format pesan terstruktur WhatsApp.
 *
 * Khusus toko bahan bangunan & ritel material konstruksi, surat jalan
 * memuat daftar fisik barang yang dikirim, alamat proyek/tujuan,
 * identitas armada & supir, serta 3 tanda tangan resmi:
 * 1. Kasir / Toko (Pengirim yang menerbitkan nota)
 * 2. Sopir / Pengemudi (Bagian gudang & armada pengangkut)
 * 3. Penerima Barang / Mandor Proyek di lokasi
 */
object DeliveryOrderFormatter {

    data class DeliveryParsedInfo(
        val isDelivery: Boolean,
        val deliveryFeeText: String?,
        val address: String?,
        val courier: String?,
        val recipientPhone: String? = null,
        val vehiclePlate: String? = null,
        val specialInstructions: String? = null
    )

    data class DeliveryOrderData(
        val recipientName: String = "",
        val recipientPhone: String = "",
        val address: String = "",
        val courier: String = "",
        val vehiclePlate: String = "",
        val deliveryFeeText: String = "",
        val specialInstructions: String = ""
    )

    fun DeliveryParsedInfo.toDeliveryOrderData(customerName: String? = null): DeliveryOrderData {
        return DeliveryOrderData(
            recipientName = customerName?.ifBlank { null } ?: "Pelanggan Umum",
            recipientPhone = this.recipientPhone ?: "",
            address = this.address ?: "",
            courier = this.courier ?: "Armada Toko",
            vehiclePlate = this.vehiclePlate ?: "",
            deliveryFeeText = this.deliveryFeeText ?: "",
            specialInstructions = this.specialInstructions ?: ""
        )
    }

    /**
     * Konversi bilangan rupiah ke teks terbilang bahasa Indonesia.
     */
    fun numberToWordsIndonesian(amount: Long): String {
        if (amount == 0L) return "Nol"
        val units = arrayOf(
            "", "Satu", "Dua", "Tiga", "Empat", "Lima", "Enam", "Tujuh", "Delapan", "Sembilan",
            "Sepuluh", "Sebelas"
        )
        fun convert(n: Long): String {
            return when {
                n < 12L -> units[n.toInt()]
                n < 20L -> "${convert(n - 10L)} Belas"
                n < 100L -> "${units[(n / 10L).toInt()]} Puluh ${convert(n % 10L)}".trim()
                n < 200L -> "Seratus ${convert(n - 100L)}".trim()
                n < 1000L -> "${units[(n / 100L).toInt()]} Ratus ${convert(n % 100L)}".trim()
                n < 2000L -> "Seribu ${convert(n - 1000L)}".trim()
                n < 1000000L -> "${convert(n / 1000L)} Ribu ${convert(n % 1000L)}".trim()
                n < 1000000000L -> "${convert(n / 1000000L)} Juta ${convert(n % 1000000L)}".trim()
                n < 1000000000000L -> "${convert(n / 1000000000L)} Miliar ${convert(n % 1000000000L)}".trim()
                else -> "${convert(n / 1000000000000L)} Triliun ${convert(n % 1000000000000L)}".trim()
            }
        }
        val words = convert(kotlin.math.abs(amount))
        return if (amount < 0) "Minus $words" else words
    }

    fun parseDeliveryInfo(notes: String?): DeliveryParsedInfo {
        if (notes.isNullOrBlank()) {
            return DeliveryParsedInfo(false, null, null, null)
        }

        val hasDeliveryTag = notes.contains("[PENGIRIMAN]", ignoreCase = true)
        if (!hasDeliveryTag) {
            return DeliveryParsedInfo(false, null, null, null)
        }

        var fee: String? = null
        var addr: String? = null
        var cour: String? = null
        var phone: String? = null
        var plate: String? = null
        var instructions: String? = null

        val feeMatch = Regex("""(?:Ongkir|Biaya Kirim):\s*Rp\s*([\d\.,]+)""", RegexOption.IGNORE_CASE).find(notes)
        if (feeMatch != null) {
            fee = "Rp " + feeMatch.groupValues[1]
        }

        val addrMatch = Regex("""Alamat:\s*([^|]+)""", RegexOption.IGNORE_CASE).find(notes)
        if (addrMatch != null) {
            addr = addrMatch.groupValues[1].trim()
        }

        val supirMatch = Regex("""(?:Supir|Sopir|Driver):\s*([^|]+)""", RegexOption.IGNORE_CASE).find(notes)
        val armadaMatch = Regex("""(?:Armada|Kendaraan|Kurir):\s*([^|]+)""", RegexOption.IGNORE_CASE).find(notes)
        cour = when {
            supirMatch != null && armadaMatch != null -> "${supirMatch.groupValues[1].trim()} (${armadaMatch.groupValues[1].trim()})"
            supirMatch != null -> supirMatch.groupValues[1].trim()
            armadaMatch != null -> armadaMatch.groupValues[1].trim()
            else -> null
        }

        val phoneMatch = Regex("""(?:Telp|WA|No HP|Telepon):\s*([^|]+)""", RegexOption.IGNORE_CASE).find(notes)
        if (phoneMatch != null) {
            phone = phoneMatch.groupValues[1].trim()
        }

        val plateMatch = Regex("""(?:Plat|No Polisi|Nopol):\s*([^|]+)""", RegexOption.IGNORE_CASE).find(notes)
        if (plateMatch != null) {
            plate = plateMatch.groupValues[1].trim()
        }

        val instrMatch = Regex("""(?:Catatan|Instruksi):\s*([^|]+)""", RegexOption.IGNORE_CASE).find(notes)
        if (instrMatch != null) {
            instructions = instrMatch.groupValues[1].trim()
        }

        return DeliveryParsedInfo(
            isDelivery = true,
            deliveryFeeText = fee,
            address = addr,
            courier = cour,
            recipientPhone = phone,
            vehiclePlate = plate,
            specialInstructions = instructions
        )
    }

    private fun formatTimestamp(isoDate: String): String {
        return try {
            val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
            val outputFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("id-ID"))
            val date = inputFormat.parse(isoDate.take(19)) ?: Date()
            outputFormat.format(date)
        } catch (_: Exception) {
            isoDate.take(16).replace('T', ' ')
        }
    }

    private fun formatQty(qty: BigDecimal): String {
        return if (qty.stripTrailingZeros().scale() <= 0) {
            qty.setScale(0, RoundingMode.HALF_UP).toPlainString()
        } else {
            qty.stripTrailingZeros().toPlainString()
        }
    }

    /**
     * Menghasilkan byte command ESC/POS untuk dicetak ke printer thermal 58mm / 80mm.
     */
    fun buildDeliveryOrderBytes(
        transaction: CashTransactionDetail,
        storeName: String = "",
        storeAddress: String = "",
        storePhone: String = "",
        paperSize: String = "58mm",
        deliveryData: DeliveryOrderData? = null
    ): ByteArray {
        val builder = EscPosBuilder(paperSize)
        val delivery = deliveryData ?: parseDeliveryInfo(transaction.notes).toDeliveryOrderData(transaction.customerName)

        // 1. Header Surat Jalan
        builder.reset()
        builder.align(EscPosBuilder.Alignment.CENTER)
        if (storeName.isNotBlank()) {
            builder.bold(true)
                .doubleSize(true)
                .textLine(storeName.trim().uppercase())
                .doubleSize(false)
                .bold(false)
        }

        if (storeAddress.isNotBlank()) {
            builder.textLine(storeAddress)
        }
        if (storePhone.isNotBlank()) {
            builder.textLine("Telp: $storePhone")
        }

        builder.lineSeparator('=')
        builder.bold(true)
        builder.textLine("*** SURAT JALAN & PENGIRIMAN ***")
        builder.bold(false)
        builder.lineSeparator('=')

        // 2. Metadata Pengiriman
        builder.align(EscPosBuilder.Alignment.LEFT)
        val receiptNo = transaction.receiptNumber()
        val sjValue = "SJ-$receiptNo"
        if ("No. Surat Jalan".length + sjValue.length + 1 <= builder.maxCharsPerLine) {
            builder.twoColumn("No. Surat Jalan", sjValue)
        } else if ("No. SJ".length + sjValue.length + 1 <= builder.maxCharsPerLine) {
            builder.twoColumn("No. SJ", sjValue)
        } else {
            builder.textLine("No. SJ:")
            builder.textLine("  $sjValue")
        }
        if ("No. Referensi".length + receiptNo.length + 1 <= builder.maxCharsPerLine) {
            builder.twoColumn("No. Referensi", receiptNo)
        } else if ("Ref Nota".length + receiptNo.length + 1 <= builder.maxCharsPerLine) {
            builder.twoColumn("Ref Nota", receiptNo)
        } else {
            builder.textLine("Ref Nota:")
            builder.textLine("  $receiptNo")
        }
        builder.twoColumn("Tanggal", formatTimestamp(transaction.createdAt))
        val recipientDisplay = delivery.recipientName.ifBlank { transaction.customerName ?: "Pelanggan Umum" }
        builder.twoColumn("Penerima", recipientDisplay)
        if (delivery.recipientPhone.isNotBlank()) {
            builder.twoColumn("Telp/WA", delivery.recipientPhone)
        }

        val targetAddress = delivery.address.ifBlank { "Diambil di Toko / Alamat Tidak Tercatat" }
        builder.textLine("Tujuan: $targetAddress")

        val courierDisplay = buildString {
            append(delivery.courier.ifBlank { "Supir / Armada Toko" })
            if (delivery.vehiclePlate.isNotBlank()) {
                append(" (${delivery.vehiclePlate})")
            }
        }
        builder.twoColumn("Armada/Supir", courierDisplay)

        builder.lineSeparator('-')

        // 3. Header Tabel Barang (Fokus pemeriksaan fisik barang: Checkbox & Qty)
        builder.bold(true)
        builder.textLine("[ ]  QTY   NAMA BARANG")
        builder.bold(false)
        builder.lineSeparator('-')

        // 4. Daftar Item
        for (item in transaction.items) {
            val qtyStr = formatQty(item.quantity)
            val unitStr = item.unitName?.takeIf { it.isNotBlank() } ?: "pcs"
            val itemLine = "[ ]  ${qtyStr.padStart(3)} $unitStr  ${item.productName}"
            itemLine.chunked(builder.maxCharsPerLine).forEach { line ->
                builder.textLine(line)
            }
            item.note?.trim()?.takeIf { it.isNotBlank() }?.let { note ->
                "     Cat: $note".chunked(builder.maxCharsPerLine).forEach { line ->
                    builder.textLine(line)
                }
            }
        }

        builder.lineSeparator('-')

        // 5. Catatan / Instruksi Pengiriman
        if (delivery.deliveryFeeText.isNotBlank()) {
            builder.twoColumn("Biaya Kirim", delivery.deliveryFeeText)
        }
        val cleanNotes = delivery.specialInstructions.ifBlank {
            transaction.notes?.replace(Regex("""\[PENGIRIMAN\].*"""), "")?.trim().orEmpty()
        }
        if (cleanNotes.isNotBlank()) {
            builder.textLine("Catatan: $cleanNotes")
        }

        builder.feed(1)

        // 6. Kolom Tanda Tangan Fisik (Kasir Toko, Sopir/Gudang, Penerima)
        builder.align(EscPosBuilder.Alignment.CENTER)
        builder.textLine("TANDA TERIMA PENGIRIMAN:")
        builder.feed(1)

        if (paperSize.equals("80mm", ignoreCase = true)) {
            builder.threeColumn("Kasir Toko", "Sopir/Gudang", "Penerima")
            builder.feed(2)
            builder.threeColumn("(............)", "(............)", "(............)")
        } else {
            // 58mm: Vertikal bertingkat
            builder.align(EscPosBuilder.Alignment.LEFT)
            builder.twoColumn("1. Kasir (Toko)", ": (..............)")
            builder.twoColumn("2. Sopir / Gudang", ": (..............)")
            builder.twoColumn("3. Penerima Barang", ": (..............)")
        }

        builder.feed(2)
        builder.align(EscPosBuilder.Alignment.CENTER)
        builder.textLine("Barang telah diterima dalam kondisi baik & cukup.")
        builder.feed(3)
        builder.cutPaper(fullCut = false)

        return builder.build()
    }

    /**
     * Menghasilkan teks surat jalan terstruktur untuk dikirimkan ke WhatsApp Supir atau Pelanggan.
     */
    fun buildDeliveryOrderWhatsAppText(
        transaction: CashTransactionDetail,
        storeName: String = "",
        deliveryData: DeliveryOrderData? = null
    ): String {
        val delivery = deliveryData ?: parseDeliveryInfo(transaction.notes).toDeliveryOrderData(transaction.customerName)
        val customerName = delivery.recipientName.ifBlank { transaction.customerName ?: "Pelanggan Umum" }
        val address = delivery.address.ifBlank { "-" }
        val courier = delivery.courier.ifBlank { "Armada Toko" }
        val plate = delivery.vehiclePlate.ifBlank { "" }
        val phone = delivery.recipientPhone.ifBlank { "-" }

        val sb = StringBuilder()
        val waTitle = if (storeName.isNotBlank()) "${storeName.trim()} - SURAT JALAN / BUKTI KIRIM" else "SURAT JALAN / BUKTI KIRIM"
        sb.appendLine("*$waTitle*")
        sb.appendLine("No. Surat Jalan : SJ-${transaction.receiptNumber()}")
        sb.appendLine("No. Ref Nota    : ${transaction.receiptNumber()}")
        sb.appendLine("Tanggal         : ${formatTimestamp(transaction.createdAt)}")
        sb.appendLine("Pelanggan       : $customerName")
        if (phone != "-") {
            sb.appendLine("No. Telepon     : $phone")
        }
        sb.appendLine("Alamat Kirim    : $address")
        val courierText = if (plate.isNotBlank()) "$courier ($plate)" else courier
        sb.appendLine("Supir / Armada  : $courierText")
        sb.appendLine("--------------------------------")
        sb.appendLine("*DAFTAR BARANG YANG DIKIRIM:*")

        transaction.items.forEachIndexed { index, item ->
            val qty = formatQty(item.quantity)
            val unit = item.unitName?.takeIf { it.isNotBlank() } ?: "pcs"
            sb.appendLine("${index + 1}. [ ] $qty $unit - ${item.productName}")
            item.note?.trim()?.takeIf { it.isNotBlank() }?.let { note ->
                sb.appendLine("   Catatan: $note")
            }
        }

        sb.appendLine("--------------------------------")
        if (delivery.deliveryFeeText.isNotBlank()) {
            sb.appendLine("Biaya Ongkir    : ${delivery.deliveryFeeText}")
        }
        val cleanNotes = delivery.specialInstructions.ifBlank {
            transaction.notes?.replace(Regex("""\[PENGIRIMAN\].*"""), "")?.trim().orEmpty()
        }
        if (cleanNotes.isNotBlank()) {
            sb.appendLine("Catatan Khusus  : $cleanNotes")
        }
        sb.appendLine("--------------------------------")
        sb.appendLine("Mohon periksa barang saat tiba. Bukti serah terima fisik ditandatangani saat barang diterima.")

        return sb.toString().trimEnd()
    }
}
