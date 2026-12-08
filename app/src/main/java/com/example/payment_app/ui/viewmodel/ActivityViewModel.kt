package com.example.payment_app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.payment_app.data.model.ActivityEntry
import com.example.payment_app.data.model.ActivityType
import com.example.payment_app.data.repository.OverviewRepository
import com.example.payment_app.data.repository.SupabaseOverviewRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ActivityTypeFilter(val label: String) {
    ALL("All"),
    EXPENSES("Expenses"),
    SETTLEMENTS("Settlements"),
}

data class ActivityUiState(
    val typeFilter: ActivityTypeFilter = ActivityTypeFilter.ALL,
    val groupFilterId: String? = null,
    val entries: List<ActivityEntry> = emptyList(),
    val isShowingCachedData: Boolean = false,
)

class ActivityViewModel(
    private val repository: OverviewRepository = SupabaseOverviewRepository(),
) : ViewModel() {

    private var allEntries: List<ActivityEntry> = emptyList()
    private val _uiState = MutableStateFlow(
        ActivityUiState(isShowingCachedData = repository.isShowingCachedData())
    )
    val uiState: StateFlow<ActivityUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            allEntries = runCatching { repository.activity() }.getOrDefault(emptyList())
            _uiState.update { state ->
                state.copy(
                    entries = filterEntries(allEntries, state.typeFilter, state.groupFilterId),
                    isShowingCachedData = repository.isShowingCachedData(),
                )
            }
        }
    }

    fun onTypeFilterChange(filter: ActivityTypeFilter) {
        _uiState.update { it.copy(typeFilter = filter, entries = filterEntries(allEntries, filter, it.groupFilterId)) }
    }

    fun onGroupFilterChange(groupId: String?) {
        _uiState.update { it.copy(groupFilterId = groupId, entries = filterEntries(allEntries, it.typeFilter, groupId)) }
    }

    companion object {
        fun filterEntries(
            entries: List<ActivityEntry>,
            typeFilter: ActivityTypeFilter,
            groupId: String?,
        ): List<ActivityEntry> = entries.filter { entry ->
            val typeMatches = when (typeFilter) {
                ActivityTypeFilter.ALL -> true
                ActivityTypeFilter.EXPENSES -> entry.type == ActivityType.EXPENSE
                ActivityTypeFilter.SETTLEMENTS -> entry.type == ActivityType.SETTLEMENT
            }
            typeMatches && (groupId == null || entry.groupId == groupId)
        }
    }
}
