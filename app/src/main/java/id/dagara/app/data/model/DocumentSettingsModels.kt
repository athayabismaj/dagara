package id.dagara.app.data.model

import id.dagara.app.data.remote.dto.ReceiptBankAccountDto
import kotlinx.serialization.Serializable

@Serializable
data class DocumentSettings(
    val invoiceTerms: List<String> = emptyList(),
    val invoiceFooter: String? = null,
    val fleetOptions: List<String> = emptyList(),
    val driverInstructions: List<String> = emptyList(),
    val updatedAt: String? = null,
)

/**
 * Profil usaha gabungan untuk dokumen (struk WhatsApp, faktur A5, surat jalan, dan pesan tagihan piutang).
 * Kosong = bagian terkait tidak ditampilkan sesuai SPESIFIKASI.md poin 22.
 */
data class DocumentBusinessProfile(
    val storeName: String = "",
    val branchLabel: String? = null,
    val address: String? = null,
    val phone: String? = null,
    val bankAccounts: List<ReceiptBankAccountDto> = emptyList(),
    val invoiceTerms: List<String> = emptyList(),
    val invoiceFooter: String? = null,
    val fleetOptions: List<String> = emptyList(),
    val driverInstructions: List<String> = emptyList(),
) {
    val cleanStoreName: String get() = storeName.trim()
    val cleanBranchLabel: String? get() = branchLabel?.trim()?.takeIf(String::isNotEmpty)
    val cleanAddress: String? get() = address?.trim()?.takeIf(String::isNotEmpty)
    val cleanPhone: String? get() = phone?.trim()?.takeIf(String::isNotEmpty)
    val cleanInvoiceFooter: String? get() = invoiceFooter?.trim()?.takeIf(String::isNotEmpty)
    val cleanInvoiceTerms: List<String> get() = invoiceTerms.map(String::trim).filter(String::isNotEmpty)

    /**
     * Pilihan armada efektif untuk surat jalan.
     * Bila kosong di pengaturan, memakai bawaan sesuai SPESIFIKASI.md poin 22.
     * "Ambil sendiri" selalu berada di urutan terakhir.
     */
    fun effectiveFleetOptions(): List<String> {
        val custom = fleetOptions
            .map(String::trim)
            .filter { it.isNotEmpty() && !it.equals(SELF_PICKUP_LABEL, ignoreCase = true) }
        val base = if (custom.isNotEmpty()) custom else DEFAULT_FLEET_OPTIONS
        return base + SELF_PICKUP_LABEL
    }

    /**
     * Pilihan instruksi cepat sopir efektif.
     * Bila kosong di pengaturan, memakai bawaan sesuai SPESIFIKASI.md poin 22.
     */
    fun effectiveDriverInstructions(): List<String> {
        val custom = driverInstructions.map(String::trim).filter(String::isNotEmpty)
        return if (custom.isNotEmpty()) custom else DEFAULT_DRIVER_INSTRUCTIONS
    }

    companion object {
        const val SELF_PICKUP_LABEL = "Ambil sendiri"

        val DEFAULT_FLEET_OPTIONS: List<String> = listOf(
            "Kurir toko",
            "Ojek online",
            "Ekspedisi",
        )

        val DEFAULT_DRIVER_INSTRUCTIONS: List<String> = listOf(
            "Hubungi sebelum tiba",
            "Barang mudah pecah",
            "Titip ke satpam bila tidak ada orang",
        )
    }
}

sealed interface DocumentValidationResult {
    data class Valid(val settings: DocumentSettings) : DocumentValidationResult
    data class Invalid(
        val field: DocumentField,
        val message: String,
        val index: Int? = null,
    ) : DocumentValidationResult
}

enum class DocumentField {
    BRANCH_LABEL,
    INVOICE_TERMS,
    INVOICE_FOOTER,
    FLEET_OPTIONS,
    DRIVER_INSTRUCTIONS,
}

object DocumentSettingsValidator {
    const val MAX_INVOICE_TERMS = 6
    const val MAX_INVOICE_TERM_LENGTH = 200
    const val MAX_INVOICE_FOOTER_LENGTH = 200
    const val MAX_FLEET_OPTIONS = 8
    const val MAX_FLEET_OPTION_LENGTH = 40
    const val MAX_DRIVER_INSTRUCTIONS = 8
    const val MAX_DRIVER_INSTRUCTION_LENGTH = 80
    const val MAX_BRANCH_LABEL_LENGTH = 60

