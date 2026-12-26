package id.dagara.app.data.local.database

import id.dagara.app.data.local.dao.AppSettingDao
import id.dagara.app.data.local.entity.AppSettingEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAppSettingsDataSourceTest {
    @Test
    fun devicePreferencesPersistAsOneBatchAndCanBeReloaded() = runBlocking {
        val dao = FakeAppSettingDao()
        val source = LocalAppSettingsDataSource(dao)
        val expected = DevicePreferences(
            autoPrintReceipt = true,
            paperSize = "80mm",
            autoLockMinutes = 15,
            ownerBiometricUnlock = true,
        )

        source.setDevicePreferences(expected)

        assertEquals(1, dao.batchWrites)
        assertEquals(expected, source.getDevicePreferences())
        assertTrue(source.getDevicePreferences().autoPrintReceipt)
        assertTrue(source.getDevicePreferences().ownerBiometricUnlock)
    }

    @Test
    fun autoPrintIsOffByDefault_evenWhenTheOldKeyWasStoredOn() = runBlocking {
        val dao = FakeAppSettingDao()
        val source = LocalAppSettingsDataSource(dao)
        assertFalse(source.getDevicePreferences().autoPrintReceipt)
        dao.upsert(AppSettingEntity("device_auto_print_receipt", "true", 1L))
        assertFalse(source.getDevicePreferences().autoPrintReceipt)
    }

    @Test
    fun roleDefaultsAndLegacyAutoLockNormalizationAndBiometricCoercion() = runBlocking {
        val dao = FakeAppSettingDao()
        val source = LocalAppSettingsDataSource(dao)

        assertEquals(5, source.getEffectiveAutoLockMinutes("KASIR"))
        assertEquals(0, source.getEffectiveAutoLockMinutes("OWNER"))
        assertEquals(5, source.getDevicePreferences("KASIR").autoLockMinutes)
        assertEquals(0, source.getDevicePreferences("OWNER").autoLockMinutes)

        dao.upsert(AppSettingEntity(id.dagara.app.data.local.model.AppSettingKeys.AUTO_LOCK_MINUTES, "30"))
        assertEquals(15, source.getEffectiveAutoLockMinutes("OWNER"))
        dao.upsert(AppSettingEntity(id.dagara.app.data.local.model.AppSettingKeys.AUTO_LOCK_MINUTES, "2"))
        assertEquals(5, source.getEffectiveAutoLockMinutes("OWNER"))
        dao.upsert(AppSettingEntity(id.dagara.app.data.local.model.AppSettingKeys.AUTO_LOCK_MINUTES, "1"))
        assertEquals(1, source.getEffectiveAutoLockMinutes("OWNER"))
        dao.upsert(AppSettingEntity(id.dagara.app.data.local.model.AppSettingKeys.AUTO_LOCK_MINUTES, "-5"))
        assertEquals(0, source.getEffectiveAutoLockMinutes("KASIR"))

        source.setDevicePreferences(
            DevicePreferences(
                autoLockMinutes = 0,
                ownerBiometricUnlock = true,
            )
        )
        assertFalse(source.getDevicePreferences("OWNER").ownerBiometricUnlock)
        assertFalse(source.getOwnerBiometricUnlock())
    }

    @Test
    fun idleSnapshotAndPinConfirmationPersistAndClear() = runBlocking {
        val dao = FakeAppSettingDao()
        val source = LocalAppSettingsDataSource(dao)

        assertEquals(null, source.getIdleActivitySnapshot())
        source.setIdleActivitySnapshot(IdleActivitySnapshot(elapsedMillis = 12_345L, bootCount = 7L))
        assertEquals(
            IdleActivitySnapshot(elapsedMillis = 12_345L, bootCount = 7L),
            source.getIdleActivitySnapshot()
        )
        source.clearIdleActivitySnapshot()
        assertEquals(null, source.getIdleActivitySnapshot())

        assertFalse(source.isPinConfirmed("user-1"))
        source.markPinConfirmed("user-1")
        assertTrue(source.isPinConfirmed("user-1"))
        assertFalse(source.isPinConfirmed("user-2"))
    }

    @Test
    fun ownerBalanceHiddenPreferencePersistsAndEmitsUpdates() = runBlocking {
        val dao = FakeAppSettingDao()
        val source = LocalAppSettingsDataSource(dao)

        assertFalse(source.getOwnerBalanceHidden())
        assertFalse(source.observeOwnerBalanceHidden().first())

        source.setOwnerBalanceHidden(true)

        assertTrue(source.getOwnerBalanceHidden())
        assertTrue(source.observeOwnerBalanceHidden().first())

        source.setOwnerBalanceHidden(false)

        assertFalse(source.getOwnerBalanceHidden())
        assertFalse(source.observeOwnerBalanceHidden().first())
    }
}

private class FakeAppSettingDao : AppSettingDao {
    private val values = linkedMapOf<String, AppSettingEntity>()
    private val flow = MutableStateFlow<List<AppSettingEntity>>(emptyList())
    var batchWrites: Int = 0

    override fun observeSettings(): Flow<List<AppSettingEntity>> = flow
    override suspend fun get(key: String): AppSettingEntity? = values[key]
    override suspend fun getValue(key: String): String? = values[key]?.value
    override suspend fun upsert(setting: AppSettingEntity) {
        values[setting.key] = setting
        flow.value = values.values.toList()
    }
    override suspend fun upsertAll(settings: List<AppSettingEntity>) {
        batchWrites += 1
        settings.forEach { values[it.key] = it }
        flow.value = values.values.toList()
    }
    override suspend fun deleteByKeys(keys: List<String>): Int {
        var removed = 0
        keys.forEach { if (values.remove(it) != null) removed += 1 }
        flow.value = values.values.toList()
        return removed
    }
    override suspend fun deleteByKeyPrefix(prefix: String): Int {
        val matching = values.keys.filter { it.startsWith(prefix) }
        matching.forEach { values.remove(it) }
        flow.value = values.values.toList()
        return matching.size
    }
}
