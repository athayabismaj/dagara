package id.dagara.app.data.model

/**
 * Referensi pembayaran di struk pembeli. Server hanya punya satu kolom, jadi rekening toko yang dipilih kasir ditulis di
 * depannya: "BCA 7890 · 12345". Tanpa rekening, isinya tetap seperti yang diketik kasir.
 */
data class PaymentReference(val account: String?, val reference: String?) {
    /** Bagian-bagiannya dalam kalimat yang dimengerti pembeli: "ke BCA 7890", "Ref: 12345". */
    val parts: List<String> get() = listOfNotNull(account?.let { "ke $it" }, reference?.let { "Ref: $it" })

    companion object {
        private const val SEPARATOR = " · "
        private const val ACCOUNT_DIGITS = 4
        private val ACCOUNT = Regex("""\p{L}[^\d·]* \d{$ACCOUNT_DIGITS}""")

        fun parse(raw: String?): PaymentReference? {
            val text = raw?.trim()?.takeIf(String::isNotEmpty) ?: return null
            val account = text.substringBefore(SEPARATOR).takeIf(ACCOUNT::matches) ?: return PaymentReference(null, text)
            return PaymentReference(account, text.substringAfter(SEPARATOR, "").takeIf(String::isNotEmpty))
        }

        /** "BCA 7890": nama bank dan empat angka terakhir, cukup untuk membedakan rekening toko. */
        fun accountLabel(bankName: String, accountNumber: String): String {
            val bank = bankName.filterNot { it.isDigit() || it == '·' }.trim().replace(Regex("\\s+"), " ").ifEmpty { "Rekening" }
            return listOf(bank, accountNumber.filter(Char::isDigit).takeLast(ACCOUNT_DIGITS)).filter(String::isNotEmpty).joinToString(" ")
        }

        fun join(account: String, reference: String): String? =
            listOf(account.trim(), reference.trim()).filter(String::isNotEmpty).joinToString(SEPARATOR).takeIf(String::isNotEmpty)

        /** Huruf yang masih boleh diketik supaya gabungannya tidak pernah melewati [limit] server. */
        fun roomFor(account: String, limit: Int): Int = if (account.isBlank()) limit else limit - account.trim().length - SEPARATOR.length
    }
}
