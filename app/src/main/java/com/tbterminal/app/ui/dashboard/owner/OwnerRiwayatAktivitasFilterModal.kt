package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tbterminal.app.data.model.AuditLogItem
import com.tbterminal.app.ui.audit.AdminOperationalAuditUiState
import com.tbterminal.app.ui.audit.OperationalAuditType
import com.tbterminal.app.ui.audit.operationalAuditType
import com.tbterminal.app.ui.audit.operationalModule
import com.tbterminal.app.ui.audit.operationalTitle
import com.tbterminal.app.ui.components.HistoryDatePickerDialog
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OwnerAmberInk
import com.tbterminal.app.ui.theme.TbterminalappTheme
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val AUDIT_FILTER_TABLET_BREAKPOINT = 840.dp
private val AuditFilterWibZone = ZoneId.of("Asia/Jakarta")
private val AuditShortageDotColor = Color(0xFFE11D48)

internal enum class AuditSortOrder(val label: String) {
    NEWEST("Terbaru"),
    OLDEST("Terlama")
}

internal enum class AuditModuleFilter(val label: String, val shortChipLabel: String) {
    ALL("Semua", "Semua"),
    PRODUCT("Produk & Harga", "Produk"),
    STOCK("Stok", "Stok"),
    PURCHASING("Pembelian", "Pembelian"),
    FINANCE("Keuangan", "Keuangan"),
    TRANSACTION("Transaksi", "Transaksi"),
    ADMIN("Admin & Perangkat", "Admin")
}

@Immutable
internal data class OwnerAuditFilterDraftState(
    val preset: String = "Hari ini",
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val actionFilter: String? = null,
    val entityTypeFilter: String? = null,
    val userIdFilter: String? = null,
    val moduleFilter: AuditModuleFilter = AuditModuleFilter.ALL,
    val sortOrder: AuditSortOrder = AuditSortOrder.NEWEST
)

@Immutable
internal data class OwnerAuditSummaryUiState(
    val totalActivities: Long = 0L,
    val insertCount: Int = 0,
    val updateCount: Int = 0,
    val deleteCount: Int = 0
)

@Immutable
internal data class OwnerAuditRowStyle(
    val actionLabel: String,
    val textColor: Color,
    val dotColor: Color,
    val iconTint: Color,
    val icon: ImageVector
)

@Immutable
internal data class OwnerAuditEmptySpec(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val actionLabel: String
)

@Immutable
internal data class AuditFieldChange(
    val label: String,
    val oldValue: String?,
    val newValue: String?
)

internal fun normalizeAuditPreset(
    selectedPreset: String?,
    startDate: String?,
    endDate: String?
): String = when {
    selectedPreset.equals("Semua", ignoreCase = true) -> "Semua"
    selectedPreset.equals("Hari ini", ignoreCase = true) ||
        selectedPreset.equals("today", ignoreCase = true) -> "Hari ini"
    selectedPreset.equals("7 hari", ignoreCase = true) -> "7 hari"
    selectedPreset.equals("30 hari", ignoreCase = true) -> "30 hari"
    !startDate.isNullOrBlank() || !endDate.isNullOrBlank() -> "Kustom"
    else -> "Hari ini"
}

internal fun AdminOperationalAuditUiState.toOwnerAuditFilterDraft(
    moduleFilter: AuditModuleFilter,
    sortOrder: AuditSortOrder,
    today: LocalDate = LocalDate.now(AuditFilterWibZone)
): OwnerAuditFilterDraftState {
    val activePreset = normalizeAuditPreset(selectedPreset, startDate, endDate)
    val start = if (activePreset == "Semua") {
        null
    } else {
        startDate.take(10).let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: today
    }
    val end = if (activePreset == "Semua") {
        null
    } else {
        endDate.take(10).let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: start ?: today
    }
    return OwnerAuditFilterDraftState(
        preset = activePreset,
        startDate = start,
        endDate = end,
        actionFilter = selectedAction,
        entityTypeFilter = selectedEntityType,
        userIdFilter = selectedUserId,
        moduleFilter = moduleFilter,
        sortOrder = sortOrder
    )
}

