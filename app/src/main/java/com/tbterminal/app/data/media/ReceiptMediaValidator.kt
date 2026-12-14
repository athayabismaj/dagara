package com.tbterminal.app.data.media

enum class ReceiptMediaKind(
    val maxBytes: Int,
    val maxSizeLabel: String,
    val displayLabel: String,
    val filePrefix: String,
) {
    LOGO(
        maxBytes = 512 * 1024,
        maxSizeLabel = "512 KB",
        displayLabel = "Logo struk",
        filePrefix = "receipt-logo",
    ),
    QRIS(
        maxBytes = 1024 * 1024,
        maxSizeLabel = "1 MB",
        displayLabel = "QRIS statis",
        filePrefix = "qris",
    ),
}

sealed interface ReceiptMediaValidationResult {
    data class Valid(
        val bytes: ByteArray,
        val mimeType: String,
        val fileName: String,
    ) : ReceiptMediaValidationResult

    data class Invalid(val message: String) : ReceiptMediaValidationResult
}

/**
 * Validasi gambar logo struk & QRIS statis di klien sebelum dikirim ke backend:
 * - Hanya PNG atau JPEG (berdasarkan magic bytes berkas).
 * - Logo struk <= 512 KB, QRIS statis <= 1 MB.
 */
object ReceiptMediaValidator {
    private val PNG_SIGNATURE = byteArrayOf(
        0x89.toByte(),
        0x50.toByte(),
        0x4E.toByte(),
        0x47.toByte(),
        0x0D.toByte(),
        0x0A.toByte(),
        0x1A.toByte(),
        0x0A.toByte(),
    )

    fun validate(
        bytes: ByteArray,
        kind: ReceiptMediaKind,
        originalFileName: String? = null,
    ): ReceiptMediaValidationResult {
        if (bytes.isEmpty()) {
            return ReceiptMediaValidationResult.Invalid("Berkas ${kind.displayLabel.lowercase()} kosong.")
        }

        val detected = detectPngOrJpeg(bytes)
            ?: return ReceiptMediaValidationResult.Invalid(
                "Format ${kind.displayLabel.lowercase()} tidak didukung. Gunakan gambar PNG atau JPEG."
            )

        if (bytes.size > kind.maxBytes) {
            return ReceiptMediaValidationResult.Invalid(
                "Ukuran ${kind.displayLabel.lowercase()} maksimal ${kind.maxSizeLabel}."
            )
        }

        val cleanBase = originalFileName
            ?.substringBeforeLast('.')
            ?.trim()
            ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
            ?.takeIf { it.isNotBlank() }
            ?: kind.filePrefix

        return ReceiptMediaValidationResult.Valid(
            bytes = bytes,
            mimeType = detected.first,
            fileName = "$cleanBase.${detected.second}",
        )
    }

    internal fun detectPngOrJpeg(bytes: ByteArray): Pair<String, String>? {
        if (bytes.size >= PNG_SIGNATURE.size &&
            PNG_SIGNATURE.indices.all { idx -> bytes[idx] == PNG_SIGNATURE[idx] }
        ) {
            return "image/png" to "png"
        }
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return "image/jpeg" to "jpg"
        }
        return null
    }
}
