package id.dagara.app.data.sync.v1

import id.dagara.app.data.cash.CashEntryCategories
import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.limitChars
import id.dagara.app.data.validation.requireServerText
import id.dagara.app.data.local.entity.LocalCashExpenseEntity
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.remote.v1.CheckoutPaymentRequestDto
import id.dagara.app.data.remote.v1.CreateCustomerRequestDto
import id.dagara.app.data.remote.v1.SyncCashExpenseRequestDto
import id.dagara.app.data.remote.v1.SyncCheckoutRequestDto
import id.dagara.app.data.remote.v1.SyncCloseCashSessionRequestDto
import id.dagara.app.data.remote.v1.SyncEntityRefDto
import id.dagara.app.data.remote.v1.SyncOpenCashSessionRequestDto
import id.dagara.app.data.validation.requireWholeRupiah
import id.dagara.app.data.validation.wholeRupiahOrNull
import java.time.Instant
import java.util.UUID
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Pembangun body request `/api/v1/sync/…`. Dipanggil SEKALI saat item offline dibuat; hasilnya
 * disimpan di `sync_queue.payloadJson` dan dikirim ulang byte-identik pada setiap retry.
 */
object SyncPayloads {
    val json: Json = Json {
        encodeDefaults = true
        explicitNulls = false
        ignoreUnknownKeys = true
    }

    fun newClientGeneratedId(): String = UUID.randomUUID().toString()

    fun isoInstant(epochMillis: Long): String = Instant.ofEpochMilli(epochMillis).toString()

    /** Sesi yang sudah punya id server dirujuk lewat serverId, sesi offline lewat clientGeneratedId. */
    fun sessionRef(session: LocalCashSessionEntity): SyncEntityRefDto =
        session.serverId?.takeIf(String::isNotBlank)?.let { SyncEntityRefDto(serverId = it) }
            ?: SyncEntityRefDto(clientGeneratedId = session.clientGeneratedId)

    fun customerRef(customer: LocalCustomerEntity): SyncEntityRefDto =
        customer.serverId?.takeIf(String::isNotBlank)?.let { SyncEntityRefDto(serverId = it) }
            ?: SyncEntityRefDto(clientGeneratedId = customer.clientGeneratedId)

    /** Sesi offline: `sessionNumber` sengaja TIDAK dikirim; server menerbitkan SHF- saat sync. */
    fun openSession(session: LocalCashSessionEntity): String = json.encodeToString(
        SyncOpenCashSessionRequestDto(
            clientGeneratedId = session.clientGeneratedId,
            openedAt = isoInstant(session.openedAt),
            openingCash = session.startingCash.toBigDecimal().requireWholeRupiah("Modal awal"),
            note = session.openingNote?.takeIf(String::isNotBlank),
        )
    )

    fun closeSession(session: LocalCashSessionEntity, closeClientGeneratedId: String): String {
        requireServerText(session.closingNote, ServerTextLimit.SHIFT_NOTE, "Catatan tutup shift")
        return json.encodeToString(closeSessionBody(session, closeClientGeneratedId))
    }

    private fun closeSessionBody(session: LocalCashSessionEntity, closeClientGeneratedId: String) =
        SyncCloseCashSessionRequestDto(
            clientGeneratedId = closeClientGeneratedId,
            sessionRef = sessionRef(session),
            closedAt = isoInstant(requireNotNull(session.closedAt) { "Sesi belum ditutup" }),
            closingCash = requireNotNull(session.actualCash) { "Kas akhir belum diisi" }.toBigDecimal().requireWholeRupiah("Kas fisik akhir"),
            // Hanya pembanding dari HP: bila tidak bulat karena catatan lama, dikosongkan dan server memakai hitungannya sendiri.
            clientExpectedCash = session.expectedCash?.toBigDecimal()?.wholeRupiahOrNull(),
            note = session.closingNote?.takeIf(String::isNotBlank),
        )

    /** Kas keluar atau kas masuk. */
    fun cashEntry(expense: LocalCashExpenseEntity, session: LocalCashSessionEntity): String {
        val category = entryCategory(expense.category)
        val description = expense.description?.trim()?.takeIf(String::isNotEmpty) ?: category
        requireServerText(category, ServerTextLimit.EXPENSE_CATEGORY, "Kategori")
        requireServerText(description, ServerTextLimit.EXPENSE_DESCRIPTION, "Keterangan")
        return json.encodeToString(
            SyncCashExpenseRequestDto(
                clientGeneratedId = expense.clientGeneratedId,
                sessionRef = sessionRef(session),
                occurredAt = isoInstant(expense.occurredAt),
                amount = expense.amount.toBigDecimal().requireWholeRupiah("Nominal kas"),
                category = category,
                description = description,
            )
        )
    }

