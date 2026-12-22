package id.dagara.app.ui.transaksi.suratjalan

import id.dagara.app.data.printer.EscPosBuilder

/**
 * Menghasilkan teks pesan WhatsApp Surat Jalan sesuai SPESIFIKASI.md poin 21.
 * TANPA harga barang, total struk, modal, atau laba.
 * Baris "Ongkos kirim Rp …" hanya ditampilkan bila diisi (> 0) dan bukan Ambil sendiri.
 */
fun buildSuratJalanWhatsAppText(data: SuratJalanData): String {
    require(!data.isBlocked) { data.blockedReason ?: "Surat jalan tidak dapat dikirim." }
    return buildString {
        appendLine("*Surat jalan ${data.suratJalanNumber}*")
        if (data.storeName.isNotBlank()) {
            appendLine(data.storeName)
        }
        data.branchLabel?.let { appendLine(it) }
        appendLine()

        val phonePart = data.recipientPhone.takeIf(String::isNotBlank)?.let { " ($it)" }.orEmpty()
        appendLine("Penerima: ${data.displayRecipientName}$phonePart")

        if (data.isSelfPickup) {
            appendLine("Diambil sendiri oleh pelanggan")
        } else {
            appendLine("Alamat: ${data.displayAddress}")
            val armadaParts = buildList {
                add(data.fleetLabel)
                if (data.driverName.isNotBlank()) add("Sopir ${data.driverName}")
                if (data.vehiclePlate.isNotBlank()) add(data.vehiclePlate)
            }
            appendLine("Armada: ${armadaParts.joinToString(" · ")}")
            data.deliveryFeeText?.let { fee ->
                appendLine("Ongkos kirim $fee")
            }
        }

        appendLine()
        data.items.forEach { item ->
            appendLine("${item.number}. ${item.name} · ${item.qtyText} ${item.unitText}")
            item.note?.let { appendLine("   Cat: $it") }
        }
        appendLine("Total muatan ${data.totalMuatanText}")

        data.instructions?.let { ins ->
            appendLine()
            appendLine(if (data.isSelfPickup) "Catatan:" else "Catatan untuk sopir:")
            appendLine(ins)
        }
    }.trimEnd()
}

/**
 * Menghasilkan byte ESC/POS Surat Jalan untuk printer thermal 58 mm (32 kolom) atau 80 mm (48 kolom).
 * Memakai ulang [EscPosBuilder] dari mekanisme printer yang sudah ada.
 * TANPA harga barang, total struk, modal, atau laba.
 * Baris "Ongkos kirim Rp …" hanya ditampilkan bila diisi (> 0) dan bukan Ambil sendiri.
 */
