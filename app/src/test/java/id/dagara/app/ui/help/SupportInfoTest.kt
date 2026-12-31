package id.dagara.app.ui.help

import id.dagara.app.data.repository.CashierSyncItemKind
import id.dagara.app.data.repository.CashierSyncItemStatus
import id.dagara.app.data.repository.CashierSyncItemUi
import id.dagara.app.data.repository.CashierSyncSnapshot
import id.dagara.app.data.session.SessionUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportInfoTest {
    private val user = SessionUser(
        name = "Rina Kasir",
        role = "KASIR",
        isActive = true,
        userId = "user-rahasia",
        username = "rina_kasir",
        email = "rina@contoh.id",
        tenantId = "tenant-uuid",
        tenantCode = "MAJUJAYA",
        tenantName = "Toko Maju Jaya",
        outletCode = "PUSAT",
    )

    private fun item(status: CashierSyncItemStatus, code: String?, at: Long) = CashierSyncItemUi(
        id = "item-$at",
        kind = CashierSyncItemKind.TRANSACTION,
        title = "Penjualan Pak Budi",
        summary = "Budi 081234567890",
        createdAtMillis = at,
        status = status,
        failureReason = "Pelanggan Budi ditolak",
        errorCode = code,
        documentNumber = "TRX-1",
        payloadJson = """{"customerName":"Budi","token":"abc","pin":"123456"}""",
    )

    private fun create(items: List<CashierSyncItemUi>, otherUsers: Int = 0) = SupportInfo.create(
        appVersion = "1.0.0 (1)",
        phoneModel = "Samsung SM-A155F",
        androidVersion = "14",
        user = user,
        deviceCode = "01",
        deviceNumber = "android-1a2b",
        sync = CashierSyncSnapshot(
            items = items,
            otherUsersPendingSyncCount = otherUsers,
            lastSuccessfulSyncAtMillis = 1_766_633_520_000,
        ),
    )

    @Test
    fun copiedTextContainsOnlyTheApprovedLines() {
        val text = create(listOf(item(CashierSyncItemStatus.FAILED, "CUSTOMER_NOT_FOUND", 1))).asText()

        assertEquals(
            listOf(
                "Info Dagara",
                "Versi aplikasi: 1.0.0 (1)",
                "Tipe HP: Samsung SM-A155F",
                "Versi Android: 14",
                "Kode usaha: MAJUJAYA",
                "Kode toko: PUSAT",
                "Kode perangkat: 01",
                "Nomor perangkat: android-1a2b",
                "Peran: Kasir",
                "Belum terkirim: 1",
                "Terakhir terkirim: 25 Des 2025, 10.32",
                "Kode masalah terakhir: CUSTOMER_NOT_FOUND",
            ),
            text.lines(),
        )
        listOf("Budi", "0812", "token", "pin", "rina", "Rina", "user-rahasia", "tenant-uuid", "Toko Maju", "TRX-1").forEach {
            assertFalse("Info bantuan memuat \"$it\"", text.contains(it))
        }
    }

    @Test
    fun unsentCountSkipsFinishedItemsAndIncludesOtherCashiersOnThisPhone() {
        val info = create(
            items = listOf(
                item(CashierSyncItemStatus.SYNCED, null, 1),
                item(CashierSyncItemStatus.NOT_RECORDED, "RECEIPT_NUMBER_CONFLICT", 9),
                item(CashierSyncItemStatus.FAILED, "TERMINAL_DEVICE_MISMATCH", 5),
                item(CashierSyncItemStatus.FAILED, "CUSTOMER_NOT_FOUND", 2),
            ),
            otherUsers = 3,
        )

        assertEquals(5, info.unsentCount)
        assertEquals("TERMINAL_DEVICE_MISMATCH", info.lastProblemCode)
    }

    @Test
    fun freeTextIsNeverUsedAsProblemCode() {
        val info = create(listOf(item(CashierSyncItemStatus.FAILED, "Pelanggan Budi 0812 ditolak", 1)))

        assertEquals("", info.lastProblemCode)
        assertTrue(info.asText().contains("Kode masalah terakhir: -"))
    }

    @Test
    fun anEmptyOrInvalidWhatsAppNumberIsHidden() {
        listOf("", " ", "123", "bukan nomor").forEach { assertNull(it, supportWhatsAppNumber(it)) }
        assertEquals("6281234567890", supportWhatsAppNumber("0812-3456-7890"))
        assertEquals("6281234567890", supportWhatsAppNumber("+62 812 3456 7890"))
    }

    @Test
    fun theBrandIsWrittenOnce() {
        assertEquals("Samsung SM-A155F", phoneModelName("samsung", "SM-A155F"))
        assertEquals("Redmi Note 12", phoneModelName("Redmi", "Redmi Note 12"))
        assertEquals("SM-A155F", phoneModelName("", "SM-A155F"))
    }
}
