package com.example.payment_app.data.repository

import com.example.payment_app.data.remote.SupabaseClientProvider
import com.example.payment_app.data.remote.dto.ExpenseDto
import com.example.payment_app.data.remote.dto.GroupDto
import com.example.payment_app.data.remote.dto.GroupInsertDto
import com.example.payment_app.data.remote.dto.GroupMemberBalanceDto
import com.example.payment_app.data.remote.dto.GroupMemberDto
import com.example.payment_app.data.remote.dto.GroupMemberInsertDto
import com.example.payment_app.data.remote.dto.SettlementDto
import com.example.payment_app.data.remote.dto.UserDto
import com.example.payment_app.ui.components.countLabel
import com.example.payment_app.ui.screens.groups.ActivityItem
import com.example.payment_app.ui.screens.groups.GroupSummary
import com.example.payment_app.ui.screens.groups.Member
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.Serializable

@Serializable
private data class GroupUpdateDto(
    val name: String,
    val description: String,
)

data class GroupDetailData(
    val group: GroupSummary,
    val members: List<Member>,
    val activity: List<ActivityItem>,
    val expenseCount: Int,
)

interface GroupsRepository {
    suspend fun getGroups(): Result<List<GroupSummary>>
    suspend fun getGroupDetail(groupId: String): Result<GroupDetailData>
    suspend fun createGroup(name: String, description: String, memberIds: List<String>): Result<String>
    suspend fun updateGroup(groupId: String, name: String, description: String): Result<Unit>
    suspend fun addMember(groupId: String, userId: String): Result<Unit>
    suspend fun removeMember(groupId: String, userId: String): Result<Unit>
    suspend fun leaveGroup(groupId: String): Result<Unit>
}

