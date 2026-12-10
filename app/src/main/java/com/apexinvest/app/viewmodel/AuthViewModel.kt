package com.apexinvest.app.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apexinvest.app.data.repository.AuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class AuthState {
    object Loading : AuthState()
    object LoggedIn : AuthState()
    object LoggedOut : AuthState()
    data class SuccessMessage(val message: String, val lastState: AuthState) : AuthState()
    data class Error(val message: String, val lastState: AuthState) : AuthState()
    data class OtpVerificationRequired(val email: String, val password: String, val name: String) : AuthState()
    data class PasswordResetRequired(val email: String) : AuthState()
}

class AuthViewModel(private val authRepository: AuthRepository) : ViewModel() {
    private val TAG = "AuthViewModel"
    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    val authState = _authState.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val loggedIn = authRepository.isLoggedIn()
            withContext(Dispatchers.Main) {
                _authState.value = if (loggedIn) AuthState.LoggedIn else AuthState.LoggedOut
            }
        }
    }

    fun signInWithGoogle(idToken: String) = viewModelScope.launch {
        _authState.value = AuthState.Loading
        authRepository.loginWithGoogle(idToken).fold(
            onSuccess = { _authState.value = AuthState.LoggedIn },
            onFailure = { _authState.value = AuthState.Error(it.message ?: "Google Sign-In failed", AuthState.LoggedOut) }
        )
    }

    fun updatePassword(old: String, new: String) = viewModelScope.launch {
        authRepository.changePassword(old, new).fold(
            onSuccess = { _authState.value = AuthState.SuccessMessage("Password updated!", _authState.value) },
            onFailure = { _authState.value = AuthState.Error(it.message ?: "Update failed", _authState.value) }
        )
    }

    fun signInWithEmail(e: String, p: String) = viewModelScope.launch {
        _authState.value = AuthState.Loading
        authRepository.login(e, p).fold(
            onSuccess = { _authState.value = AuthState.LoggedIn },
            onFailure = { _authState.value = AuthState.Error(it.message ?: "Sign-In failed", AuthState.LoggedOut) }
        )
    }

    // Sign up with email
    fun signUpWithEmail(e: String, p: String, cp: String, n: String) = viewModelScope.launch {
        if (p != cp) {
            _authState.value = AuthState.Error("Passwords do not match.", AuthState.LoggedOut)
            return@launch
        }

        if (!isValidEmailFormat(e)) {
            _authState.value = AuthState.Error("Please enter a valid email address.", AuthState.LoggedOut)
            return@launch
        }
        
        _authState.value = AuthState.Loading
        
        // Live existence check
        val existenceCheck = authRepository.verifyEmailExists(e)
        if (existenceCheck.isSuccess && !existenceCheck.getOrThrow()) {
            _authState.value = AuthState.Error("This email address does not seem to exist or cannot receive mail.", AuthState.LoggedOut)
            return@launch
        }

        authRepository.register(e, p).fold(
            // Pass name into state
            onSuccess = { _authState.value = AuthState.OtpVerificationRequired(e, p, n) },
            onFailure = { _authState.value = AuthState.Error(it.message ?: "Registration failed", AuthState.LoggedOut) }
        )
    }

    private fun isValidEmailFormat(email: String): Boolean {
        val emailRegex = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$".toRegex()
        return email.matches(emailRegex)
    }

    suspend fun verifyEmailLive(email: String): Boolean {
        if (!isValidEmailFormat(email)) return false
        return authRepository.verifyEmailExists(email).getOrDefault(true)
    }

    fun requestPasswordReset(e: String) = viewModelScope.launch {
        _authState.value = AuthState.Loading
        authRepository.requestPasswordResetOtp(e).fold(
            onSuccess = { _authState.value = AuthState.PasswordResetRequired(e) },
            onFailure = { _authState.value = AuthState.Error(it.message ?: "Request failed", AuthState.LoggedOut) }
        )
    }

    fun submitOtp(otp: String, pass: String?) = viewModelScope.launch {
        val currentState = _authState.value
        val cleanOtp = otp.trim()

        // Unpack the real state if the user is currently looking at an Error message
        val actualState = if (currentState is AuthState.Error) currentState.lastState else currentState

        _authState.value = AuthState.Loading

        if (actualState is AuthState.OtpVerificationRequired) {
            authRepository.verifyOtp(actualState.email, actualState.password, cleanOtp, actualState.name).fold(
                onSuccess = { _authState.value = AuthState.LoggedIn },
                onFailure = { _authState.value = AuthState.Error(it.message ?: "Verification failed", actualState) }
            )
        } else if (actualState is AuthState.PasswordResetRequired) {
            authRepository.finalizePasswordReset(actualState.email, cleanOtp, pass ?: "").fold(
                onSuccess = { 
                    _authState.value = AuthState.SuccessMessage("Password reset successful! Please log in.", AuthState.LoggedOut) 
                },
                onFailure = { _authState.value = AuthState.Error(it.message ?: "Reset failed", actualState) }
            )
        } else {
            // Fallback safety catch
            _authState.value = AuthState.Error("Invalid state for OTP verification", AuthState.LoggedOut)
        }
    }
    fun performLogout(
        portfolioViewModel: PortfolioViewModel,
        predictionViewModel: PredictionViewModel,
        exploreViewModel: ExploreViewModel
    ) = viewModelScope.launch {
        _authState.value = AuthState.Loading
        try {
            withContext(Dispatchers.IO) {
                portfolioViewModel.clearAllData()
                predictionViewModel.clearAllData()
                exploreViewModel.clearAllData()
                authRepository.logout()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Logout error: ${e.message}")
        } finally {
            _authState.value = AuthState.LoggedOut
        }
    }

    fun performDeleteAccount(
        portfolioViewModel: PortfolioViewModel,
        predictionViewModel: PredictionViewModel,
        exploreViewModel: ExploreViewModel
    ) = viewModelScope.launch {
        _authState.value = AuthState.Loading
        try {
            // Call backend to delete account
            val result = authRepository.deleteAccount()
            
            if (result.isSuccess) {
                withContext(Dispatchers.IO) {
                    // Clear local data if backend success
                    portfolioViewModel.clearAllData()
                    predictionViewModel.clearAllData()
                    exploreViewModel.clearAllData()
                    authRepository.logout()
                }
                _authState.value = AuthState.LoggedOut
            } else {
                val error = result.exceptionOrNull()?.message ?: "Failed to delete account"
                _authState.value = AuthState.Error(error, AuthState.LoggedIn)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Delete error: ${e.message}")
            _authState.value = AuthState.Error(e.message ?: "An unexpected error occurred", AuthState.LoggedIn)
        }
    }

    fun clearError() {
        val s = _authState.value
        if (s is AuthState.Error) _authState.value = s.lastState
        if (s is AuthState.SuccessMessage) _authState.value = s.lastState
    }

    fun resetAuthState() {
        _authState.value = AuthState.LoggedOut
    }

    fun showLocalValidationError(m: String) {
        _authState.value = AuthState.Error(m, _authState.value)
    }

    fun getUserEmail() = authRepository.getEmail()

    fun isGoogleUser() = authRepository.isGoogleUserAccount()


    fun getUserName() = authRepository.getName()

    fun getUserProfilePic() = authRepository.getProfilePic()

    fun resendRegistrationOtp(e: String) = viewModelScope.launch {
        authRepository.register(e, "").fold(
            onSuccess = { _authState.value = AuthState.SuccessMessage("New code sent!", _authState.value) },
            onFailure = { _authState.value = AuthState.Error(it.message ?: "Send failed", _authState.value) }
        )
    }
}
