package id.dagara.app.data.local.database

import androidx.room.TypeConverter
import id.dagara.app.data.local.model.AppDataMode
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import java.math.BigDecimal

class LocalConverters {
    @TypeConverter
    fun fromScaledDecimal2(value: ScaledDecimal2?): Long? = value?.minorUnits

    @TypeConverter
    fun toScaledDecimal2(value: Long?): ScaledDecimal2? = value?.let(ScaledDecimal2::ofMinorUnits)

    @TypeConverter
    fun fromBigDecimal(value: BigDecimal?): String? {
        if (value == null) return null
        return if (value.compareTo(BigDecimal.ZERO) == 0) {
            "0"
        } else {
            value.stripTrailingZeros().toPlainString()
        }
    }

    @TypeConverter
    fun toBigDecimal(value: String?): BigDecimal? {
        return value?.trim()?.takeIf(String::isNotBlank)?.toBigDecimalOrNull()
    }

    @TypeConverter
    fun fromSyncStatus(value: SyncStatus): String = value.name

    @TypeConverter
    fun toSyncStatus(value: String): SyncStatus =
        runCatching { SyncStatus.valueOf(value) }.getOrDefault(SyncStatus.PENDING)

    @TypeConverter
    fun fromSyncOperation(value: SyncOperation): String = value.name

    @TypeConverter
    fun toSyncOperation(value: String): SyncOperation =
        runCatching { SyncOperation.valueOf(value) }.getOrDefault(SyncOperation.UPDATE)

    @TypeConverter
    fun fromSyncEntityType(value: SyncEntityType): String = value.name

    @TypeConverter
    fun toSyncEntityType(value: String): SyncEntityType =
        runCatching { SyncEntityType.valueOf(value) }.getOrDefault(SyncEntityType.TRANSACTION)

    @TypeConverter
    fun fromAppDataMode(value: AppDataMode): String = value.name

    @TypeConverter
    fun toAppDataMode(value: String): AppDataMode =
        runCatching { AppDataMode.valueOf(value) }.getOrDefault(AppDataMode.SYNC_SERVER)
}