    /** Awalan `CASH_OUT:`/`CASH_IN:` hanya penanda di HP dan tidak ikut terkirim. */
    fun entryCategory(raw: String?): String = raw.orEmpty().trim()
        .replace(ENTRY_PREFIX, "").trim()
        .ifBlank { CashEntryCategories.OTHER }

    private val ENTRY_PREFIX = Regex("^(CASH_OUT|CASH_IN):?")

    fun customer(customer: LocalCustomerEntity, deviceId: String): String {
        requireServerText(customer.name, ServerTextLimit.CUSTOMER_NAME, "Nama pelanggan")
        requireServerText(customer.phone, ServerTextLimit.CUSTOMER_PHONE, "Nomor HP pelanggan")
        requireServerText(customer.address, ServerTextLimit.CUSTOMER_ADDRESS, "Alamat pelanggan")
        return json.encodeToString(
            CreateCustomerRequestDto(
                name = customer.name,
                phone = customer.phone?.takeIf(String::isNotBlank),
                address = customer.address?.takeIf(String::isNotBlank),
                isContractor = customer.isContractor,
                creditLimit = customer.creditLimit.toBigDecimal().requireWholeRupiah("Batas kredit").takeIf { it > 0 },
                paymentTermDays = customer.paymentTermDays.takeIf { it > 0 },
                deviceId = deviceId,
                clientGeneratedId = customer.clientGeneratedId,
            )
        )
    }

    /** Hanya keterangan untuk tinjauan, jadi nama yang kelewat panjang dipendekkan dan tidak menahan penjualan. */
    fun productName(name: String?): String? =
        name?.trim()?.limitChars(ServerTextLimit.REVIEW_PRODUCT_NAME)?.takeIf(String::isNotEmpty)

    /** Dipanggil sebelum nota disimpan: isi yang pasti ditolak server tidak boleh sampai masuk antrean. */
    fun checkout(request: SyncCheckoutRequestDto): String {
        requireServerText(request.notes, ServerTextLimit.TRANSACTION_NOTES, "Catatan transaksi dan pengiriman")
        request.items.forEach { requireServerText(it.note, ServerTextLimit.ITEM_NOTE, "Catatan barang") }
        request.payments.forEach { requireServerText(it.reference, ServerTextLimit.PAYMENT_REFERENCE, "Nomor referensi pembayaran") }
        return json.encodeToString(request)
    }

    fun decodeCheckout(payloadJson: String): SyncCheckoutRequestDto? =
        runCatching { json.decodeFromString<SyncCheckoutRequestDto>(payloadJson) }.getOrNull()
}

/** Hasil pelunasan, port `resolvePaymentSettlement` backend (checkout_validate.go). */
data class SyncSettlement(
    val paidAmount: Long,
    val changeAmount: Long,
    val remainingAmount: Long,
)

object SyncSettlementCalculator {
    const val PAID = "PAID"
    const val DOWN_PAYMENT = "DOWN_PAYMENT"
    const val CREDIT = "CREDIT"
    private const val CASH = "CASH"

    /** Error validasi memakai pesan yang sama dengan backend (dipakai sebelum transaksi disimpan). */
    fun settle(paymentType: String, payments: List<CheckoutPaymentRequestDto>, total: Long): Result<SyncSettlement> = runCatching {
        when (paymentType) {
            CREDIT -> {
                require(total > 0) { "Transaksi dengan total 0 tidak dapat menggunakan pembayaran kredit" }
                SyncSettlement(paidAmount = 0, changeAmount = 0, remainingAmount = total)
            }
            DOWN_PAYMENT -> {
                val tendered = payments.sumOf { it.amount }
                require(total > 0) { "Transaksi dengan total 0 tidak dapat menggunakan pembayaran DP" }
                require(tendered in 1 until total) { "Total pembayaran DP harus lebih dari 0 dan kurang dari total transaksi" }
                SyncSettlement(paidAmount = tendered, changeAmount = 0, remainingAmount = total - tendered)
            }
            else -> {
                val cash = payments.lastOrNull { it.method == CASH }
                val nonCash = payments.filter { it.method != CASH }.sumOf { it.amount }
                require(nonCash <= total) { "Total pembayaran non-tunai melebihi total transaksi" }
                val rem = total - nonCash
                if (cash != null) {
                    require(rem != 0L) { "Pembayaran non-tunai sudah menutup total sehingga pembayaran tunai tidak diperlukan" }
                    require(cash.amount >= rem) { "Nominal pembayaran tunai kurang dari sisa tagihan" }
                    SyncSettlement(paidAmount = total, changeAmount = cash.amount - rem, remainingAmount = 0)
                } else {
                    require(nonCash == total) { "Total pembayaran non-tunai harus sama dengan total transaksi" }
                    SyncSettlement(paidAmount = total, changeAmount = 0, remainingAmount = 0)
                }
            }
        }
    }
}