internal fun resolveOwnerAuditRowStyle(log: AuditLogItem): OwnerAuditRowStyle {
    val type = log.operationalAuditType()
    val icon = when (type) {
        OperationalAuditType.ProductCreated,
        OperationalAuditType.ProductUpdated,
        OperationalAuditType.ProductDisabled,
        OperationalAuditType.CategoryUnitUpdated -> OwnerIcons.Box
        OperationalAuditType.PriceUpdated -> OwnerIcons.PriceTag
        OperationalAuditType.StockOpname -> OwnerIcons.ClipboardCheck
        OperationalAuditType.StockCorrection,
        OperationalAuditType.DamagedReturn -> OwnerIcons.StockCard
        OperationalAuditType.IncomingGoods -> OwnerIcons.Truck
        OperationalAuditType.SupplierDebtPayment,
        OperationalAuditType.CustomerReceivablePayment,
        OperationalAuditType.CashSession -> OwnerIcons.Wallet
        OperationalAuditType.CancelRefund -> OwnerIcons.Receipt
        OperationalAuditType.MemberAndAccess,
        OperationalAuditType.TerminalDevice,
        OperationalAuditType.StoreSettings,
        OperationalAuditType.CustomerUpdated,
        OperationalAuditType.GeneralActivity,
        null -> OwnerIcons.ActivityClock
    }

    val isAlertType = type == OperationalAuditType.ProductDisabled ||
        type == OperationalAuditType.DamagedReturn ||
        type == OperationalAuditType.CancelRefund

    return when {
        log.action.equals("DELETE", ignoreCase = true) || isAlertType -> OwnerAuditRowStyle(
            actionLabel = if (log.action.equals("DELETE", ignoreCase = true)) "Nonaktif" else "Batal / Retur",
            textColor = FieldErrorColor,
            dotColor = AuditShortageDotColor,
            iconTint = FieldErrorColor,
            icon = icon
        )
        log.action.equals("UPDATE", ignoreCase = true) -> OwnerAuditRowStyle(
            actionLabel = "Ubah",
            textColor = OwnerAmberInk,
            dotColor = OwnerHistoryAmberDotColor,
            iconTint = Brand,
            icon = icon
        )
        else -> OwnerAuditRowStyle(
            actionLabel = "Tambah",
            textColor = Brand,
            dotColor = OwnerHistoryLunasDotColor,
            iconTint = Brand,
            icon = icon
        )
    }
}

internal fun AuditLogItem.matchesModuleFilter(moduleFilter: AuditModuleFilter): Boolean {
    if (moduleFilter == AuditModuleFilter.ALL) return true
    val type = operationalAuditType()
    return when (moduleFilter) {
        AuditModuleFilter.ALL -> true
        AuditModuleFilter.PRODUCT -> type in setOf(
            OperationalAuditType.ProductCreated,
            OperationalAuditType.ProductUpdated,
            OperationalAuditType.ProductDisabled,
            OperationalAuditType.PriceUpdated,
            OperationalAuditType.CategoryUnitUpdated
        )
        AuditModuleFilter.STOCK -> type in setOf(
            OperationalAuditType.StockOpname,
            OperationalAuditType.StockCorrection,
            OperationalAuditType.DamagedReturn
        )
        AuditModuleFilter.PURCHASING -> type == OperationalAuditType.IncomingGoods
        AuditModuleFilter.FINANCE -> type in setOf(
            OperationalAuditType.SupplierDebtPayment,
            OperationalAuditType.CustomerReceivablePayment,
            OperationalAuditType.CashSession
        )
        AuditModuleFilter.TRANSACTION -> type == OperationalAuditType.CancelRefund
        AuditModuleFilter.ADMIN -> type in setOf(
            OperationalAuditType.MemberAndAccess,
            OperationalAuditType.TerminalDevice,
            OperationalAuditType.StoreSettings,
            OperationalAuditType.CustomerUpdated,
            OperationalAuditType.GeneralActivity
        )
    }
}

