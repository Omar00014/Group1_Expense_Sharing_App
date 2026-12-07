package com.example.payment_app.data.repository

import com.example.payment_app.data.preferences.UserPreferencesDataStore
import com.example.payment_app.data.remote.SupabaseClientProvider
import com.example.payment_app.data.remote.dto.NotificationSettingsDto
import com.example.payment_app.data.remote.dto.UserDto
import com.example.payment_app.ui.screens.groups.Member
import com.example.payment_app.ui.screens.profile.Currency
import com.example.payment_app.ui.screens.profile.NotificationSettings
import com.example.payment_app.ui.screens.profile.UserProfile
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class UserProfileUpdateDto(
    @SerialName("full_name") val fullName: String,
    val username: String,
    val email: String,
    @SerialName("default_currency") val defaultCurrency: String,
)

interface ProfileRepository {
    suspend fun getProfile(): Result<UserProfile>
    suspend fun updateProfile(profile: UserProfile): Result<UserProfile>
    suspend fun getNotificationSettings(): Result<NotificationSettings>
    suspend fun updateNotificationSettings(settings: NotificationSettings): Result<NotificationSettings>
    suspend fun searchUsers(query: String, excludeUserIds: Set<String> = emptySet()): Result<List<Member>>
}

class SupabaseProfileRepository(
    private val client: SupabaseClient = SupabaseClientProvider.client,
    private val prefs: UserPreferencesDataStore? = null,
) : ProfileRepository {

    private fun currentUserId(): String =
        client.auth.currentUserOrNull()?.id ?: error("User not authenticated")

    override suspend fun getProfile(): Result<UserProfile> = runCatching {
        val uid = currentUserId()
        val dto = client.from("users")
            .select { filter { eq("id", uid) } }
            .decodeSingle<UserDto>()
        val currency = runCatching { Currency.valueOf(dto.defaultCurrency) }.getOrDefault(Currency.USD)
        val profile = UserProfile(
            fullName = dto.fullName,
            username = dto.username,
            email = dto.email,
            currency = currency,
        )
        prefs?.saveUserProfile(profile)
        profile
    }

    override suspend fun updateProfile(profile: UserProfile): Result<UserProfile> = runCatching {
        val uid = currentUserId()
        val normalizedUsername = profile.username.trim().let {
            if (it.isBlank() || it.startsWith("@")) it else "@$it"
        }
        val updated = profile.copy(
            fullName = profile.fullName.trim(),
            username = normalizedUsername,
            email = profile.email.trim(),
        )
        client.from("users").update(
            UserProfileUpdateDto(
                fullName = updated.fullName,
                username = updated.username,
                email = updated.email,
                defaultCurrency = updated.currency.code,
            )
        ) {
            filter { eq("id", uid) }
        }
        prefs?.saveUserProfile(updated)
        updated
    }

    override suspend fun getNotificationSettings(): Result<NotificationSettings> = runCatching {
        val uid = currentUserId()
        val dto = client.from("notification_settings")
            .select { filter { eq("user_id", uid) } }
            .decodeSingleOrNull<NotificationSettingsDto>()
        val settings = if (dto != null) {
            NotificationSettings(
                newExpensePosted = dto.newExpensePosted,
                expenseUpdates = dto.expenseUpdates,
                paymentReminders = dto.paymentReminders,
                pushNotifications = dto.pushNotifications,
                emailSummaries = dto.emailSummaries,
                backgroundSync = dto.backgroundSync,
            )
        } else {
            NotificationSettings()
        }
        prefs?.saveNotificationSettings(settings)
        settings
    }

    override suspend fun updateNotificationSettings(settings: NotificationSettings): Result<NotificationSettings> = runCatching {
        val uid = currentUserId()
        client.from("notification_settings").upsert(
            NotificationSettingsDto(
                userId = uid,
                newExpensePosted = settings.newExpensePosted,
                expenseUpdates = settings.expenseUpdates,
                paymentReminders = settings.paymentReminders,
                pushNotifications = settings.pushNotifications,
                emailSummaries = settings.emailSummaries,
                backgroundSync = settings.backgroundSync,
            )
        )
        prefs?.saveNotificationSettings(settings)
        settings
    }

    override suspend fun searchUsers(query: String, excludeUserIds: Set<String>): Result<List<Member>> = runCatching {
        val q = query.trim().removePrefix("@")
        val users = client.from("users")
            .select {
                if (q.isNotBlank()) {
                    filter {
                        or {
                            ilike("username", "%$q%")
                            ilike("full_name", "%$q%")
                        }
                    }
                }
                limit(20)
            }
            .decodeList<UserDto>()
        users
            .filterNot { it.id in excludeUserIds }
            .map { u ->
                Member(
                    id = u.id,
                    name = u.fullName.ifBlank { u.username },
                    username = u.username,
                    balanceCents = 0L,
                    note = u.username,
                )
            }
    }
}
