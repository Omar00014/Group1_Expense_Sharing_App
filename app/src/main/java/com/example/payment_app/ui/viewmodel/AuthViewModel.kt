package com.example.payment_app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.payment_app.data.repository.AuthRepository
import com.example.payment_app.data.repository.SupabaseAuthRepository
import com.example.payment_app.ui.screens.profile.Currency
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AuthState {
    data object Initializing : AuthState
    data object Unauthenticated : AuthState
    data class Authenticated(val userId: String) : AuthState
}

data class AuthFormUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
)

class AuthViewModel(
    private val authRepository: AuthRepository = SupabaseAuthRepository(),
) : ViewModel() {

    val authState: StateFlow<AuthState> = authRepository.sessionStatus
        .map { status ->
            when (status) {
                is SessionStatus.Authenticated -> AuthState.Authenticated(
                    status.session.user?.id.orEmpty()
                )
                is SessionStatus.Initializing -> AuthState.Initializing
                else -> AuthState.Unauthenticated
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AuthState.Initializing,
        )

    private val _formState = MutableStateFlow(AuthFormUiState())
    val formState: StateFlow<AuthFormUiState> = _formState.asStateFlow()

    fun signIn(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _formState.update { it.copy(errorMessage = "Please enter email and password.") }
            return
        }
        viewModelScope.launch {
            _formState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            authRepository.signIn(email, password)
                .onSuccess {
                    _formState.update { it.copy(isLoading = false) }
                }
                .onFailure { err ->
                    _formState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Sign in failed. Please try again."
                        )
                    }
                }
        }
    }

    fun signUp(
        fullName: String,
        username: String,
        email: String,
        password: String,
        currency: Currency,
    ) {
        if (fullName.isBlank() || username.isBlank() || email.isBlank() || password.length < 6) {
            _formState.update {
                it.copy(errorMessage = "Fill in all fields (password at least 6 characters).")
            }
            return
        }
        viewModelScope.launch {
            _formState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            authRepository.signUp(fullName, username, email, password, currency)
                .onSuccess {
                    val hasSession = authRepository.currentUserId() != null
                    _formState.update {
                        it.copy(
                            isLoading = false,
                            infoMessage = if (hasSession) null else "Account created! Check your email to confirm, then log in."
                        )
                    }
                }
                .onFailure { err ->
                    _formState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Sign up failed. Please try again."
                        )
                    }
                }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
        }
    }

    fun clearMessages() {
        _formState.update { it.copy(errorMessage = null, infoMessage = null) }
    }
}
