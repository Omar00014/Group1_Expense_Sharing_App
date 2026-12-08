package com.example.payment_app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.payment_app.data.model.Receipt
import com.example.payment_app.data.model.ReceiptExpense
import com.example.payment_app.data.model.ReceiptFileType
import com.example.payment_app.data.repository.ReceiptRepository
import com.example.payment_app.data.repository.SupabaseReceiptRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReceiptUiState(
    val expense: ReceiptExpense? = null,
    val receipt: Receipt? = null,
    val showRemoveConfirmation: Boolean = false,
)

class ReceiptViewModel(
    private val expenseId: String,
    private val repository: ReceiptRepository = SupabaseReceiptRepository(),
    fallbackExpense: ReceiptExpense? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReceiptUiState(expense = fallbackExpense))
    val uiState: StateFlow<ReceiptUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val loadedExpense = runCatching { repository.expense(expenseId) }.getOrNull() ?: fallbackExpense
            val loadedReceipt = runCatching { repository.receipt(expenseId) }.getOrNull()
            _uiState.update { it.copy(expense = loadedExpense, receipt = loadedReceipt) }
        }
    }

    fun onReceiptPicked(fileUri: String, fileName: String, mimeType: String?, bytes: ByteArray? = null) {
        val fileType = if (mimeType == "application/pdf") ReceiptFileType.PDF else ReceiptFileType.IMAGE
        val localReceipt = Receipt(
            fileName = fileName,
            fileType = fileType,
            fileUri = fileUri,
        )
        _uiState.update { it.copy(receipt = localReceipt) }
        if (bytes != null) {
            viewModelScope.launch {
                repository.uploadReceipt(expenseId, fileName, fileType, bytes)
                    .onSuccess { uploaded -> _uiState.update { it.copy(receipt = uploaded) } }
            }
        }
    }

    fun onRemoveClick() {
        _uiState.update { it.copy(showRemoveConfirmation = true) }
    }

    fun onRemoveConfirmed() {
        _uiState.update { it.copy(receipt = null, showRemoveConfirmation = false) }
        viewModelScope.launch {
            repository.removeReceipt(expenseId)
        }
    }

    fun onRemoveDismissed() {
        _uiState.update { it.copy(showRemoveConfirmation = false) }
    }
}
