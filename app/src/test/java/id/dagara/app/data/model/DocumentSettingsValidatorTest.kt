package id.dagara.app.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentSettingsValidatorTest {

    @Test
    fun acceptsEmptyListsAndNullFooter() {
        val result = DocumentSettingsValidator.validate(DocumentSettings())
        assertTrue(result is DocumentValidationResult.Valid)
        val saved = (result as DocumentValidationResult.Valid).settings
        assertTrue(saved.invoiceTerms.isEmpty())
        assertNull(saved.invoiceFooter)
        assertTrue(saved.fleetOptions.isEmpty())
        assertTrue(saved.driverInstructions.isEmpty())
    }

    @Test
    fun rejectsExceedingListCountLimits() {
        val resTerms = DocumentSettingsValidator.validate(
            DocumentSettings(invoiceTerms = (1..7).map { "Ketentuan $it" }),
        )
        assertTrue(resTerms is DocumentValidationResult.Invalid)
        assertEquals(DocumentField.INVOICE_TERMS, (resTerms as DocumentValidationResult.Invalid).field)

        val resFleet = DocumentSettingsValidator.validate(
            DocumentSettings(fleetOptions = (1..9).map { "Armada $it" }),
        )
        assertTrue(resFleet is DocumentValidationResult.Invalid)
        assertEquals(DocumentField.FLEET_OPTIONS, (resFleet as DocumentValidationResult.Invalid).field)

        val resIns = DocumentSettingsValidator.validate(
            DocumentSettings(driverInstructions = (1..9).map { "Instruksi $it" }),
        )
        assertTrue(resIns is DocumentValidationResult.Invalid)
        assertEquals(DocumentField.DRIVER_INSTRUCTIONS, (resIns as DocumentValidationResult.Invalid).field)
    }

    @Test
    fun countsUnicodeCodePointsForEmojiSurrogatePairs() {
        // 40 emoji = 40 code points (80 UTF-16 code units) -> valid untuk armada (maks 40 code points).
        val exact40 = "🚚".repeat(40)
        assertEquals(40, DocumentSettingsValidator.codePointLength(exact40))
        val valid = DocumentSettingsValidator.validate(DocumentSettings(fleetOptions = listOf(exact40)))
        assertTrue(valid is DocumentValidationResult.Valid)

        val over41 = "🚚".repeat(41)
        val invalid = DocumentSettingsValidator.validate(DocumentSettings(fleetOptions = listOf(over41)))
        assertTrue(invalid is DocumentValidationResult.Invalid)

        // branchLabel batas 60 code points.
        assertNull(DocumentSettingsValidator.validateBranchLabel("🏪".repeat(60)))
        assertNotNull(DocumentSettingsValidator.validateBranchLabel("🏪".repeat(61)))
    }

    @Test
    fun rejectsNewlinesControlCharsEmptyItemsAndDuplicates() {
        assertTrue(
            DocumentSettingsValidator.validate(
                DocumentSettings(invoiceFooter = "Baris 1\nBaris 2"),
            ) is DocumentValidationResult.Invalid,
        )
        assertTrue(
            DocumentSettingsValidator.validate(
                DocumentSettings(invoiceTerms = listOf("Satu\tdua")),
            ) is DocumentValidationResult.Invalid,
        )
        assertTrue(
            DocumentSettingsValidator.validate(
                DocumentSettings(driverInstructions = listOf("Baris\u2028baru")),
            ) is DocumentValidationResult.Invalid,
        )
        assertTrue(
            DocumentSettingsValidator.validate(
                DocumentSettings(fleetOptions = listOf("   ")),
            ) is DocumentValidationResult.Invalid,
        )
        assertTrue(
            DocumentSettingsValidator.validate(
                DocumentSettings(fleetOptions = listOf("Pick-up toko", "pick-up toko")),
            ) is DocumentValidationResult.Invalid,
        )
        assertNotNull(DocumentSettingsValidator.validateBranchLabel("Cabang\nSelatan"))
    }

    @Test
    fun effectiveDefaultsAndSelfPickupAlwaysLast() {
        val emptyProfile = DocumentBusinessProfile()
        assertEquals(
            listOf("Kurir toko", "Ojek online", "Ekspedisi", "Ambil sendiri"),
            emptyProfile.effectiveFleetOptions(),
        )
        assertEquals(
            listOf("Hubungi sebelum tiba", "Barang mudah pecah", "Titip ke satpam bila tidak ada orang"),
            emptyProfile.effectiveDriverInstructions(),
        )

        val customProfile = DocumentBusinessProfile(
            fleetOptions = listOf("Ambil sendiri", "Truk engkel", "Motor viar"),
            driverInstructions = listOf("Telepon mandor"),
        )
        assertEquals(
            listOf("Truk engkel", "Motor viar", "Ambil sendiri"),
            customProfile.effectiveFleetOptions(),
        )
        assertEquals(listOf("Telepon mandor"), customProfile.effectiveDriverInstructions())
    }
}
