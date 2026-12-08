package com.example.payment_app

import com.example.payment_app.data.model.ActivityEntry
import com.example.payment_app.data.model.ActivityType
import com.example.payment_app.data.model.AppNotification
import com.example.payment_app.data.model.NotificationKind
import com.example.payment_app.data.repository.OverviewRepository
import com.example.payment_app.ui.components.countLabel
import com.example.payment_app.ui.components.formatMoney
import com.example.payment_app.ui.components.greetingForHour
import com.example.payment_app.ui.components.netBalanceCents
import com.example.payment_app.ui.components.toCents
import com.example.payment_app.ui.screens.groups.GroupSummary
import com.example.payment_app.ui.viewmodel.ActivityTypeFilter
import com.example.payment_app.ui.viewmodel.ActivityViewModel
import com.example.payment_app.ui.viewmodel.HomeViewModel
import com.example.payment_app.ui.viewmodel.NotificationsViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class StubOverviewRepository : OverviewRepository {
    override suspend fun currentUserFirstName(): String = "Alex"

    override suspend fun activity(): List<ActivityEntry> = listOf(
        ActivityEntry("a1", ActivityType.EXPENSE, "Jordan", "Jordan paid Dinner", "1", "Weekend Trip", "split 4 ways", 8_800L, "Today"),
        ActivityEntry("a2", ActivityType.EXPENSE, "You", "You paid Groceries", "2", "Apartment", "split 3 ways", 4_350L, "Yesterday"),
        ActivityEntry("a3", ActivityType.SETTLEMENT, "Sam", "Sam settled up with you", "1", "Weekend Trip", "settled", 2_200L, "2d ago"),
        ActivityEntry("a4", ActivityType.EXPENSE, "Maya", "Maya paid Internet", "2", "Apartment", "split 3 ways", 3_000L, "3d ago"),
    )

    override suspend fun notifications(): List<AppNotification> = listOf(
        AppNotification("n1", NotificationKind.NEW_EXPENSE, "Jordan added Dinner", "Weekend Trip", 8_800L, "2m ago", isRead = false),
        AppNotification("n2", NotificationKind.PAYMENT_DUE, "Pay Maya", "Apartment", 1_450L, "Today", isRead = false),
        AppNotification("n3", NotificationKind.SETTLEMENT, "Sam settled with you", "Weekend Trip", 2_200L, "2d ago", isRead = true),
    )

    override suspend fun markNotificationsAsRead(ids: List<String>) = Unit
}

class FormattingTest {
    @Test
    fun formatMoney_formatsCentsWithTwoDecimals() {
        assertEquals("$47.50", formatMoney(4_750))
        assertEquals("$0.05", formatMoney(5))
        assertEquals("$0.00", formatMoney(0))
        assertEquals("$1,234.56", formatMoney(123_456))
    }

    @Test
    fun formatMoney_addsSigns() {
        assertEquals("+$62.00", formatMoney(6_200, showPlusSign = true))
        assertEquals("-$14.50", formatMoney(-1_450, showPlusSign = true))
        assertEquals("-$14.50", formatMoney(-1_450))
        assertEquals("$0.00", formatMoney(0, showPlusSign = true))
    }

    @Test
    fun formatMoney_usesGivenCurrencySymbol() {
        assertEquals("€10.00", formatMoney(1_000, currencySymbol = "€"))
    }

    @Test
    fun countLabel_pluralises() {
        assertEquals("1 member", countLabel(1, "member"))
        assertEquals("4 members", countLabel(4, "member"))
        assertEquals("0 expenses", countLabel(0, "expense"))
    }

    @Test
    fun greetingForHour_coversWholeDay() {
        assertEquals("Good morning", greetingForHour(5))
        assertEquals("Good morning", greetingForHour(11))
        assertEquals("Good afternoon", greetingForHour(12))
        assertEquals("Good evening", greetingForHour(18))
        assertEquals("Good evening", greetingForHour(2))
    }
}

class GroupBalanceTest {
    @Test
    fun toCents_roundsToWholeCents() {
        assertEquals(6_200L, 62.0.toCents())
        assertEquals(-1_450L, (-14.5).toCents())
        assertEquals(10L, 0.1.toCents())
    }

    @Test
    fun netBalance_isSumOfGroupBalances() {
        val groups = listOf(
            GroupSummary("1", "Weekend Trip", "4 members", 6_200L),
            GroupSummary("2", "Apartment", "3 members", -1_450L),
        )
        assertEquals(4_750L, netBalanceCents(groups))
        assertEquals(0L, netBalanceCents(emptyList()))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun greetingAndName() = runTest {
        val vm = HomeViewModel(StubOverviewRepository(), currentHour = { 9 })
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals("Good morning", state.greeting)
        assertEquals("Alex", state.userFirstName)
    }

    @Test
    fun recentActivity_isLimited() = runTest {
        val vm = HomeViewModel(StubOverviewRepository(), currentHour = { 9 })
        advanceUntilIdle()
        assertEquals(HomeViewModel.RECENT_ACTIVITY_LIMIT, vm.uiState.value.recentActivity.size)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ActivityViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = StubOverviewRepository()

    @Test
    fun startsWithAllEntries() = runTest {
        val vm = ActivityViewModel(repository)
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(ActivityTypeFilter.ALL, state.typeFilter)
        assertEquals(4, state.entries.size)
    }

    @Test
    fun typeFilter_showsOnlyMatchingEntries() = runTest {
        val viewModel = ActivityViewModel(repository)
        advanceUntilIdle()

        viewModel.onTypeFilterChange(ActivityTypeFilter.SETTLEMENTS)
        val settlements = viewModel.uiState.value.entries
        assertTrue(settlements.isNotEmpty())
        assertTrue(settlements.all { it.type == ActivityType.SETTLEMENT })

        viewModel.onTypeFilterChange(ActivityTypeFilter.EXPENSES)
        assertTrue(viewModel.uiState.value.entries.all { it.type == ActivityType.EXPENSE })
    }

    @Test
    fun groupAndTypeFilters_combine() = runTest {
        val viewModel = ActivityViewModel(repository)
        advanceUntilIdle()
        viewModel.onTypeFilterChange(ActivityTypeFilter.EXPENSES)
        viewModel.onGroupFilterChange("2")

        val state = viewModel.uiState.value
        assertTrue(state.entries.isNotEmpty())
        assertTrue(state.entries.all { it.groupId == "2" && it.type == ActivityType.EXPENSE })

        viewModel.onGroupFilterChange(null)
        assertEquals(ActivityTypeFilter.EXPENSES, viewModel.uiState.value.typeFilter)
        assertEquals(3, viewModel.uiState.value.entries.size)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun startsWithUnreadNotifications() = runTest {
        val vm = NotificationsViewModel(StubOverviewRepository())
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(2, state.unread.size)
        assertEquals(1, state.read.size)
    }

    @Test
    fun markAllAsRead_clearsUnread() = runTest {
        val viewModel = NotificationsViewModel(StubOverviewRepository())
        advanceUntilIdle()
        viewModel.markAllAsRead()
        assertTrue(viewModel.uiState.value.unread.isEmpty())
        assertEquals(3, viewModel.uiState.value.read.size)
    }

    @Test
    fun markAsRead_onlyAffectsThatNotification() = runTest {
        val viewModel = NotificationsViewModel(StubOverviewRepository())
        advanceUntilIdle()
        viewModel.markAsRead("n1")
        val state = viewModel.uiState.value
        assertEquals(listOf("n2"), state.unread.map { it.id })
    }
}