internal fun filterAndSortAuditLogs(
    logs: List<AuditLogItem>,
    searchQuery: String,
    moduleFilter: AuditModuleFilter,
    sortOrder: AuditSortOrder
): List<AuditLogItem> {
    val trimmedQuery = searchQuery.trim()
    val filtered = logs
        .asSequence()
        .filter { it.matchesModuleFilter(moduleFilter) }
        .filter { log ->
            if (trimmedQuery.isEmpty()) {
                true
            } else {
                listOf(
                    log.operationalTitle(),
                    log.operationalModule(),
                    log.activityLabel,
                    log.actorName.orEmpty(),
                    log.actorRole.orEmpty(),
                    log.recordId.orEmpty(),
                    log.oldData.orEmpty(),
                    log.newData.orEmpty()
                ).any { it.contains(trimmedQuery, ignoreCase = true) }
            }
        }
        .toList()

    return when (sortOrder) {
        AuditSortOrder.NEWEST -> filtered.sortedWith(
            compareByDescending<AuditLogItem> { parseAuditEpochMillis(it.createdAt) }
                .thenByDescending { it.id }
        )
        AuditSortOrder.OLDEST -> filtered.sortedWith(
            compareBy<AuditLogItem> { parseAuditEpochMillis(it.createdAt) }
                .thenBy { it.id }
        )
    }
}

internal fun computeOwnerAuditSummary(
    displayedLogs: List<AuditLogItem>,
    totalLoadedSourceCount: Int,
    totalFromServer: Long
): OwnerAuditSummaryUiState {
    val insertCount = displayedLogs.count { it.action.equals("INSERT", ignoreCase = true) }
    val updateCount = displayedLogs.count { it.action.equals("UPDATE", ignoreCase = true) }
    val deleteCount = displayedLogs.count { it.action.equals("DELETE", ignoreCase = true) }
    val totalCount = when {
        displayedLogs.isEmpty() -> 0L
        displayedLogs.size < totalLoadedSourceCount -> displayedLogs.size.toLong()
        else -> maxOf(totalFromServer, displayedLogs.size.toLong())
    }
    return OwnerAuditSummaryUiState(
        totalActivities = totalCount,
        insertCount = insertCount,
        updateCount = updateCount,
        deleteCount = deleteCount
    )
}

internal fun ownerAuditPeriodPillLabel(
    selectedPreset: String?,
    startDate: String?,
    endDate: String?
): String = when (normalizeAuditPreset(selectedPreset, startDate, endDate)) {
    "Semua" -> "Semua periode"
    "Hari ini" -> "Hari ini"
    "7 hari" -> "7 hari"
    "30 hari" -> "30 hari"
    else -> {
        val startText = startDate?.let(::formatAuditShortDate)
        val endText = endDate?.let(::formatAuditShortDate)
        when {
            startText != null && endText != null && startText == endText -> startText
            startText != null && endText != null -> "$startText \u2013 $endText"
            else -> "Kustom"
        }
    }
}

internal fun ownerAuditPanelTitle(
    selectedPreset: String?,
    startDate: String?,
    endDate: String?,
    actionFilter: String?,
    moduleFilter: AuditModuleFilter
): String {
    val parts = buildList {
        add(ownerAuditPeriodPillLabel(selectedPreset, startDate, endDate))
        when (actionFilter?.uppercase(Locale.ROOT)) {
            "INSERT" -> add("Tambah")
            "UPDATE" -> add("Ubah")
            "DELETE" -> add("Nonaktif")
        }
        if (moduleFilter != AuditModuleFilter.ALL) {
            add(moduleFilter.shortChipLabel)
        }
    }
    return parts.joinToString(separator = " \u00B7 ")
}

