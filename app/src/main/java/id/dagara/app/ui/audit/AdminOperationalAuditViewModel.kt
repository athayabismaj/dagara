package id.dagara.app.ui.audit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.model.AuditLogItem
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.getAllUsers
import id.dagara.app.data.repository.v1.AuditLogRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private val AuditWibZone = ZoneId.of("Asia/Jakarta")

data class AuditActorFilterOption(
    val userId: String,
    val label: String,
)

data class AdminOperationalAuditUiState(
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val logs: List<AuditLogItem> = emptyList(),
    val error: String? = null,
    val loadMoreError: String? = null,
    val currentPage: Int = 1,
    val totalPages: Int = 1,
    val totalLogs: Long = 0L,
    val limit: Int = 20,
    val searchQuery: String = "",
    val selectedAction: String? = null,
    val selectedEntityType: String? = null,
    val selectedUserId: String? = null,
    val availableUsers: List<AuditActorFilterOption> = emptyList(),
    val selectedDate: String = todayIso(),
    val startDate: String = todayIso(),
    val endDate: String = todayIso(),
    val selectedPreset: String? = "Hari ini"
)

class AdminOperationalAuditViewModel(
    private val auditLogRepository: AuditLogRepository,
    private val userRepository: UserRepository? = null,
    initialEntityType: String? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AdminOperationalAuditUiState(
            selectedEntityType = initialEntityType?.trim()?.takeIf { it.isNotEmpty() },
            selectedPreset = if (!initialEntityType.isNullOrBlank()) "Semua" else "Hari ini",
        )
    )
    val uiState: StateFlow<AdminOperationalAuditUiState> = _uiState.asStateFlow()

    init {
        loadUsersForFilter()
        loadLogs()
    }

    private fun loadUsersForFilter() {
        val repo = userRepository ?: return
        viewModelScope.launch {
            val res = repo.getAllUsers()
            if (res is RepositoryResult.Success) {
                val options = res.data.rows
                    .mapNotNull { user ->
                        val uid = user.userId.ifBlank { user.id }.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        AuditActorFilterOption(
                            userId = uid,
                            label = user.name.ifBlank { user.username },
                        )
                    }
                    .distinctBy { it.userId }
                _uiState.update { it.copy(availableUsers = options) }
            }
        }
    }

    fun loadLogs(page: Int = _uiState.value.currentPage, action: String? = _uiState.value.selectedAction) {
        fetchLogs(page = page.coerceAtLeast(1), action = action, append = false)
    }

    fun refresh() = fetchLogs(page = 1, action = _uiState.value.selectedAction, append = false)

    fun loadNextPage() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || state.currentPage >= state.totalPages) return
        fetchLogs(page = state.currentPage + 1, action = state.selectedAction, append = true)
    }

    fun retryLoadMore(page: Int) {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore) return
        fetchLogs(page = page.coerceAtLeast(2), action = state.selectedAction, append = true)
    }

    fun clearError() {
        _uiState.update { it.copy(error = null, loadMoreError = null) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setActionFilter(action: String?) {
        fetchLogs(page = 1, action = action, append = false)
    }

    fun applyFilter(
        action: String?,
        startDate: String?,
        endDate: String?,
        preset: String?
    ) = applyFilter(
        action = action,
        entityType = _uiState.value.selectedEntityType,
        userId = _uiState.value.selectedUserId,
        startDate = startDate,
        endDate = endDate,
        preset = preset,
    )

    fun applyFilter(
        action: String?,
        entityType: String?,
        userId: String?,
        startDate: String?,
        endDate: String?,
        preset: String?,
    ) {
        val today = todayIso()
        val resolvedStart = startDate ?: today
        val resolvedEnd = endDate ?: resolvedStart
        _uiState.update {
            it.copy(
                selectedAction = action,
                selectedEntityType = entityType?.trim()?.takeIf { e -> e.isNotEmpty() },
                selectedUserId = userId?.trim()?.takeIf { u -> u.isNotEmpty() },
                selectedDate = resolvedEnd,
                startDate = resolvedStart,
                endDate = resolvedEnd,
                selectedPreset = preset,
                currentPage = 1
            )
        }
        fetchLogs(page = 1, action = action, append = false)
    }

    fun setDate(date: String?) {
        val resolvedDate = date ?: todayIso()
        _uiState.update {
            it.copy(
                selectedDate = resolvedDate,
                startDate = resolvedDate,
                endDate = resolvedDate,
                selectedPreset = if (date == null) "Hari ini" else null,
                currentPage = 1
            )
        }
        fetchLogs(page = 1, action = _uiState.value.selectedAction, append = false)
    }

    fun setDatePreset(preset: String) {
        val today = LocalDate.now(AuditWibZone)
        val start = when (preset) {
            "7 hari" -> today.minusDays(6)
            "30 hari" -> today.minusDays(29)
            else -> today
        }
        setDateRange(start, today, preset)
    }

    fun previousDate() {
        shiftRange(-1)
    }

    fun nextDate() {
        val (_, endDate) = currentDateRange()
        if (endDate >= LocalDate.now(AuditWibZone)) return
        shiftRange(1)
    }

    private fun fetchLogs(page: Int, action: String?, append: Boolean) {
        _uiState.update {
            if (append) {
                it.copy(isLoadingMore = true, loadMoreError = null, selectedAction = action)
            } else {
                it.copy(
                    isLoading = true,
                    isLoadingMore = false,
                    error = null,
                    loadMoreError = null,
                    selectedAction = action,
                    currentPage = page
                )
            }
        }
        viewModelScope.launch {
            val state = _uiState.value
            val queryAllDates = state.selectedPreset.equals("Semua", ignoreCase = true)
            val queryStartDate = if (queryAllDates) null else state.startDate
            val queryEndDate = if (queryAllDates) null else state.endDate
            when (
                val result = auditLogRepository.getAuditLogs(
                    page = page,
                    limit = state.limit,
                    action = action,
                    entityType = state.selectedEntityType,
                    userId = state.selectedUserId,
                    startDate = queryStartDate,
                    endDate = queryEndDate,
                )
            ) {
                is RepositoryResult.Success -> {
                    val pageData = result.data
                    val operationalLogs = pageData.data
                        .filter(AuditLogItem::isOperationalAudit)
                        .filter { log ->
                            queryAllDates ||
                                state.selectedPreset != null ||
                                log.isInsideDateRange(state.startDate, state.endDate)
                        }

                    _uiState.update { current ->
                        val merged = if (append) {
                            (current.logs + operationalLogs).distinctBy { it.id }
                        } else {
                            operationalLogs
                        }
                        val serverTotal = pageData.total
                        current.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            logs = merged,
                            currentPage = pageData.page.coerceAtLeast(1),
                            totalPages = pageData.totalPages.coerceAtLeast(1),
                            totalLogs = if (merged.isEmpty()) 0L else maxOf(serverTotal, merged.size.toLong()),
                            selectedAction = action,
                            error = null,
                            loadMoreError = null
                        )
                    }
                }
                is RepositoryResult.Error -> {
                    val message = result.message.ifBlank { "Terjadi kesalahan saat memuat log audit" }
                    _uiState.update {
                        if (append) {
                            it.copy(isLoadingMore = false, loadMoreError = message)
                        } else {
                            it.copy(isLoading = false, isLoadingMore = false, error = message)
                        }
                    }
                }
                is RepositoryResult.Exception -> {
                    val message = result.throwable.message ?: "Terjadi kesalahan saat memuat log audit"
                    _uiState.update {
                        if (append) {
                            it.copy(isLoadingMore = false, loadMoreError = message)
                        } else {
                            it.copy(isLoading = false, isLoadingMore = false, error = message)
                        }
                    }
                }
            }
        }
    }

    private fun setDateRange(startDate: LocalDate, endDate: LocalDate, preset: String?) {
        _uiState.update {
            it.copy(
                selectedDate = endDate.toString(),
                startDate = startDate.toString(),
                endDate = endDate.toString(),
                selectedPreset = preset,
                currentPage = 1
            )
        }
        fetchLogs(page = 1, action = _uiState.value.selectedAction, append = false)
    }

    private fun shiftRange(direction: Int) {
        val (startDate, endDate) = currentDateRange()
        val today = LocalDate.now(AuditWibZone)
        val rangeLength = ChronoUnit.DAYS.between(startDate, endDate).coerceAtLeast(0) + 1
        val shiftedStart = startDate.plusDays(rangeLength * direction)
        val shiftedEnd = endDate.plusDays(rangeLength * direction)

        if (direction > 0 && shiftedEnd > today) {
            setDateRange(today.minusDays(rangeLength - 1), today, null)
        } else {
            setDateRange(shiftedStart, shiftedEnd, null)
        }
    }

    private fun currentDateRange(): Pair<LocalDate, LocalDate> {
        val state = _uiState.value
        return LocalDate.parse(state.startDate) to LocalDate.parse(state.endDate)
    }

    companion object {
        fun factory(
            repository: AuditLogRepository,
            userRepository: UserRepository? = null,
            initialEntityType: String? = null,
        ): androidx.lifecycle.ViewModelProvider.Factory =
            object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                    return AdminOperationalAuditViewModel(
                        auditLogRepository = repository,
                        userRepository = userRepository,
                        initialEntityType = initialEntityType,
                    ) as T
                }
            }
    }
}