    fun codePointLength(value: String): Int = value.codePointCount(0, value.length)

    fun containsForbiddenControlChar(value: String): Boolean {
        var i = 0
        while (i < value.length) {
            val cp = value.codePointAt(i)
            val type = Character.getType(cp)
            if (cp == '\n'.code ||
                cp == '\r'.code ||
                cp == '\t'.code ||
                Character.isISOControl(cp) ||
                type == Character.LINE_SEPARATOR.toInt() ||
                type == Character.PARAGRAPH_SEPARATOR.toInt()
            ) {
                return true
            }
            i += Character.charCount(cp)
        }
        return false
    }

    fun validateBranchLabel(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (containsForbiddenControlChar(trimmed)) {
            return "Label cabang tidak boleh berisi baris baru atau karakter kontrol."
        }
        if (codePointLength(trimmed) > MAX_BRANCH_LABEL_LENGTH) {
            return "Label cabang maksimal $MAX_BRANCH_LABEL_LENGTH karakter."
        }
        return null
    }

    fun validate(settings: DocumentSettings): DocumentValidationResult {
        validateList(
            field = DocumentField.INVOICE_TERMS,
            label = "Ketentuan faktur",
            items = settings.invoiceTerms,
            maxItems = MAX_INVOICE_TERMS,
            maxLength = MAX_INVOICE_TERM_LENGTH,
        )?.let { return it }

        val cleanFooter = settings.invoiceFooter?.trim()?.takeIf(String::isNotEmpty)
        if (cleanFooter != null) {
            if (containsForbiddenControlChar(cleanFooter)) {
                return DocumentValidationResult.Invalid(
                    DocumentField.INVOICE_FOOTER,
                    "Catatan kaki faktur tidak boleh berisi baris baru atau karakter kontrol.",
                )
            }
            if (codePointLength(cleanFooter) > MAX_INVOICE_FOOTER_LENGTH) {
                return DocumentValidationResult.Invalid(
                    DocumentField.INVOICE_FOOTER,
                    "Catatan kaki faktur maksimal $MAX_INVOICE_FOOTER_LENGTH karakter.",
                )
            }
        }

        validateList(
            field = DocumentField.FLEET_OPTIONS,
            label = "Pilihan armada",
            items = settings.fleetOptions,
            maxItems = MAX_FLEET_OPTIONS,
            maxLength = MAX_FLEET_OPTION_LENGTH,
        )?.let { return it }

        validateList(
            field = DocumentField.DRIVER_INSTRUCTIONS,
            label = "Instruksi cepat sopir",
            items = settings.driverInstructions,
            maxItems = MAX_DRIVER_INSTRUCTIONS,
            maxLength = MAX_DRIVER_INSTRUCTION_LENGTH,
        )?.let { return it }

        return DocumentValidationResult.Valid(
            DocumentSettings(
                invoiceTerms = settings.invoiceTerms.map(String::trim),
                invoiceFooter = cleanFooter,
                fleetOptions = settings.fleetOptions.map(String::trim),
                driverInstructions = settings.driverInstructions.map(String::trim),
                updatedAt = settings.updatedAt,
            )
        )
    }

    private fun validateList(
        field: DocumentField,
        label: String,
        items: List<String>,
        maxItems: Int,
        maxLength: Int,
    ): DocumentValidationResult.Invalid? {
        if (items.size > maxItems) {
            return DocumentValidationResult.Invalid(field, "$label maksimal $maxItems butir.")
        }
        val seen = mutableSetOf<String>()
        items.forEachIndexed { idx, raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                return DocumentValidationResult.Invalid(field, "$label butir ${idx + 1} tidak boleh kosong.", index = idx)
            }
            if (containsForbiddenControlChar(trimmed)) {
                return DocumentValidationResult.Invalid(
                    field,
                    "$label butir ${idx + 1} tidak boleh berisi baris baru atau karakter kontrol.",
                    index = idx,
                )
            }
            if (codePointLength(trimmed) > maxLength) {
                return DocumentValidationResult.Invalid(
                    field,
                    "$label butir ${idx + 1} maksimal $maxLength karakter.",
                    index = idx,
                )
            }
            val folded = trimmed.lowercase()
            if (!seen.add(folded)) {
                return DocumentValidationResult.Invalid(field, "$label butir ${idx + 1} tidak boleh ganda.", index = idx)
            }
        }
        return null
    }
}