internal fun ownerAuditEmptySpecFor(
    searchQuery: String,
    isFiltered: Boolean,
    isShowingAllPeriod: Boolean
): OwnerAuditEmptySpec {
    val trimmed = searchQuery.trim()
    return when {
        trimmed.isNotEmpty() -> OwnerAuditEmptySpec(
            title = "\"$trimmed\" tidak ditemukan",
            description = "Periksa ejaan nama pengguna, modul, atau jenis aktivitas lalu coba lagi.",
            icon = OwnerIcons.SearchNotFound,
            actionLabel = ""
        )
        isFiltered -> OwnerAuditEmptySpec(
            title = "Aktivitas tidak ditemukan",
            description = "Tidak ada aktivitas yang cocok dengan filter periode, aksi, atau modul saat ini.",
            icon = OwnerIcons.SearchNotFound,
            actionLabel = "Reset filter"
        )
        !isShowingAllPeriod -> OwnerAuditEmptySpec(
            title = "Belum ada aktivitas hari ini",
            description = "Perubahan produk, stok, harga, dan transaksi operasional akan otomatis tercatat di sini.",
            icon = OwnerIcons.ActivityClock,
            actionLabel = "Lihat semua"
        )
        else -> OwnerAuditEmptySpec(
            title = "Belum ada aktivitas",
            description = "Aktivitas operasional toko akan otomatis tercatat dan tampil di halaman ini.",
            icon = OwnerIcons.ActivityClock,
            actionLabel = ""
        )
    }
}

internal fun resolveAuditActorLabel(log: AuditLogItem): String {
    return log.actorName?.trim().takeUnless { it.isNullOrEmpty() } ?: when (log.actorRole?.trim()?.uppercase(Locale.ROOT)) {
        "OWNER" -> "Pemilik Toko"
        "KASIR", "CASHIER" -> "Kasir"
        else -> "Sistem"
    }
}

internal fun resolveAuditActorDetailLabel(log: AuditLogItem): String {
    val name = resolveAuditActorLabel(log)
    val role = when (log.actorRole?.trim()?.uppercase(Locale.ROOT)) {
        "OWNER" -> "Pemilik"
        "KASIR", "CASHIER" -> "Kasir"
        "ADMIN" -> "Admin"
        null, "" -> null
        else -> log.actorRole.trim().lowercase(Locale.ROOT).replaceFirstChar { it.titlecase() }
    }
    return if (role == null || name.equals(role, ignoreCase = true) || name.contains(role, ignoreCase = true)) {
        name
    } else {
        "$name ($role)"
    }
}

internal fun resolveAuditActionFullLabel(action: String): String = when (action.trim().uppercase(Locale.ROOT)) {
    "INSERT" -> "Tambah data"
    "UPDATE" -> "Ubah data"
    "DELETE" -> "Nonaktif / batal"
    else -> action.ifBlank { "-" }
}

internal fun formatAuditFullDateTime(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "-"
    val zoned = runCatching { OffsetDateTime.parse(trimmed).atZoneSameInstant(AuditFilterWibZone) }.getOrNull()
        ?: runCatching { Instant.parse(trimmed).atZone(AuditFilterWibZone) }.getOrNull()
        ?: runCatching { LocalDateTime.parse(trimmed).atZone(AuditFilterWibZone) }.getOrNull()
    if (zoned != null) {
        val dateText = formatIndonesianDateShort(zoned.toLocalDate())
        val timeText = String.format(Locale.ROOT, "%02d:%02d", zoned.hour, zoned.minute)
        return "$dateText, $timeText WIB"
    }
    val localDate = runCatching { LocalDate.parse(trimmed.take(10)) }.getOrNull()
    return if (localDate != null) formatIndonesianDateShort(localDate) else trimmed
}

