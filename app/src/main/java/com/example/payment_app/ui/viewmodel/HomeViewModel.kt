package com.example.payment_app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.payment_app.data.model.ActivityEntry
import com.example.payment_app.data.repository.OverviewRepository
import com.example.payment_app.data.repository.SupabaseOverviewRepository
import com.example.payment_app.ui.components.greetingForHour
import java.util.Calendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val greeting: String,
    val userFirstName: String = "",
    val recentActivity: List<ActivityEntry> = emptyList(),
)

class HomeViewModel(
    private val repository: OverviewRepository = SupabaseOverviewRepository(),
    private val currentHour: () -> Int = { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) },
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HomeUiState(greeting = greetingForHour(currentHour()))
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val firstName = runCatching { repository.currentUserFirstName() }.getOrDefault("")
            val activity = runCatching { repository.activity().take(RECENT_ACTIVITY_LIMIT) }.getOrDefault(emptyList())
            _uiState.update {
                it.copy(
                    greeting = greetingForHour(currentHour()),
                    userFirstName = firstName,
                    recentActivity = activity,
                )
            }
        }
    }

    companion object {
        const val RECENT_ACTIVITY_LIMIT = 3

        suspend fun buildState(repository: OverviewRepository, hour: Int): HomeUiState =
            HomeUiState(
                greeting = greetingForHour(hour),
                userFirstName = repository.currentUserFirstName(),
                recentActivity = repository.activity().take(RECENT_ACTIVITY_LIMIT),
            )
    }
}