fun buildSuratJalanThermalBytes(
    data: SuratJalanData,
    paperSize: String = "58mm",
): ByteArray {
    require(!data.isBlocked) { data.blockedReason ?: "Surat jalan tidak dapat dicetak." }
    require(data.hasAddressForPrint) { SURAT_JALAN_MISSING_ADDRESS_MESSAGE }

    val normalizedPaper = if (paperSize.equals("80mm", ignoreCase = true)) "80mm" else "58mm"
    val builder = EscPosBuilder(normalizedPaper)
    val maxChars = builder.maxCharsPerLine

    builder.reset()
    builder.align(EscPosBuilder.Alignment.CENTER)
    builder.textLine("SURAT JALAN")
    if (data.storeName.isNotBlank()) {
        builder.bold(true)
        wrapThermalText(data.storeName, maxChars).forEach { builder.textLine(it) }
        builder.bold(false)
    }
    data.branchLabel?.let { branch ->
        wrapThermalText(branch, maxChars).forEach { builder.textLine(it) }
    }
    wrapThermalText(data.suratJalanNumber, maxChars).forEach { builder.textLine(it) }
    builder.lineSeparator('=')

    builder.align(EscPosBuilder.Alignment.LEFT)
    builder.twoColumnSafe("Tanggal", sanitizeForCp437(data.issuedAtText), maxChars)
    builder.twoColumnSafe("No. faktur", sanitizeForCp437(data.invoiceNumber), maxChars)
    builder.lineSeparator('-')

    builder.bold(true)
    builder.textLine("TUJUAN PENGIRIMAN")
    builder.bold(false)
    builder.labeledWrapped("Penerima", data.displayRecipientName, maxChars)
    builder.labeledWrapped("Nomor HP", data.displayRecipientPhone, maxChars)
    if (!data.isSelfPickup) {
        builder.labeledWrapped("Alamat", data.displayAddress, maxChars)
    }
    builder.lineSeparator('-')

    builder.bold(true)
    builder.textLine("ARMADA")
    builder.bold(false)
    builder.labeledWrapped("Cara kirim", data.fleetLabel, maxChars)
    if (!data.isSelfPickup) {
        builder.labeledWrapped("Sopir", data.displayDriverName, maxChars)
        builder.labeledWrapped("No. polisi", data.displayVehiclePlate, maxChars)
        data.deliveryFeeText?.let { fee ->
            builder.twoColumnSafe("Ongkos kirim", fee, maxChars)
        }
    }

    data.instructions?.let { ins ->
        builder.lineSeparator('-')
        builder.bold(true)
        builder.textLine(if (data.isSelfPickup) "CATATAN" else "INSTRUKSI UNTUK SOPIR")
        builder.bold(false)
        wrapThermalText(ins, maxChars).forEach { builder.textLine(it) }
    }

    builder.lineSeparator('-')
    builder.bold(true)
    builder.textLine("[ ] QTY  NAMA BARANG")
    builder.bold(false)
    builder.lineSeparator('-')

    data.items.forEachIndexed { idx, item ->
        val mark = if (idx in data.checkedItemIndices) "[x]" else "[ ]"
        val qtyUnit = sanitizeForCp437("${item.qtyText} ${item.unitText}")
        val header = "$mark ${item.number}. ${sanitizeForCp437(item.name)}"
        wrapThermalText(header, maxChars).forEach { builder.textLine(it) }
        builder.textLine("    $qtyUnit")
        item.note?.let { note ->
            wrapThermalText("    Cat: $note", maxChars).forEach { builder.textLine(it) }
        }
    }

    builder.lineSeparator('-')
    builder.bold(true)
    wrapThermalText("Total muatan: ${data.totalMuatanText}", maxChars).forEach { builder.textLine(it) }
    builder.bold(false)
    builder.lineSeparator('-')

    builder.align(EscPosBuilder.Alignment.CENTER)
    if (normalizedPaper == "80mm") {
        builder.threeColumn("Kasir", "Sopir", "Penerima")
        builder.feed(2)
        builder.threeColumn(
            formatSigCell(data.cashierName, 14),
            formatSigCell(data.driverSignatureName, 14),
            formatSigCell(data.recipientSignatureName, 14),
        )
    } else {
        builder.align(EscPosBuilder.Alignment.LEFT)
        builder.twoColumnSafe("Kasir", data.cashierName.ifBlank { "(..........)" }, maxChars)
        builder.feed(1)
        builder.twoColumnSafe("Sopir", data.driverSignatureName.ifBlank { "(..........)" }, maxChars)
        builder.feed(1)
        builder.twoColumnSafe("Penerima", data.recipientSignatureName.ifBlank { "(..........)" }, maxChars)
    }

    builder.feed(1)
    builder.align(EscPosBuilder.Alignment.CENTER)
    wrapThermalText(SURAT_JALAN_FOOTER_NOTE, maxChars).forEach { builder.textLine(it) }
    builder.feed(3)
    builder.cutPaper(fullCut = false)

    return builder.build()
}

private fun formatSigCell(name: String, width: Int): String {
    val clean = sanitizeForCp437(name.trim())
    return if (clean.isEmpty()) "(..........)" else clean.take(width)
}

private fun EscPosBuilder.twoColumnSafe(label: String, value: String, maxChars: Int) {
    val l = sanitizeForCp437(label)
    val r = sanitizeForCp437(value)
    if (l.length + r.length + 1 <= maxChars) {
        twoColumn(l, r)
    } else {
        textLine("$l:")
        wrapThermalText("  $r", maxChars).forEach { textLine(it) }
    }
}

private fun EscPosBuilder.labeledWrapped(label: String, value: String, maxChars: Int) {
    val l = sanitizeForCp437(label)
    val v = sanitizeForCp437(value)
    if (l.length + 2 + v.length <= maxChars && !v.contains('\n')) {
        textLine("$l: $v")
    } else {
        textLine("$l:")
        wrapThermalText("  $v", maxChars).forEach { textLine(it) }
    }
}

internal fun sanitizeForCp437(raw: String): String {
    val sb = StringBuilder(raw.length)
    for (ch in raw) {
        when (ch) {
            '\u00B3' -> sb.append('3') // m³ -> m3 agar tidak jadi '?' di CP437
            '\u00B2' -> sb.append('2') // m² -> m2
            '\u00B7' -> sb.append('-') // · -> -
            '\u2013', '\u2014', '\u2212' -> sb.append('-')
            '\u00D7' -> sb.append('x')
            else -> sb.append(if (ch.code <= 0x7E || ch == '\n') ch else ' ')
        }
    }
    return sb.toString()
}

internal fun wrapThermalText(text: String, maxChars: Int): List<String> {
    val clean = sanitizeForCp437(text)
    val limit = maxChars.coerceAtLeast(8)
    val lines = mutableListOf<String>()
    clean.replace("\r\n", "\n").split('\n').forEach { para ->
        val trimmed = para.trimEnd()
        if (trimmed.isEmpty()) return@forEach
        var remaining = trimmed
        while (remaining.length > limit) {
            val splitAt = remaining.lastIndexOf(' ', limit).takeIf { it > 0 } ?: limit
            lines += remaining.substring(0, splitAt).trimEnd()
            remaining = remaining.substring(splitAt).trimStart()
        }
        if (remaining.isNotEmpty()) lines += remaining
    }
    return lines
}