internal fun parseAuditDataChanges(
    action: String,
    oldData: String?,
    newData: String?
): List<AuditFieldChange> {
    val oldObj = parseJsonObjectOrNull(oldData)
    val newObj = parseJsonObjectOrNull(newData)

    if (oldObj != null || newObj != null) {
        val keys = linkedSetOf<String>()
        if (oldObj != null) keys.addAll(oldObj.keys)
        if (newObj != null) keys.addAll(newObj.keys)

        val visibleKeys = keys.filterNot { it.lowercase(Locale.ROOT) in IGNORED_AUDIT_FIELDS }
        val changes = visibleKeys.mapNotNull { key ->
            val oldElem = oldObj?.get(key)
            val newElem = newObj?.get(key)
            val oldFormatted = oldElem?.let { formatAuditJsonValue(key, it) }
            val newFormatted = newElem?.let { formatAuditJsonValue(key, it) }
            when {
                oldObj != null && newObj != null -> {
                    if (oldFormatted == newFormatted) null
                    else AuditFieldChange(
                        label = translateAuditFieldKey(key),
                        oldValue = oldFormatted ?: "\u2014",
                        newValue = newFormatted ?: "\u2014"
                    )
                }
                newObj != null && newFormatted != null -> AuditFieldChange(
                    label = translateAuditFieldKey(key),
                    oldValue = null,
                    newValue = newFormatted
                )
                oldObj != null && oldFormatted != null -> AuditFieldChange(
                    label = translateAuditFieldKey(key),
                    oldValue = oldFormatted,
                    newValue = null
                )
                else -> null
            }
        }
        if (changes.isNotEmpty()) return changes
    }

    val cleanOld = oldData?.trim()?.takeIf { it.isNotEmpty() && it != "null" && it != "{}" }
    val cleanNew = newData?.trim()?.takeIf { it.isNotEmpty() && it != "null" && it != "{}" }
    if (cleanOld == null && cleanNew == null) return emptyList()

    return listOf(
        AuditFieldChange(
            label = when (action.uppercase(Locale.ROOT)) {
                "INSERT" -> "Ringkasan data"
                "DELETE" -> "Data sebelumnya"
                else -> "Ringkasan perubahan"
            },
            oldValue = cleanOld,
            newValue = cleanNew
        )
    )
}

private val auditJson = Json { ignoreUnknownKeys = true; isLenient = true }

private fun parseJsonObjectOrNull(raw: String?): JsonObject? {
    val trimmed = raw?.trim()?.takeIf { it.startsWith("{") && it.endsWith("}") } ?: return null
    return runCatching { auditJson.parseToJsonElement(trimmed) as? JsonObject }.getOrNull()
}

private fun formatAuditJsonValue(key: String, element: JsonElement): String? {
    return when (element) {
        is JsonNull -> null
        is JsonPrimitive -> {
            if (element.isString) {
                val str = element.content.trim()
                if (str.isEmpty()) return "-"
                if (key.lowercase(Locale.ROOT) in CURRENCY_AUDIT_FIELDS) {
                    str.toBigDecimalOrNull()?.let { return formatRupiahWhole(it) }
                }
                str
            } else {
                element.booleanOrNull?.let { return if (it) "Ya" else "Tidak" }
                val raw = element.content
                if (key.lowercase(Locale.ROOT) in CURRENCY_AUDIT_FIELDS) {
                    raw.toBigDecimalOrNull()?.let { return formatRupiahWhole(it) }
                }
                raw
            }
        }
        is JsonArray -> "${element.size} item"
        is JsonObject -> "${element.size} kolom"
    }
}

private fun translateAuditFieldKey(key: String): String {
    val normalized = key.trim().lowercase(Locale.ROOT)
    AUDIT_FIELD_LABELS[normalized]?.let { return it }
    return key
        .replace(Regex("([a-z])([A-Z])"), "$1 $2")
        .replace('_', ' ')
        .trim()
        .lowercase(Locale.ROOT)
        .replaceFirstChar { it.titlecase() }
}

private val IGNORED_AUDIT_FIELDS = setOf(
    "updated_at", "updatedat", "created_at", "createdat", "id", "tenant_id", "tenantid"
)

private val CURRENCY_AUDIT_FIELDS = setOf(
    "price", "price_buy", "pricebuy", "price_retail", "priceretail",
    "price_contractor", "pricecontractor", "amount", "total",
    "opening_cash", "openingcash", "closing_cash", "closingcash",
    "system_cash", "systemcash", "difference", "paid_amount", "paidamount",
    "remaining_amount", "remainingamount"
)

