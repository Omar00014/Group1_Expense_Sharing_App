package com.example.payment_app

import com.example.payment_app.data.model.ActivityEntry
import com.example.payment_app.data.model.AppNotification
import com.example.payment_app.data.model.NotificationKind
import com.example.payment_app.data.remote.DEFAULT_REQUEST_TIMEOUT_MS
import com.example.payment_app.data.remote.safeRequest
import com.example.payment_app.data.repository.OverviewRepository
import com.example.payment_app.ui.viewmodel.NotificationsViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

private class TestOverviewRepo(
    private val onMarkRead: suspend (List<String>) -> Unit = {},
) : OverviewRepository {
    override suspend fun currentUserFirstName(): String = "Alex"
    override suspend fun activity(): List<ActivityEntry> = emptyList()
    override suspend fun notifications(): List<AppNotification> = listOf(
        AppNotification("n1", NotificationKind.NEW_EXPENSE, "Dinner", "Trip", 8800L, "Today", isRead = false),
        AppNotification("n2", NotificationKind.PAYMENT_DUE, "Pay", "Apt", 1450L, "Today", isRead = false),
    )
    override suspend fun markNotificationsAsRead(ids: List<String>) = onMarkRead(ids)
}

@OptIn(ExperimentalCoroutinesApi::class)
class FailedRequestTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private val dispatcher get() = mainDispatcherRule.testDispatcher

    @Test
    fun failedRequest_doesNotCrash_andShowsMessage() = runTest(dispatcher) {
        var calls = 0
        val repo = TestOverviewRepo {
            calls++
            throw IOException("No network connection")
        }
        val vm = NotificationsViewModel(repo, dispatcher)
        advanceUntilIdle()

        vm.markAllAsRead()
        assertTrue(vm.uiState.value.unread.isEmpty())

        advanceUntilIdle()
        assertEquals(1, calls)
        assertEquals(NotificationsViewModel.REQUEST_FAILED_MESSAGE, vm.uiState.value.errorMessage)
    }

    @Test
    fun afterFailedRequest_appStaysUsable() = runTest(dispatcher) {
        var calls = 0
        val repo = TestOverviewRepo {
            calls++
            throw IOException("No network connection")
        }
        val vm = NotificationsViewModel(repo, dispatcher)
        advanceUntilIdle()

        vm.markAsRead("n1")
        advanceUntilIdle()
        vm.onErrorMessageShown()
        assertNull(vm.uiState.value.errorMessage)

        vm.markAsRead("n2")
        assertTrue(vm.uiState.value.unread.isEmpty())
        advanceUntilIdle()
        assertEquals(2, calls)
        assertEquals(NotificationsViewModel.REQUEST_FAILED_MESSAGE, vm.uiState.value.errorMessage)
    }

    @Test
    fun successfulRequest_showsNoMessage() = runTest(dispatcher) {
        val sent = mutableListOf<List<String>>()
        val vm = NotificationsViewModel(TestOverviewRepo { sent += it }, dispatcher)
        advanceUntilIdle()

        vm.markAllAsRead()
        advanceUntilIdle()

        assertEquals(listOf(listOf("n1", "n2")), sent)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun hangingServer_timesOut_andAppDidNotWait() = runTest(dispatcher) {
        val vm = NotificationsViewModel(TestOverviewRepo { awaitCancellation() }, dispatcher)
        advanceUntilIdle()

        vm.markAllAsRead()
        assertTrue(vm.uiState.value.unread.isEmpty())

        advanceTimeBy(DEFAULT_REQUEST_TIMEOUT_MS - 1)
        runCurrent()
        assertNull(vm.uiState.value.errorMessage)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(NotificationsViewModel.REQUEST_FAILED_MESSAGE, vm.uiState.value.errorMessage)
    }

    @Test
    fun safeRequest_turnsErrorsIntoFailures() = runTest(dispatcher) {
        assertEquals(42, safeRequest(dispatcher) { 42 }.getOrNull())
        assertTrue(safeRequest(dispatcher) { throw IOException("offline") }.isFailure)
        assertTrue(safeRequest(dispatcher) { throw IllegalStateException("server error") }.isFailure)
        assertTrue(safeRequest(dispatcher, timeoutMs = 1_000) { awaitCancellation() }.isFailure)
    }
}
