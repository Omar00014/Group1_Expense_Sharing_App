package com.example.payment_app

import com.example.payment_app.data.model.Receipt
import com.example.payment_app.data.model.ReceiptExpense
import com.example.payment_app.data.model.ReceiptFileType
import com.example.payment_app.data.model.ReceiptLineItem
import com.example.payment_app.data.repository.ReceiptRepository
import com.example.payment_app.ui.screens.receipt.ReceiptRoutes
import com.example.payment_app.ui.viewmodel.ReceiptViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class StubReceiptRepository : ReceiptRepository {
    private val dinnerReceipt = Receipt(
        fileName = "Dinner receipt",
        fileType = ReceiptFileType.PDF,
        merchant = "Northside Bistro",
        dateLabel = "12 Mar 2026",
        lineItems = listOf(
            ReceiptLineItem("Starter", 1_400),
            ReceiptLineItem("Main course", 4_200),
            ReceiptLineItem("Drinks", 1_800),
            ReceiptLineItem("Tip", 1_400),
        ),
    )

    private val expenses = mapOf(
        "e1" to ReceiptExpense("e1", "Dinner", "Weekend Trip", 8_800, "Alex Taylor", 4),
        "e2" to ReceiptExpense("e2", "Groceries", "Apartment", 4_350, "Jordan", 3),
        "a1" to ReceiptExpense("a1", "Dinner", "Weekend Trip", 8_800, "Jordan", 4),
        "a2" to ReceiptExpense("a2", "Groceries", "Apartment", 4_350, "You", 3),
    )

    private val receipts = mapOf("e1" to dinnerReceipt, "a1" to dinnerReceipt)

    override suspend fun expense(expenseId: String): ReceiptExpense? = expenses[expenseId]
    override suspend fun receipt(expenseId: String): Receipt? = receipts[expenseId]
    override suspend fun uploadReceipt(
        expenseId: String,
        fileName: String,
        fileType: ReceiptFileType,
        bytes: ByteArray,
    ): Result<Receipt> = Result.success(Receipt(fileName, fileType))
    override suspend fun removeReceipt(expenseId: String): Result<Unit> = Result.success(Unit)
}

@OptIn(ExperimentalCoroutinesApi::class)
class ReceiptViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = StubReceiptRepository()

    @Test
    fun loadsExpenseAndSampleReceipt() = runTest {
        val vm = ReceiptViewModel("a1", repository)
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals("Dinner", state.expense?.title)
        val receipt = assertNotNullAndGet(state.receipt)
        assertEquals(8_800L, receipt.lineItemsTotalCents)
    }

    @Test
    fun expenseWithoutReceipt_hasNoReceipt() = runTest {
        val vm = ReceiptViewModel("a2", repository)
        advanceUntilIdle()
        val state = vm.uiState.value
        assertNotNull(state.expense)
        assertNull(state.receipt)
    }

    @Test
    fun unknownId_usesFallbackExpense() = runTest {
        val added = ReceiptExpense("new_expense", "Taxi", "Weekend Trip", 2_000, "Jordan", 4)
        val vm = ReceiptViewModel("new_expense", repository, fallbackExpense = added)
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals("Taxi", state.expense?.title)
        assertNull(state.receipt)
    }

    @Test
    fun unknownExpense_hasNoExpense() = runTest {
        val vm = ReceiptViewModel("does-not-exist", repository)
        advanceUntilIdle()
        assertNull(vm.uiState.value.expense)
    }

    @Test
    fun pickingAFile_attachesOrReplacesTheReceipt() = runTest {
        val viewModel = ReceiptViewModel("a2", repository)
        advanceUntilIdle()

        viewModel.onReceiptPicked("content://files/groceries.pdf", "groceries.pdf", "application/pdf")
        val pdf = assertNotNullAndGet(viewModel.uiState.value.receipt)
        assertEquals("groceries.pdf", pdf.fileName)
        assertEquals(ReceiptFileType.PDF, pdf.fileType)
        assertEquals("content://files/groceries.pdf", pdf.fileUri)

        viewModel.onReceiptPicked("content://files/photo.jpg", "photo.jpg", "image/jpeg")
        val image = assertNotNullAndGet(viewModel.uiState.value.receipt)
        assertEquals("photo.jpg", image.fileName)
        assertEquals(ReceiptFileType.IMAGE, image.fileType)
    }

    @Test
    fun remove_asksForConfirmationFirst() = runTest {
        val viewModel = ReceiptViewModel("a1", repository)
        advanceUntilIdle()

        viewModel.onRemoveClick()
        assertTrue(viewModel.uiState.value.showRemoveConfirmation)
        assertNotNull(viewModel.uiState.value.receipt)

        viewModel.onRemoveDismissed()
        assertFalse(viewModel.uiState.value.showRemoveConfirmation)
        assertNotNull(viewModel.uiState.value.receipt)

        viewModel.onRemoveClick()
        viewModel.onRemoveConfirmed()
        assertFalse(viewModel.uiState.value.showRemoveConfirmation)
        assertNull(viewModel.uiState.value.receipt)
    }

    private fun <T> assertNotNullAndGet(value: T?): T {
        assertNotNull(value)
        return value!!
    }
}

class ReceiptRoutesTest {
    @Test
    fun forExpense_fillsInTheExpenseId() {
        assertEquals("receipt/a1", ReceiptRoutes.forExpense("a1"))
    }
}
