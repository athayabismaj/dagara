package id.dagara.app.ui.auth.components

internal data class OtpCodeEditResult(
    val digits: List<String>,
    val nextFocusIndex: Int,
    val shouldAutoSubmit: Boolean,
)

internal object OtpCodeLogic {
    const val CODE_LENGTH = 6

    fun emptyDigits(): List<String> = List(CODE_LENGTH) { "" }

    fun fromCodeString(raw: String): List<String> {
        val cleaned = raw.filter(Char::isDigit).take(CODE_LENGTH)
        return List(CODE_LENGTH) { index ->
            cleaned.getOrNull(index)?.toString().orEmpty()
        }
    }

    fun toCodeString(digits: List<String>): String =
        digits.take(CODE_LENGTH).joinToString(separator = "")

    fun isComplete(digits: List<String>): Boolean =
        digits.size == CODE_LENGTH && digits.all { it.length == 1 && it[0].isDigit() }

    fun firstEmptyIndex(digits: List<String>): Int {
        val normalized = normalizeDigits(digits)
        val idx = normalized.indexOfFirst { it.isEmpty() }
        return if (idx >= 0) idx else 0
    }

    /**
     * Memproses input pada kotak ke-[index]:
     * - Kosong -> hapus isi kotak [index], fokus tetap di [index].
     * - 1 angka -> isi kotak [index], fokus pindah ke kanan (atau tetap di 5).
     * - >1 angka (autofill / tempel) -> bila >= 6 angka isi dari awal 0..5;
     *   bila 2..5 angka isi berurutan mulai dari [index].
     */
    fun applyInput(
        currentDigits: List<String>,
        index: Int,
        rawInput: String,
    ): OtpCodeEditResult {
        val safeIndex = index.coerceIn(0, CODE_LENGTH - 1)
        val normalized = normalizeDigits(currentDigits).toMutableList()

        if (rawInput.isEmpty()) {
            normalized[safeIndex] = ""
            return OtpCodeEditResult(
                digits = normalized,
                nextFocusIndex = safeIndex,
                shouldAutoSubmit = false,
            )
        }

        val onlyDigits = rawInput.filter(Char::isDigit)
        if (onlyDigits.isEmpty()) {
            return OtpCodeEditResult(
                digits = normalized,
                nextFocusIndex = safeIndex,
                shouldAutoSubmit = false,
            )
        }

        val currentVal = normalized[safeIndex]
        // Saat kotak sudah terisi 1 angka lalu pengguna mengetik 1 angka baru atau menempel 6 angka,
        // BasicTextField mengirim angka lama + angka baru.
        val effectiveDigits = if (currentVal.length == 1 && (onlyDigits.length == 2 || onlyDigits.length == CODE_LENGTH + 1)) {
            when {
                onlyDigits.startsWith(currentVal) -> onlyDigits.drop(1)
                onlyDigits.endsWith(currentVal) -> onlyDigits.dropLast(1)
                else -> onlyDigits
            }
        } else {
            onlyDigits
        }

        if (effectiveDigits.length == 1) {
            normalized[safeIndex] = effectiveDigits
            val complete = isComplete(normalized)
            return OtpCodeEditResult(
                digits = normalized,
                nextFocusIndex = (safeIndex + 1).coerceAtMost(CODE_LENGTH - 1),
                shouldAutoSubmit = complete,
            )
        }

        if (effectiveDigits.length >= CODE_LENGTH) {
            val filled = fromCodeString(effectiveDigits)
            return OtpCodeEditResult(
                digits = filled,
                nextFocusIndex = CODE_LENGTH - 1,
                shouldAutoSubmit = isComplete(filled),
            )
        }

        var cursor = safeIndex
        for (ch in effectiveDigits) {
            if (cursor >= CODE_LENGTH) break
            normalized[cursor] = ch.toString()
            cursor++
        }
        val complete = isComplete(normalized)
        return OtpCodeEditResult(
            digits = normalized,
            nextFocusIndex = cursor.coerceAtMost(CODE_LENGTH - 1),
            shouldAutoSubmit = complete,
        )
    }

    /**
     * Memproses tempel clipboard pada kotak ke-[index].
     */
    fun applyPaste(
        currentDigits: List<String>,
        index: Int,
        clipboardText: String,
    ): OtpCodeEditResult {
        val pastedDigits = clipboardText.filter(Char::isDigit).take(CODE_LENGTH)
        if (pastedDigits.isEmpty()) {
            return OtpCodeEditResult(
                digits = normalizeDigits(currentDigits),
                nextFocusIndex = index.coerceIn(0, CODE_LENGTH - 1),
                shouldAutoSubmit = false,
            )
        }
        if (pastedDigits.length >= CODE_LENGTH) {
            val filled = fromCodeString(pastedDigits)
            return OtpCodeEditResult(
                digits = filled,
                nextFocusIndex = CODE_LENGTH - 1,
                shouldAutoSubmit = isComplete(filled),
            )
        }
        return applyInput(currentDigits, index, pastedDigits)
    }

    /**
     * Hapus mundur: bila kotak aktif kosong dan index > 0, pindah ke kotak sebelumnya dan hapus isinya.
     */
    fun applyBackspace(
        currentDigits: List<String>,
        index: Int,
    ): OtpCodeEditResult {
        val safeIndex = index.coerceIn(0, CODE_LENGTH - 1)
        val normalized = normalizeDigits(currentDigits).toMutableList()
        return if (normalized[safeIndex].isEmpty() && safeIndex > 0) {
            val prev = safeIndex - 1
            normalized[prev] = ""
            OtpCodeEditResult(
                digits = normalized,
                nextFocusIndex = prev,
                shouldAutoSubmit = false,
            )
        } else {
            normalized[safeIndex] = ""
            OtpCodeEditResult(
                digits = normalized,
                nextFocusIndex = safeIndex,
                shouldAutoSubmit = false,
            )
        }
    }

    fun arrowLeft(index: Int): Int = (index - 1).coerceAtLeast(0)

    fun arrowRight(index: Int): Int = (index + 1).coerceAtMost(CODE_LENGTH - 1)

    private fun normalizeDigits(digits: List<String>): List<String> =
        List(CODE_LENGTH) { i ->
            digits.getOrNull(i)?.filter(Char::isDigit)?.take(1).orEmpty()
        }
}
