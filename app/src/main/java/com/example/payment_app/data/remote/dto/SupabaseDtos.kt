package com.example.payment_app.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UserDto(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    val username: String = "",
    val email: String = "",
    @SerialName("default_currency") val defaultCurrency: String = "USD",
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

@Serializable
data class NotificationSettingsDto(
    @SerialName("user_id") val userId: String,
    @SerialName("new_expense_posted") val newExpensePosted: Boolean = true,
    @SerialName("expense_updates") val expenseUpdates: Boolean = true,
    @SerialName("payment_reminders") val paymentReminders: Boolean = true,
    @SerialName("push_notifications") val pushNotifications: Boolean = true,
    @SerialName("email_summaries") val emailSummaries: Boolean = false,
    @SerialName("background_sync") val backgroundSync: Boolean = true,
)

@Serializable
data class GroupDto(
    val id: String,
    val name: String,
    val description: String = "",
    @SerialName("created_by") val createdBy: String,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class GroupInsertDto(
    val name: String,
    val description: String = "",
    @SerialName("created_by") val createdBy: String,
)

@Serializable
data class GroupMemberDto(
    @SerialName("group_id") val groupId: String,
    @SerialName("user_id") val userId: String,
    val role: String = "MEMBER",
    @SerialName("joined_at") val joinedAt: String = "",
)

@Serializable
data class GroupMemberInsertDto(
    @SerialName("group_id") val groupId: String,
    @SerialName("user_id") val userId: String,
    val role: String = "MEMBER",
)

@Serializable
data class GroupMemberBalanceDto(
    @SerialName("group_id") val groupId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("net_balance_cents") val netBalanceCents: Long = 0L,
)

@Serializable
data class ExpenseDto(
    val id: String,
    @SerialName("group_id") val groupId: String,
    @SerialName("paid_by_user_id") val paidByUserId: String,
    val title: String,
    @SerialName("amount_cents") val amountCents: Long,
    val currency: String = "USD",
    @SerialName("split_type") val splitType: String = "EQUAL",
    @SerialName("expense_date") val expenseDate: String = "",
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class ExpenseInsertDto(
    @SerialName("group_id") val groupId: String,
    @SerialName("paid_by_user_id") val paidByUserId: String,
    val title: String,
    @SerialName("amount_cents") val amountCents: Long,
    val currency: String = "USD",
    @SerialName("split_type") val splitType: String = "EQUAL",
)

@Serializable
data class ExpenseSplitDto(
    val id: String,
    @SerialName("expense_id") val expenseId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("amount_cents") val amountCents: Long,
    @SerialName("is_selected") val isSelected: Boolean = true,
)

@Serializable
data class ExpenseSplitInsertDto(
    @SerialName("expense_id") val expenseId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("amount_cents") val amountCents: Long,
    @SerialName("is_selected") val isSelected: Boolean = true,
)

@Serializable
data class ReceiptDto(
    val id: String,
    @SerialName("expense_id") val expenseId: String,
    @SerialName("file_name") val fileName: String,
    @SerialName("file_type") val fileType: String,
    @SerialName("storage_path") val storagePath: String,
    val merchant: String? = null,
    @SerialName("receipt_date") val receiptDate: String? = null,
)

@Serializable
data class ReceiptInsertDto(
    @SerialName("expense_id") val expenseId: String,
    @SerialName("file_name") val fileName: String,
    @SerialName("file_type") val fileType: String,
    @SerialName("storage_path") val storagePath: String,
    val merchant: String? = null,
    @SerialName("receipt_date") val receiptDate: String? = null,
)

@Serializable
data class ReceiptLineItemDto(
    val id: String,
    @SerialName("receipt_id") val receiptId: String,
    val label: String,
    @SerialName("amount_cents") val amountCents: Long,
    @SerialName("sort_order") val sortOrder: Int = 0,
)

@Serializable
data class PaymentCardDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("cardholder_name") val cardholderName: String,
    val brand: String = "VISA",
    val last4: String,
    @SerialName("expiry_date") val expiryDate: String,
    @SerialName("provider_token") val providerToken: String? = null,
    @SerialName("is_default") val isDefault: Boolean = false,
    @SerialName("is_backup") val isBackup: Boolean = false,
)

@Serializable
data class PaymentCardInsertDto(
    @SerialName("user_id") val userId: String,
    @SerialName("cardholder_name") val cardholderName: String,
    val brand: String = "VISA",
    val last4: String,
    @SerialName("expiry_date") val expiryDate: String,
    @SerialName("is_default") val isDefault: Boolean = false,
    @SerialName("is_backup") val isBackup: Boolean = false,
)

@Serializable
data class SettlementDto(
    val id: String,
    @SerialName("group_id") val groupId: String,
    @SerialName("from_user_id") val fromUserId: String,
    @SerialName("to_user_id") val toUserId: String,
    @SerialName("amount_cents") val amountCents: Long,
    val currency: String = "USD",
    @SerialName("payment_card_id") val paymentCardId: String? = null,
    @SerialName("reference_id") val referenceId: String,
    val status: String = "PAID",
    val note: String = "",
    @SerialName("settled_at") val settledAt: String = "",
)

@Serializable
data class SettlementInsertDto(
    @SerialName("group_id") val groupId: String,
    @SerialName("from_user_id") val fromUserId: String,
    @SerialName("to_user_id") val toUserId: String,
    @SerialName("amount_cents") val amountCents: Long,
    val currency: String = "USD",
    @SerialName("payment_card_id") val paymentCardId: String? = null,
    @SerialName("reference_id") val referenceId: String,
    val status: String = "PAID",
    val note: String = "",
)

@Serializable
data class ReminderInsertDto(
    @SerialName("group_id") val groupId: String,
    @SerialName("from_user_id") val fromUserId: String,
    @SerialName("to_user_id") val toUserId: String,
    @SerialName("amount_cents") val amountCents: Long,
    val message: String,
)

@Serializable
data class NotificationDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    val kind: String,
    val title: String,
    val subtitle: String,
    @SerialName("amount_cents") val amountCents: Long? = null,
    @SerialName("reference_type") val referenceType: String? = null,
    @SerialName("reference_id") val referenceId: String? = null,
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class NotificationInsertDto(
    @SerialName("user_id") val userId: String,
    val kind: String,
    val title: String,
    val subtitle: String,
    @SerialName("amount_cents") val amountCents: Long? = null,
    @SerialName("reference_type") val referenceType: String? = null,
    @SerialName("reference_id") val referenceId: String? = null,
)
