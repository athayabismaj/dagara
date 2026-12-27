package id.dagara.app.data.local.database

import id.dagara.app.data.local.dao.AppSettingDao
import id.dagara.app.data.local.entity.AppSettingEntity
import id.dagara.app.data.local.model.AppSettingKeys
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Nama akun yang pernah masuk di HP ini, supaya pemberitahuan bisa menyebut siapa yang perlu masuk. Terhapus saat pindah usaha. */
class DeviceUserNames(private val dao: AppSettingDao) {

    suspend fun remember(userId: String, name: String) {
        val id = userId.trim()
        val shown = name.trim()
        if (id.isEmpty() || shown.isEmpty()) return
        dao.upsert(AppSettingEntity(PREFIX + id, shown, System.currentTimeMillis()))
    }

    suspend fun nameOf(userId: String): String? = dao.getValue(PREFIX + userId.trim())?.takeIf(String::isNotBlank)

    fun observe(): Flow<Map<String, String>> = dao.observeSettings().map { settings ->
        settings.filter { it.key.startsWith(PREFIX) && it.value.isNotBlank() }.associate { it.key.removePrefix(PREFIX) to it.value }
    }.distinctUntilChanged()

    private companion object {
        const val PREFIX = AppSettingKeys.DEVICE_USER_NAME_PREFIX
    }
}