class SupabaseGroupsRepository(
    private val client: SupabaseClient = SupabaseClientProvider.client,
) : GroupsRepository {

    private fun currentUserId(): String =
        client.auth.currentUserOrNull()?.id ?: error("User not authenticated")

    override suspend fun getGroups(): Result<List<GroupSummary>> = runCatching {
        val uid = currentUserId()
        val groups = client.from("groups")
            .select { order("created_at", Order.DESCENDING) }
            .decodeList<GroupDto>()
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
            val mCount = memberCounts[g.id] ?: 0
            val eCount = expenseCounts[g.id] ?: 0
            GroupSummary(
                id = g.id,
                name = g.name,
                subtitle = "${countLabel(mCount, "member")} · ${countLabel(eCount, "expense")}",
                netBalanceCents = balances[g.id]?.netBalanceCents ?: 0L,
                description = g.description,
            )
        }
    }

    override suspend fun getGroupDetail(groupId: String): Result<GroupDetailData> = runCatching {
        val uid = currentUserId()
        val groupDto = client.from("groups")
            .select { filter { eq("id", groupId) } }
            .decodeSingle<GroupDto>()

        val gmDtos = client.from("group_members")
            .select { filter { eq("group_id", groupId) } }
            .decodeList<GroupMemberDto>()

        val userIds = gmDtos.map { it.userId }.distinct()
        val usersById = if (userIds.isNotEmpty()) {
            client.from("users")
                .select { filter { isIn("id", userIds) } }
                .decodeList<UserDto>()
                .associateBy { it.id }
        } else emptyMap()

        val balancesByUser = client.from("group_member_balances")
            .select { filter { eq("group_id", groupId) } }
            .decodeList<GroupMemberBalanceDto>()
            .associateBy { it.userId }

        val expenses = client.from("expenses")
            .select {
                filter { eq("group_id", groupId) }
                order("expense_date", Order.DESCENDING)
            }
            .decodeList<ExpenseDto>()

        val settlements = client.from("settlements")
            .select {
                filter { eq("group_id", groupId) }
                order("settled_at", Order.DESCENDING)
            }
            .decodeList<SettlementDto>()

        val paidCounts = expenses.groupingBy { it.paidByUserId }.eachCount()

        val members = gmDtos.map { gm ->
            val u = usersById[gm.userId]
            val isYou = gm.userId == uid
            val paidCount = paidCounts[gm.userId] ?: 0
            val note = when {
                isYou -> "You · ${u?.username.orEmpty()}"
                paidCount > 0 -> "${countLabel(paidCount, "paid expense")}"
                else -> u?.username.orEmpty()
            }
            Member(
                id = gm.userId,
                name = u?.fullName?.ifBlank { u.username } ?: "Member",
                username = u?.username.orEmpty(),
                balanceCents = balancesByUser[gm.userId]?.netBalanceCents ?: 0L,
                note = note,
                isYou = isYou,
                isCreator = gm.role == "CREATOR",
            )
        }.sortedByDescending { it.isYou }

        val expenseActivity = expenses.map { e ->
            val payerName = if (e.paidByUserId == uid) "You" else usersById[e.paidByUserId]?.fullName ?: "Member"
            ActivityItem(
                id = e.id,
                title = "$payerName paid ${e.title}",
                subtitle = e.splitType.lowercase().replaceFirstChar { it.uppercase() } + " split",
                amountCents = e.amountCents,
            )
        }
        val settlementActivity = settlements.map { s ->
            val fromName = if (s.fromUserId == uid) "You" else usersById[s.fromUserId]?.fullName ?: "Member"
            val toName = if (s.toUserId == uid) "you" else usersById[s.toUserId]?.fullName ?: "Member"
            ActivityItem(
                id = s.id,
                title = "$fromName settled up with $toName",
                subtitle = s.settledAt.take(10),
                amountCents = s.amountCents,
            )
        }

        val myBalanceCents = balancesByUser[uid]?.netBalanceCents ?: 0L
        val summary = GroupSummary(
            id = groupDto.id,
            name = groupDto.name,
            subtitle = "${countLabel(members.size, "member")} · ${countLabel(expenses.size, "expense")}",
            netBalanceCents = myBalanceCents,
            description = groupDto.description,
        )

        GroupDetailData(
            group = summary,
            members = members,
            activity = (expenseActivity + settlementActivity).take(10),
            expenseCount = expenses.size,
        )
    }

    override suspend fun createGroup(
        name: String,
        description: String,
        memberIds: List<String>,
    ): Result<String> = runCatching {
        val uid = currentUserId()
        val created = client.from("groups")
            .insert(
                GroupInsertDto(
                    name = name.trim(),
                    description = description.trim(),
                    createdBy = uid,
                )
            ) { select() }
            .decodeSingle<GroupDto>()

        val uniqueMembers = (listOf(uid) + memberIds).distinct()
        val memberRows = uniqueMembers.map { memberId ->
            GroupMemberInsertDto(
                groupId = created.id,
                userId = memberId,
                role = if (memberId == uid) "CREATOR" else "MEMBER",
            )
        }
        client.from("group_members").insert(memberRows)
        created.id
    }

    override suspend fun updateGroup(groupId: String, name: String, description: String): Result<Unit> = runCatching {
        client.from("groups").update(
            GroupUpdateDto(name = name.trim(), description = description.trim())
        ) {
            filter { eq("id", groupId) }
        }
    }

    override suspend fun addMember(groupId: String, userId: String): Result<Unit> = runCatching {
        client.from("group_members").insert(
            GroupMemberInsertDto(groupId = groupId, userId = userId, role = "MEMBER")
        )
    }

    override suspend fun removeMember(groupId: String, userId: String): Result<Unit> = runCatching {
        client.from("group_members").delete {
            filter {
                eq("group_id", groupId)
                eq("user_id", userId)
            }
        }
    }

    override suspend fun leaveGroup(groupId: String): Result<Unit> = runCatching {
        val uid = currentUserId()
        client.from("group_members").delete {
            filter {
                eq("group_id", groupId)
                eq("user_id", uid)
            }
        }
    }
}
