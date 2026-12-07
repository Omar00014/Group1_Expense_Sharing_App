package com.example.payment_app.data.repository

import com.example.payment_app.data.remote.SupabaseClientProvider
import com.example.payment_app.data.remote.dto.ExpenseDto
import com.example.payment_app.data.remote.dto.ExpenseInsertDto
import com.example.payment_app.data.remote.dto.ExpenseSplitDto
import com.example.payment_app.data.remote.dto.ExpenseSplitInsertDto
import com.example.payment_app.data.remote.dto.GroupDto
import com.example.payment_app.data.remote.dto.GroupMemberBalanceDto
import com.example.payment_app.data.remote.dto.GroupMemberDto
import com.example.payment_app.data.remote.dto.NotificationInsertDto
import com.example.payment_app.data.remote.dto.ReceiptDto
import com.example.payment_app.data.remote.dto.UserDto
import com.example.payment_app.ui.components.formatMoney
import com.example.payment_app.ui.screens.expense.ExpenseGroup
import com.example.payment_app.ui.screens.expense.ExpenseItem
import com.example.payment_app.ui.screens.expense.ExpenseMember
import com.example.payment_app.ui.screens.expense.ExpenseSplit
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class ExpenseUpdateDto(
    val title: String,
    @SerialName("amount_cents") val amountCents: Long,
    @SerialName("paid_by_user_id") val paidByUserId: String,
    @SerialName("split_type") val splitType: String,
)

interface ExpensesRepository {
    suspend fun getExpenseGroups(): Result<List<ExpenseGroup>>
    suspend fun getGroupMembers(groupId: String): Result<List<ExpenseMember>>
    suspend fun getExpenses(): Result<List<ExpenseItem>>
    suspend fun createExpense(
        groupId: String,
        groupName: String,
        paidByUserId: String,
        title: String,
        amountCents: Long,
        currency: String,
        splitType: String,
        splits: List<Pair<String, Long>>,
    ): Result<ExpenseItem>
    suspend fun updateExpense(
        expenseId: String,
        title: String,
        amountCents: Long,
        paidByUserId: String,
        splitType: String,
        splits: List<Pair<String, Long>>,
    ): Result<Unit>
    suspend fun deleteExpense(expenseId: String): Result<Unit>
}

