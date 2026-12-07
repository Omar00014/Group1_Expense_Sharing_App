package com.example.payment_app.data.repository

import com.example.payment_app.data.model.Receipt
import com.example.payment_app.data.model.ReceiptExpense
import com.example.payment_app.data.model.ReceiptFileType
import com.example.payment_app.data.model.ReceiptLineItem
import com.example.payment_app.data.remote.SupabaseClientProvider
import com.example.payment_app.data.remote.dto.ExpenseDto
import com.example.payment_app.data.remote.dto.ExpenseSplitDto
import com.example.payment_app.data.remote.dto.GroupDto
import com.example.payment_app.data.remote.dto.ReceiptDto
import com.example.payment_app.data.remote.dto.ReceiptInsertDto
import com.example.payment_app.data.remote.dto.ReceiptLineItemDto
import com.example.payment_app.data.remote.dto.UserDto
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.storage
import kotlin.time.Duration.Companion.hours

interface ReceiptRepository {
    suspend fun expense(expenseId: String): ReceiptExpense?
    suspend fun receipt(expenseId: String): Receipt?
    suspend fun uploadReceipt(
        expenseId: String,
        fileName: String,
        fileType: ReceiptFileType,
        bytes: ByteArray,
    ): Result<Receipt>
    suspend fun removeReceipt(expenseId: String): Result<Unit>
}

class SupabaseReceiptRepository(
    private val client: SupabaseClient = SupabaseClientProvider.client,
) : ReceiptRepository {

    override suspend fun expense(expenseId: String): ReceiptExpense? = runCatching {
        val exp = client.from("expenses")
            .select { filter { eq("id", expenseId) } }
            .decodeSingleOrNull<ExpenseDto>() ?: return@runCatching null
        val group = client.from("groups")
            .select { filter { eq("id", exp.groupId) } }
            .decodeSingleOrNull<GroupDto>()
        val payer = client.from("users")
            .select { filter { eq("id", exp.paidByUserId) } }
            .decodeSingleOrNull<UserDto>()
        val splitCount = client.from("expense_splits")
            .select { filter { eq("expense_id", expenseId) } }
            .decodeList<ExpenseSplitDto>()
            .count { it.isSelected }

        ReceiptExpense(
            expenseId = exp.id,
            title = exp.title,
            groupName = group?.name ?: "Group",
            amountCents = exp.amountCents,
            paidByName = payer?.fullName?.ifBlank { payer.username } ?: "Member",
            splitCount = maxOf(splitCount, 1),
        )
    }.getOrNull()

    override suspend fun receipt(expenseId: String): Receipt? = runCatching {
        val dto = client.from("receipts")
            .select { filter { eq("expense_id", expenseId) } }
            .decodeSingleOrNull<ReceiptDto>() ?: return@runCatching null

        val items = client.from("receipt_line_items")
            .select {
                filter { eq("receipt_id", dto.id) }
                order("sort_order", Order.ASCENDING)
            }
            .decodeList<ReceiptLineItemDto>()
            .map { ReceiptLineItem(it.label, it.amountCents) }

        val signedUrl = runCatching {
            client.storage.from("receipts").createSignedUrl(dto.storagePath, expiresIn = 1.hours)
        }.getOrNull()

        Receipt(
            fileName = dto.fileName,
            fileType = runCatching { ReceiptFileType.valueOf(dto.fileType) }.getOrDefault(ReceiptFileType.IMAGE),
            fileUri = signedUrl ?: dto.storagePath,
            merchant = dto.merchant,
            dateLabel = dto.receiptDate,
            lineItems = items,
        )
    }.getOrNull()

    override suspend fun uploadReceipt(
        expenseId: String,
        fileName: String,
        fileType: ReceiptFileType,
        bytes: ByteArray,
    ): Result<Receipt> = runCatching {
        val storagePath = "$expenseId/${System.currentTimeMillis()}_$fileName"
        client.storage.from("receipts").upload(storagePath, bytes) {
            upsert = true
        }
        client.from("receipts").upsert(
            ReceiptInsertDto(
                expenseId = expenseId,
                fileName = fileName,
                fileType = fileType.name,
                storagePath = storagePath,
            )
        )
        val signedUrl = runCatching {
            client.storage.from("receipts").createSignedUrl(storagePath, expiresIn = 1.hours)
        }.getOrNull()
        Receipt(
            fileName = fileName,
            fileType = fileType,
            fileUri = signedUrl ?: storagePath,
        )
    }

    override suspend fun removeReceipt(expenseId: String): Result<Unit> = runCatching {
        val dto = client.from("receipts")
            .select { filter { eq("expense_id", expenseId) } }
            .decodeSingleOrNull<ReceiptDto>()
        if (dto != null) {
            runCatching { client.storage.from("receipts").delete(dto.storagePath) }
            client.from("receipts").delete { filter { eq("id", dto.id) } }
        }
    }
}
