package com.example.payment_app.data.repository

import com.example.payment_app.data.model.ActivityEntry
import com.example.payment_app.data.model.ActivityType
import com.example.payment_app.data.model.AppNotification
import com.example.payment_app.data.model.NotificationKind
import com.example.payment_app.data.remote.SupabaseClientProvider
import com.example.payment_app.data.remote.dto.ExpenseDto
import com.example.payment_app.data.remote.dto.ExpenseSplitDto
import com.example.payment_app.data.remote.dto.GroupDto
import com.example.payment_app.data.remote.dto.NotificationDto
import com.example.payment_app.data.remote.dto.SettlementDto
import com.example.payment_app.data.remote.dto.UserDto
import com.example.payment_app.ui.components.countLabel
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class NotificationReadUpdateDto(
    @SerialName("is_read") val isRead: Boolean,
)

interface OverviewRepository {
    suspend fun currentUserFirstName(): String
    suspend fun activity(): List<ActivityEntry>
    suspend fun notifications(): List<AppNotification>
    suspend fun markNotificationsAsRead(ids: List<String>)
    fun isShowingCachedData(): Boolean = false
}

class SupabaseOverviewRepository(
    private val client: SupabaseClient = SupabaseClientProvider.client,
) : OverviewRepository {

    private fun currentUserId(): String =
        client.auth.currentUserOrNull()?.id ?: error("User not authenticated")

    override suspend fun currentUserFirstName(): String {
        val uid = client.auth.currentUserOrNull()?.id ?: return ""
        val user = client.from("users")
            .select { filter { eq("id", uid) } }
            .decodeSingleOrNull<UserDto>()
        val fullName = user?.fullName.orEmpty().trim()
        return fullName.substringBefore(" ").ifBlank { user?.username.orEmpty() }
    }

    override suspend fun activity(): List<ActivityEntry> {
        val uid = currentUserId()
        val expenses = client.from("expenses")
            .select {
                order("expense_date", Order.DESCENDING)
                limit(30)
            }
            .decodeList<ExpenseDto>()
        val settlements = client.from("settlements")
            .select {
                order("settled_at", Order.DESCENDING)
                limit(30)
            }
            .decodeList<SettlementDto>()

        val groupIds = (expenses.map { it.groupId } + settlements.map { it.groupId }).distinct()
        val groupsById = if (groupIds.isNotEmpty()) {
            client.from("groups")
                .select { filter { isIn("id", groupIds) } }
                .decodeList<GroupDto>()
                .associateBy { it.id }
        } else emptyMap()

        val userIds = (
            expenses.map { it.paidByUserId } +
                settlements.map { it.fromUserId } +
                settlements.map { it.toUserId }
            ).distinct()
        val usersById = if (userIds.isNotEmpty()) {
            client.from("users")
                .select { filter { isIn("id", userIds) } }
                .decodeList<UserDto>()
                .associateBy { it.id }
        } else emptyMap()

        val expenseIds = expenses.map { it.id }
        val splitCounts = if (expenseIds.isNotEmpty()) {
            client.from("expense_splits")
                .select { filter { isIn("expense_id", expenseIds) } }
                .decodeList<ExpenseSplitDto>()
                .filter { it.isSelected }
                .groupingBy { it.expenseId }
                .eachCount()
        } else emptyMap()

        val expenseEntries = expenses.map { e ->
            val actor = if (e.paidByUserId == uid) "You" else usersById[e.paidByUserId]?.fullName ?: "Member"
            val splitCount = splitCounts[e.id] ?: 1
            ActivityEntry(
                id = e.id,
                type = ActivityType.EXPENSE,
                actorName = actor,
                title = "$actor paid ${e.title}",
                groupId = e.groupId,
                groupName = groupsById[e.groupId]?.name ?: "Group",
                detail = "split ${countLabel(splitCount, "way")}",
                amountCents = e.amountCents,
                dateLabel = e.expenseDate.take(10),
            )
        }

        val settlementEntries = settlements.map { s ->
            val fromName = if (s.fromUserId == uid) "You" else usersById[s.fromUserId]?.fullName ?: "Member"
            val toName = if (s.toUserId == uid) "you" else usersById[s.toUserId]?.fullName ?: "Member"
            ActivityEntry(
                id = s.id,
                type = ActivityType.SETTLEMENT,
                actorName = fromName,
                title = "$fromName settled up with $toName",
                groupId = s.groupId,
                groupName = groupsById[s.groupId]?.name ?: "Group",
                detail = "settled",
                amountCents = s.amountCents,
                dateLabel = s.settledAt.take(10),
            )
        }

        return (expenseEntries + settlementEntries)
            .sortedByDescending { it.dateLabel }
    }

    override suspend fun notifications(): List<AppNotification> {
        val uid = currentUserId()
        return client.from("notifications")
            .select {
                filter { eq("user_id", uid) }
                order("created_at", Order.DESCENDING)
            }
            .decodeList<NotificationDto>()
            .map { n ->
                val kind = runCatching { NotificationKind.valueOf(n.kind) }
                    .getOrDefault(NotificationKind.SYNC)
                AppNotification(
                    id = n.id,
                    kind = kind,
                    title = n.title,
                    subtitle = n.subtitle,
                    amountCents = n.amountCents,
                    timeLabel = n.createdAt.take(10),
                    isRead = n.isRead,
                )
            }
    }

    override suspend fun markNotificationsAsRead(ids: List<String>) {
        if (ids.isEmpty()) return
        client.from("notifications").update(NotificationReadUpdateDto(isRead = true)) {
            filter { isIn("id", ids) }
        }
    }
}