class SupabaseExpensesRepository(
    private val client: SupabaseClient = SupabaseClientProvider.client,
) : ExpensesRepository {

    private fun currentUserId(): String =
        client.auth.currentUserOrNull()?.id ?: error("User not authenticated")

    override suspend fun getExpenseGroups(): Result<List<ExpenseGroup>> = runCatching {
        val uid = currentUserId()
        val groups = client.from("groups").select().decodeList<GroupDto>()
        if (groups.isEmpty()) return@runCatching emptyList()
        val groupIds = groups.map { it.id }
        val members = client.from("group_members")
            .select { filter { isIn("group_id", groupIds) } }
            .decodeList<GroupMemberDto>()
        val expenses = client.from("expenses")
            .select { filter { isIn("group_id", groupIds) } }
            .decodeList<ExpenseDto>()
        val balances = client.from("group_member_balances")
            .select {
                filter {
                    isIn("group_id", groupIds)
                    eq("user_id", uid)
                }
            }
            .decodeList<GroupMemberBalanceDto>()
            .associateBy { it.groupId }

        val memberCounts = members.groupingBy { it.groupId }.eachCount()
        val expenseCounts = expenses.groupingBy { it.groupId }.eachCount()

        groups.map { g ->
            ExpenseGroup(
                id = g.id,
                name = g.name,
                memberCount = memberCounts[g.id] ?: 0,
                expenseCount = expenseCounts[g.id] ?: 0,
                netBalanceCents = balances[g.id]?.netBalanceCents ?: 0L,
            )
        }
    }

    override suspend fun getGroupMembers(groupId: String): Result<List<ExpenseMember>> = runCatching {
        val gmDtos = client.from("group_members")
            .select { filter { eq("group_id", groupId) } }
            .decodeList<GroupMemberDto>()
        val userIds = gmDtos.map { it.userId }.distinct()
        if (userIds.isEmpty()) return@runCatching emptyList()
        client.from("users")
            .select { filter { isIn("id", userIds) } }
            .decodeList<UserDto>()
            .map { u ->
                ExpenseMember(
                    id = u.id,
                    fullName = u.fullName.ifBlank { u.username },
                    username = u.username,
                )
            }
    }

    override suspend fun getExpenses(): Result<List<ExpenseItem>> = runCatching {
        val expenses = client.from("expenses")
            .select { order("expense_date", Order.DESCENDING) }
            .decodeList<ExpenseDto>()
        if (expenses.isEmpty()) return@runCatching emptyList()

        val expenseIds = expenses.map { it.id }
        val groupIds = expenses.map { it.groupId }.distinct()
        val splits = client.from("expense_splits")
            .select { filter { isIn("expense_id", expenseIds) } }
            .decodeList<ExpenseSplitDto>()
        val receipts = client.from("receipts")
            .select { filter { isIn("expense_id", expenseIds) } }
            .decodeList<ReceiptDto>()
            .associateBy { it.expenseId }
        val groups = client.from("groups")
            .select { filter { isIn("id", groupIds) } }
            .decodeList<GroupDto>()
            .associateBy { it.id }

        val userIds = (expenses.map { it.paidByUserId } + splits.map { it.userId }).distinct()
        val users = if (userIds.isNotEmpty()) {
            client.from("users")
                .select { filter { isIn("id", userIds) } }
                .decodeList<UserDto>()
                .associateBy { it.id }
        } else emptyMap()

        val splitsByExpense = splits.groupBy { it.expenseId }

        expenses.map { e ->
            val payerUser = users[e.paidByUserId]
            val payer = ExpenseMember(
                id = e.paidByUserId,
                fullName = payerUser?.fullName?.ifBlank { payerUser.username } ?: "Member",
                username = payerUser?.username.orEmpty(),
            )
            val group = groups[e.groupId]?.let {
                ExpenseGroup(id = it.id, name = it.name, memberCount = 0, expenseCount = 0)
            } ?: ExpenseGroup(id = e.groupId, name = "Group", memberCount = 0, expenseCount = 0)

            val expenseSplits = splitsByExpense[e.id].orEmpty().map { s ->
                val u = users[s.userId]
                ExpenseSplit(
                    member = ExpenseMember(
                        id = s.userId,
                        fullName = u?.fullName?.ifBlank { u.username } ?: "Member",
                        username = u?.username.orEmpty(),
                    ),
                    amountCents = s.amountCents,
                    isSelected = s.isSelected,
                )
            }

            ExpenseItem(
                id = e.id,
                title = e.title,
                amountCents = e.amountCents,
                currency = e.currency,
                payer = payer,
                group = group,
                date = e.expenseDate.take(10),
                splitType = e.splitType,
                splits = expenseSplits,
                receiptName = receipts[e.id]?.fileName,
            )
        }
    }

    override suspend fun createExpense(
        groupId: String,
        groupName: String,
        paidByUserId: String,
        title: String,
        amountCents: Long,
        currency: String,
        splitType: String,
        splits: List<Pair<String, Long>>,
    ): Result<ExpenseItem> = runCatching {
        val created = client.from("expenses")
            .insert(
                ExpenseInsertDto(
                    groupId = groupId,
                    paidByUserId = paidByUserId,
                    title = title.trim(),
                    amountCents = amountCents,
                    currency = currency,
                    splitType = splitType.uppercase(),
                )
            ) { select() }
            .decodeSingle<ExpenseDto>()

        if (splits.isNotEmpty()) {
            client.from("expense_splits").insert(
                splits.map { (userId, splitCents) ->
                    ExpenseSplitInsertDto(
                        expenseId = created.id,
                        userId = userId,
                        amountCents = splitCents,
                        isSelected = true,
                    )
                }
            )
        }

        val uid = currentUserId()
        val payer = client.from("users")
            .select { filter { eq("id", paidByUserId) } }
            .decodeSingleOrNull<UserDto>()
        val payerName = payer?.fullName?.ifBlank { payer.username } ?: "Someone"

        // Notify other members in the split
        val notifyRows = splits
            .map { it.first }
            .distinct()
            .filter { it != uid }
            .map { targetUserId ->
                NotificationInsertDto(
                    userId = targetUserId,
                    kind = "NEW_EXPENSE",
                    title = "$payerName added ${created.title}",
                    subtitle = "$groupName · ${formatMoney(amountCents)}",
                    amountCents = amountCents,
                    referenceType = "EXPENSE",
                    referenceId = created.id,
                )
            }
        if (notifyRows.isNotEmpty()) {
            runCatching { client.from("notifications").insert(notifyRows) }
        }

        getExpenses().getOrThrow().first { it.id == created.id }
    }

    override suspend fun updateExpense(
        expenseId: String,
        title: String,
        amountCents: Long,
        paidByUserId: String,
        splitType: String,
        splits: List<Pair<String, Long>>,
    ): Result<Unit> = runCatching {
        client.from("expenses").update(
            ExpenseUpdateDto(
                title = title.trim(),
                amountCents = amountCents,
                paidByUserId = paidByUserId,
                splitType = splitType.uppercase(),
            )
        ) {
            filter { eq("id", expenseId) }
        }
        client.from("expense_splits").delete {
            filter { eq("expense_id", expenseId) }
        }
        if (splits.isNotEmpty()) {
            client.from("expense_splits").insert(
                splits.map { (userId, splitCents) ->
                    ExpenseSplitInsertDto(
                        expenseId = expenseId,
                        userId = userId,
                        amountCents = splitCents,
                        isSelected = true,
                    )
                }
            )
        }
    }

    override suspend fun deleteExpense(expenseId: String): Result<Unit> = runCatching {
        client.from("expenses").delete {
            filter { eq("id", expenseId) }
        }
    }
}