private val AUDIT_FIELD_LABELS = mapOf(
    "name" to "Nama",
    "product_name" to "Nama produk",
    "productname" to "Nama produk",
    "sku" to "SKU",
    "stock" to "Stok",
    "quantity" to "Jumlah",
    "qty" to "Jumlah",
    "qty_before" to "Stok sebelum",
    "qtybefore" to "Stok sebelum",
    "qty_after" to "Stok sesudah",
    "qtyafter" to "Stok sesudah",
    "price_buy" to "Harga beli",
    "pricebuy" to "Harga beli",
    "price_retail" to "Harga eceran",
    "priceretail" to "Harga eceran",
    "price_contractor" to "Harga kontraktor",
    "pricecontractor" to "Harga kontraktor",
    "discount" to "Diskon",
    "status" to "Status",
    "is_active" to "Status aktif",
    "isactive" to "Status aktif",
    "amount" to "Nominal",
    "total" to "Total",
    "opening_cash" to "Kas awal",
    "openingcash" to "Kas awal",
    "closing_cash" to "Kas akhir",
    "closingcash" to "Kas akhir",
    "difference" to "Selisih",
    "reason" to "Alasan",
    "notes" to "Catatan",
    "note" to "Catatan",
    "method" to "Metode",
    "category_name" to "Kategori",
    "unit_name" to "Satuan"
)

private fun formatAuditShortDate(raw: String): String = runCatching {
    LocalDate.parse(raw.take(10)).format(
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("id-ID"))
    )
}.getOrDefault(raw)

private fun parseAuditEpochMillis(raw: String): Long {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return 0L
    return runCatching { OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching { Instant.parse(trimmed).toEpochMilli() }.getOrNull()
        ?: runCatching {
            LocalDateTime.parse(trimmed).atZone(AuditFilterWibZone).toInstant().toEpochMilli()
        }.getOrNull()
        ?: 0L
}

@Composable
internal fun OwnerRiwayatAktivitasFilterModal(
    state: AdminOperationalAuditUiState,
    selectedModule: AuditModuleFilter,
    selectedSort: AuditSortOrder,
    onDismiss: () -> Unit,
    onApplyFilter: (
        action: String?,
        preset: String?,
        startDate: String?,
        endDate: String?,
        module: AuditModuleFilter,
        sort: AuditSortOrder
    ) -> Unit,
    onApplyExtendedFilter: ((
        action: String?,
        entityType: String?,
        userId: String?,
        preset: String?,
        startDate: String?,
        endDate: String?,
        module: AuditModuleFilter,
        sort: AuditSortOrder,
    ) -> Unit)? = null,
) {
    val today = remember { LocalDate.now(AuditFilterWibZone) }
    var draft by remember(
        state.selectedPreset,
        state.startDate,
        state.endDate,
        state.selectedAction,
        state.selectedEntityType,
        state.selectedUserId,
        selectedModule,
        selectedSort
    ) {
        mutableStateOf(state.toOwnerAuditFilterDraft(selectedModule, selectedSort, today))
    }
    var showDatePicker by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= AUDIT_FILTER_TABLET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Filter aktivitas",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "audit-filter-sheet",
            closeTestTag = "audit-filter-close",
            maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
            footer = {
                FilterFooter(
                    isTablet = isTablet,
                    resetTestTag = "audit-filter-reset",
                    applyTestTag = "audit-filter-done",
                    onReset = {
                        draft = OwnerAuditFilterDraftState(
                            preset = "Semua",
                            startDate = null,
                            endDate = null,
                            actionFilter = null,
                            entityTypeFilter = null,
                            userIdFilter = null,
                            moduleFilter = AuditModuleFilter.ALL,
                            sortOrder = AuditSortOrder.NEWEST
                        )
                    },
                    onApply = {
                        val appliedPreset = if (draft.preset == "Kustom") null else draft.preset
                        val startStr = if (draft.preset == "Semua") null else draft.startDate?.toString()
                        val endStr = if (draft.preset == "Semua") null else draft.endDate?.toString()
                        if (onApplyExtendedFilter != null) {
                            onApplyExtendedFilter(
                                draft.actionFilter,
                                draft.entityTypeFilter,
                                draft.userIdFilter,
                                appliedPreset,
                                startStr,
                                endStr,
                                draft.moduleFilter,
                                draft.sortOrder,
                            )
                        } else {
                            onApplyFilter(
                                draft.actionFilter,
                                appliedPreset,
                                startStr,
                                endStr,
                                draft.moduleFilter,
                                draft.sortOrder
                            )
                        }
                    }
                )
            }
        ) {
            OwnerAuditFilterFormBody(
                draft = draft,
                availableUsers = state.availableUsers,
                isTablet = isTablet,
                today = today,
                onDraftChange = { draft = it },
                onOpenDatePicker = { showDatePicker = true }
            )
        }
    }

    if (showDatePicker) {
        HistoryDatePickerDialog(
            currentDate = (draft.startDate ?: today).toString(),
            initialMode = when (draft.preset) {
                "30 hari" -> "Bulan"
                "7 hari" -> "Minggu"
                else -> "Hari"
            },
            onDismiss = { showDatePicker = false },
            onConfirmRange = { newStartStr, newEndStr, _ ->
                draft = draft.copy(
                    preset = "Kustom",
                    startDate = LocalDate.parse(newStartStr),
                    endDate = LocalDate.parse(newEndStr)
                )
                showDatePicker = false
            },
            onConfirm = { singleDateStr ->
                val date = LocalDate.parse(singleDateStr)
                draft = draft.copy(
                    preset = "Kustom",
                    startDate = date,
                    endDate = date
                )
                showDatePicker = false
            }
        )
    }
}

