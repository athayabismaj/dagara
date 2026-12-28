package id.dagara.app.data.local.customer

import androidx.room.withTransaction
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.repository.v1.toOfflineCustomer
import id.dagara.app.data.sync.v1.SyncPayloads
import id.dagara.app.data.validation.requireWholeRupiah

/**
 * Pelanggan baru saat offline: disimpan lokal dan diantrekan `POST /customers`
 * (`deviceId` + `clientGeneratedId`). Sampai tersinkron, transaksi merujuknya lewat
 * `customerRef {clientGeneratedId}` dan [Customer.id] berisi clientGeneratedId tersebut.
 */
class LocalCustomerService(
    private val database: TbTerminalDatabase,
    private val deviceId: String,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun createOffline(command: CustomerCommand, ownerUserId: String?): Customer {
        val name = command.name.trim()
        require(name.isNotEmpty()) { "Nama pelanggan wajib diisi." }
        val now = clockMillis()
        val clientGeneratedId = command.clientGeneratedId ?: SyncPayloads.newClientGeneratedId()
        database.customerDao().getByClientGeneratedId(clientGeneratedId)?.let { return it.toOfflineCustomer() }
        val entity = LocalCustomerEntity(
            serverId = null,
            clientGeneratedId = clientGeneratedId,
            deviceId = deviceId,
            name = name,
            phone = command.phone?.trim()?.takeIf(String::isNotEmpty),
            address = command.address?.trim()?.takeIf(String::isNotEmpty),
            isContractor = command.isContractor,
            creditAllowed = command.creditLimit.signum() > 0,
            creditLimit = ScaledDecimal2.ofWhole(command.creditLimit.requireWholeRupiah("Batas kredit")),
            paymentTermDays = command.paymentTermDays,
            isActive = true,
            syncStatus = SyncStatus.PENDING,
            createdAt = now,
            updatedAt = now,
        )
        database.withTransaction {
            val localId = database.customerDao().upsert(entity)
            database.syncQueueDao().enqueue(
                SyncQueueEntity(
                    entityType = SyncEntityType.CUSTOMER,
                    entityLocalId = localId,
                    operation = SyncOperation.CREATE,
                    payloadJson = SyncPayloads.customer(entity, deviceId),
                    status = SyncStatus.PENDING,
                    createdAt = now,
                    updatedAt = now,
                    clientGeneratedId = clientGeneratedId,
                    ownerUserId = ownerUserId,
                    eventAt = now,
                )
            )
        }
        return Customer(
            id = clientGeneratedId,
            name = entity.name,
            phone = entity.phone,
            address = entity.address,
            isContractor = entity.isContractor,
            creditLimit = command.creditLimit,
            paymentTermDays = entity.paymentTermDays,
            isActive = true,
            createdAt = "",
            updatedAt = "",
            isUnsent = true,
        )
    }
}
