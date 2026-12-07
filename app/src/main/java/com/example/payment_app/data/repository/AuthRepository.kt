package com.example.payment_app.data.repository

import com.example.payment_app.data.remote.SupabaseClientProvider
import com.example.payment_app.ui.screens.profile.Currency
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

interface AuthRepository {
    val sessionStatus: StateFlow<SessionStatus>
    fun currentUserId(): String?
    suspend fun signIn(email: String, password: String): Result<Unit>
    suspend fun signUp(
        fullName: String,
        username: String,
        email: String,
        password: String,
        currency: Currency,
    ): Result<Unit>
    suspend fun signOut(): Result<Unit>
}

class SupabaseAuthRepository(
    private val client: SupabaseClient = SupabaseClientProvider.client,
) : AuthRepository {

    override val sessionStatus: StateFlow<SessionStatus>
        get() = client.auth.sessionStatus

    override fun currentUserId(): String? = client.auth.currentUserOrNull()?.id

    override suspend fun signIn(email: String, password: String): Result<Unit> = runCatching {
        client.auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
    }

    override suspend fun signUp(
        fullName: String,
        username: String,
        email: String,
        password: String,
        currency: Currency,
    ): Result<Unit> = runCatching {
        val normalizedUsername = username.trim().let {
            if (it.isBlank() || it.startsWith("@")) it else "@$it"
        }
        client.auth.signUpWith(Email) {
            this.email = email.trim()
            this.password = password
            data = buildJsonObject {
                put("full_name", fullName.trim())
                put("username", normalizedUsername)
                put("default_currency", currency.code)
            }
        }
        Unit
    }

    override suspend fun signOut(): Result<Unit> = runCatching {
        client.auth.signOut()
    }
}
