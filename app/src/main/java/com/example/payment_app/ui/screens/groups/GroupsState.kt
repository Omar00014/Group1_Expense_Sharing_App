package com.example.payment_app.ui.screens.groups

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.payment_app.data.repository.GroupsRepository
import com.example.payment_app.data.repository.ProfileRepository
import com.example.payment_app.data.repository.SupabaseGroupsRepository
import com.example.payment_app.data.repository.SupabaseProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Holds group state and coordinates async operations with [GroupsRepository] and [ProfileRepository].
 */
class GroupsState(
    private val groupsRepository: GroupsRepository = SupabaseGroupsRepository(),
    private val profileRepository: ProfileRepository = SupabaseProfileRepository(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) {
    val groups = mutableStateListOf<GroupSummary>()
    private val memberMap = mutableStateMapOf<String, List<Member>>()
    private val activityMap = mutableStateMapOf<String, List<ActivityItem>>()

    var isLoading by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)

    var draftName by mutableStateOf("")
    var draftDescription by mutableStateOf("")
    var searchQuery by mutableStateOf("")
    val draftMembers = mutableStateListOf<Member>()
    val searchedUsers = mutableStateListOf<Member>()

    fun refresh() {
        scope.launch {
            isLoading = true
            groupsRepository.getGroups()
                .onSuccess { loaded ->
                    groups.clear()
                    groups.addAll(loaded)
                }
                .onFailure { errorMessage = it.message }
            isLoading = false
        }
    }

    fun loadGroupDetail(groupId: String) {
        scope.launch {
            groupsRepository.getGroupDetail(groupId)
                .onSuccess { detail ->
                    val idx = groups.indexOfFirst { it.id == groupId }
                    if (idx >= 0) groups[idx] = detail.group else groups.add(detail.group)
                    memberMap[groupId] = detail.members
                    activityMap[groupId] = detail.activity
                }
                .onFailure { errorMessage = it.message }
        }
    }

    fun group(id: String?): GroupSummary? = groups.firstOrNull { it.id == id }
    fun membersOf(id: String): List<Member> = memberMap[id].orEmpty()
    fun activityOf(id: String): List<ActivityItem> = activityMap[id].orEmpty()

    fun startDraft() {
        draftName = ""
        draftDescription = ""
        searchQuery = ""
        draftMembers.clear()
        searchedUsers.clear()
        updateSearch("")
    }

    fun updateSearch(query: String) {
        searchQuery = query
        scope.launch {
            profileRepository.searchUsers(query)
                .onSuccess { users ->
                    searchedUsers.clear()
                    searchedUsers.addAll(users)
                }
        }
    }

    fun searchResults(selected: List<Member>): List<Member> {
        val selectedIds = selected.map { it.id }.toSet()
        return searchedUsers.filter { it.id !in selectedIds }
    }

    fun finishDraft(onCreated: (String) -> Unit) {
        val name = draftName.trim()
        val description = draftDescription.trim()
        val memberIds = draftMembers.map { it.id }
        scope.launch {
            isLoading = true
            groupsRepository.createGroup(name, description, memberIds)
                .onSuccess { id ->
                    refresh()
                    loadGroupDetail(id)
                    isLoading = false
                    onCreated(id)
                }
                .onFailure {
                    isLoading = false
                    errorMessage = it.message
                }
        }
    }

    fun saveGroup(id: String, name: String, description: String) {
        val trimmedName = name.trim()
        val trimmedDesc = description.trim()
        val i = groups.indexOfFirst { it.id == id }
        if (i >= 0) {
            groups[i] = groups[i].copy(
                name = trimmedName.ifBlank { groups[i].name },
                description = trimmedDesc,
            )
        }
        scope.launch {
            groupsRepository.updateGroup(id, trimmedName, trimmedDesc)
                .onFailure { errorMessage = it.message }
        }
    }

    fun canLeave(id: String): Boolean =
        membersOf(id).firstOrNull { it.isYou }?.balanceCents?.let { it == 0L } ?: true

    fun leaveGroup(id: String) {
        groups.removeAll { it.id == id }
        memberMap.remove(id)
        activityMap.remove(id)
        scope.launch {
            groupsRepository.leaveGroup(id)
                .onFailure {
                    errorMessage = it.message
                    refresh()
                }
        }
    }

    fun addMember(id: String, member: Member) {
        val list = membersOf(id)
        if (list.none { it.id == member.id }) {
            memberMap[id] = list + member
            scope.launch {
                groupsRepository.addMember(id, member.id)
                    .onSuccess { loadGroupDetail(id) }
                    .onFailure { errorMessage = it.message }
            }
        }
    }

    fun removeMember(id: String, member: Member) {
        if (member.isYou || member.balanceCents != 0L) return
        memberMap[id] = membersOf(id).filterNot { it.id == member.id }
        scope.launch {
            groupsRepository.removeMember(id, member.id)
                .onSuccess { loadGroupDetail(id) }
                .onFailure { errorMessage = it.message }
        }
    }
}