fun AdminOperationalAuditUiState.dateRangeLabel(): String {
    if (selectedPreset.equals("Semua", ignoreCase = true)) {
        return "Semua periode"
    }
    return if (startDate == endDate) {
        startDate.toDisplayDate()
    } else {
        "${startDate.toDisplayDate()} - ${endDate.toDisplayDate()}"
    }
}

private fun AuditLogItem.isInsideDateRange(startDate: String, endDate: String): Boolean {
    val localDate = parseAuditLocalDate(createdAt) ?: return true
    return !localDate.isBefore(LocalDate.parse(startDate)) && !localDate.isAfter(LocalDate.parse(endDate))
}

private fun parseAuditLocalDate(raw: String): LocalDate? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    return runCatching { OffsetDateTime.parse(trimmed).atZoneSameInstant(AuditWibZone).toLocalDate() }.getOrNull()
        ?: runCatching { Instant.parse(trimmed).atZone(AuditWibZone).toLocalDate() }.getOrNull()
        ?: runCatching { LocalDateTime.parse(trimmed).toLocalDate() }.getOrNull()
        ?: runCatching { LocalDate.parse(trimmed.take(10)) }.getOrNull()
}

private fun String.toDisplayDate(): String {
    return runCatching { LocalDate.parse(this).format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy", java.util.Locale.forLanguageTag("id-ID"))) }
        .getOrDefault(this)
}

private fun todayIso(): String = LocalDate.now(AuditWibZone).toString()
