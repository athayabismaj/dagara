package id.dagara.app.data.model

import java.math.BigDecimal

data class Customer(
    val id: String,
    val name: String,
    val phone: String?,
    val address: String?,
    val isContractor: Boolean,
    val creditLimit: BigDecimal,
    val paymentTermDays: Int,
    val isActive: Boolean,
    val createdAt: String,
    val updatedAt: String,
    val code: String? = null,
    /** Dibuat di HP ini dan belum terkirim ke server; [id] masih berisi kunci pembuatannya. */
    val isUnsent: Boolean = false,
    /** Sisa piutang menurut server; `null` bila server belum mengenal pelanggan ini. */
    val outstandingAmount: BigDecimal? = null,
)

data class CustomerPage(
    val data: List<Customer>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int,
    /** Terisi bila datanya dari HP karena tidak tersambung: kapan terakhir diperbarui, atau 0 bila belum pernah. */
    val savedAtMillis: Long? = null,
)

data class CustomerCommand(
    val name: String,
    val phone: String?,
    val address: String?,
    val isContractor: Boolean,
    val creditLimit: BigDecimal,
    val paymentTermDays: Int,
    /** Kunci pembuatan; percobaan ulang memakai kunci yang sama supaya server tidak menyimpannya dua kali. */
    val clientGeneratedId: String? = null,
)