@Composable
private fun OwnerAuditFilterFormBody(
    draft: OwnerAuditFilterDraftState,
    availableUsers: List<com.tbterminal.app.ui.audit.AuditActorFilterOption>,
    isTablet: Boolean,
    today: LocalDate,
    onDraftChange: (OwnerAuditFilterDraftState) -> Unit,
    onOpenDatePicker: () -> Unit
) {
    val sectionSpacing = if (isTablet) 24.dp else 28.dp
    val isCustomDate = draft.preset.equals("Kustom", ignoreCase = true)
    val customDateLabel = remember(isCustomDate, draft.startDate, draft.endDate) {
        if (isCustomDate) {
            formatSalesFilterCustomDateLabel(draft.startDate, draft.endDate)
        } else {
            "Pilih tanggal"
        }
    }

    FilterSection(
        label = "Periode",
        options = listOf(
            SalesFilterChipOption(
                id = "Hari ini",
                label = "Hari ini",
                selected = draft.preset.equals("Hari ini", ignoreCase = true),
                testTag = "audit-filter-period-today",
                onClick = {
                    onDraftChange(draft.copy(preset = "Hari ini", startDate = today, endDate = today))
                }
            ),
            SalesFilterChipOption(
                id = "7 hari",
                label = "7 hari",
                selected = draft.preset.equals("7 hari", ignoreCase = true),
                testTag = "audit-filter-period-7d",
                onClick = {
                    onDraftChange(
                        draft.copy(
                            preset = "7 hari",
                            startDate = today.minusDays(6),
                            endDate = today
                        )
                    )
                }
            ),
            SalesFilterChipOption(
                id = "30 hari",
                label = "30 hari",
                selected = draft.preset.equals("30 hari", ignoreCase = true),
                testTag = "audit-filter-period-30d",
                onClick = {
                    onDraftChange(
                        draft.copy(
                            preset = "30 hari",
                            startDate = today.minusDays(29),
                            endDate = today
                        )
                    )
                }
            ),
            SalesFilterChipOption(
                id = "Semua",
                label = "Semua",
                selected = draft.preset.equals("Semua", ignoreCase = true),
                testTag = "audit-filter-period-all",
                onClick = {
                    onDraftChange(draft.copy(preset = "Semua", startDate = null, endDate = null))
                }
            ),
            SalesFilterChipOption(
                id = "Kustom",
                label = customDateLabel,
                selected = isCustomDate,
                span = 2,
                icon = OwnerIcons.CalendarRange,
                testTag = "audit-filter-custom-date",
                onClick = onOpenDatePicker
            )
        )
    )

    Spacer(modifier = Modifier.height(sectionSpacing))

    FilterSection(
        label = "Jenis aksi",
        columns = 2,
        options = listOf(
            SalesFilterChipOption(
                id = "all",
                label = "Semua aksi",
                selected = draft.actionFilter == null,
                testTag = "audit-filter-action-all",
                onClick = { onDraftChange(draft.copy(actionFilter = null)) }
            ),
            SalesFilterChipOption(
                id = "INSERT",
                label = "Tambah data",
                selected = draft.actionFilter.equals("INSERT", ignoreCase = true),
                testTag = "audit-filter-action-insert",
                onClick = { onDraftChange(draft.copy(actionFilter = "INSERT")) }
            ),
            SalesFilterChipOption(
                id = "UPDATE",
                label = "Ubah data",
                selected = draft.actionFilter.equals("UPDATE", ignoreCase = true),
                testTag = "audit-filter-action-update",
                onClick = { onDraftChange(draft.copy(actionFilter = "UPDATE")) }
            ),
            SalesFilterChipOption(
                id = "DELETE",
                label = "Nonaktif / batal",
                selected = draft.actionFilter.equals("DELETE", ignoreCase = true),
                testTag = "audit-filter-action-delete",
                onClick = { onDraftChange(draft.copy(actionFilter = "DELETE")) }
            )
        )
    )

    Spacer(modifier = Modifier.height(sectionSpacing))

    FilterSection(
        label = "Modul",
        columns = 3,
        options = AuditModuleFilter.entries.map { module ->
            SalesFilterChipOption(
                id = module.name,
                label = module.shortChipLabel,
                selected = draft.moduleFilter == module,
                testTag = "audit-filter-module-${module.name}",
                onClick = { onDraftChange(draft.copy(moduleFilter = module)) }
            )
        }
    )

    Spacer(modifier = Modifier.height(sectionSpacing))

    FilterSection(
        label = "Urutkan",
        columns = 2,
        options = AuditSortOrder.entries.map { order ->
            SalesFilterChipOption(
                id = order.name,
                label = order.label,
                selected = draft.sortOrder == order,
                testTag = "audit-filter-sort-${order.name}",
                onClick = { onDraftChange(draft.copy(sortOrder = order)) }
            )
        }
    )

    Spacer(modifier = Modifier.height(sectionSpacing))

    FilterSection(
        label = "Entitas server",
        columns = 3,
        options = listOf(
            null to "Semua",
            "TERMINAL" to "Terminal",
            "MEMBER" to "Anggota",
            "SETTINGS" to "Pengaturan",
            "OUTLET" to "Outlet",
            "PRODUCT" to "Produk",
        ).map { (code, label) ->
            SalesFilterChipOption(
                id = code ?: "all_entity",
                label = label,
                selected = draft.entityTypeFilter == code,
                testTag = "audit-filter-entity-${code ?: "all"}",
                onClick = { onDraftChange(draft.copy(entityTypeFilter = code)) },
            )
        }
    )

    if (availableUsers.isNotEmpty()) {
        Spacer(modifier = Modifier.height(sectionSpacing))

        FilterSection(
            label = "Pengguna",
            columns = 2,
            options = (listOf(
                SalesFilterChipOption(
                    id = "all_users",
                    label = "Semua pengguna",
                    selected = draft.userIdFilter == null,
                    testTag = "audit-filter-user-all",
                    onClick = { onDraftChange(draft.copy(userIdFilter = null)) },
                )
            ) + availableUsers.take(9).map { user ->
                SalesFilterChipOption(
                    id = user.userId,
                    label = user.label,
                    selected = draft.userIdFilter == user.userId,
                    testTag = "audit-filter-user-${user.userId}",
                    onClick = { onDraftChange(draft.copy(userIdFilter = user.userId)) },
                )
            })
        )
    }
}

@Preview(
    name = "Filter Riwayat Aktivitas - Ponsel (390x844)",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerRiwayatAktivitasFilterModalPhonePreview() {
    TbterminalappTheme {
        OwnerRiwayatAktivitasFilterModal(
            state = AdminOperationalAuditUiState(selectedPreset = "7 hari", selectedAction = "UPDATE"),
            selectedModule = AuditModuleFilter.STOCK,
            selectedSort = AuditSortOrder.NEWEST,
            onDismiss = {},
            onApplyFilter = { _, _, _, _, _, _ -> }
        )
    }
}
