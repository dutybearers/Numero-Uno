package com.example.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.database.entities.UserEntity
import com.example.data.preferences.AppPreferencesManager
import com.example.data.repository.AuthAndSystemRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface AuthGateState {
    data object Loading : AuthGateState
    data object NeedsInitialSetup : AuthGateState
    data class NeedsLogin(val lastUsername: String, val businessName: String) : AuthGateState
    data class Authenticated(val user: UserEntity, val settings: BusinessSettingsEntity) : AuthGateState
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepo: AuthAndSystemRepository,
    private val prefs: AppPreferencesManager
) : ViewModel() {

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val authState: StateFlow<AuthGateState> = combine(
        authRepo.hasAnyUser,
        authRepo.currentUser,
        authRepo.settings,
        prefs.lastUsername
    ) { hasUsers, currentUser, settings, lastUsername ->
        when {
            !hasUsers -> AuthGateState.NeedsInitialSetup
            currentUser == null || !currentUser.isActive -> AuthGateState.NeedsLogin(lastUsername, settings.businessName)
            else -> AuthGateState.Authenticated(currentUser, settings)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AuthGateState.Loading)

    init {
        viewModelScope.launch {
            authRepo.ensureDefaultsInitialized()
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun completeInitialSetup(
        businessName: String,
        ownerName: String,
        username: String,
        password: String,
        confirmPassword: String,
        currencyCode: String,
        currencySymbol: String,
        loadDemoData: Boolean
    ) {
        if (password != confirmPassword) {
            _errorMessage.value = "Passwords do not match"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            val res = authRepo.setupInitialOwner(
                businessName = businessName,
                ownerName = ownerName,
                username = username,
                password = password,
                currencyCode = currencyCode,
                currencySymbol = currencySymbol,
                loadDemoData = loadDemoData
            )
            res.onFailure { _errorMessage.value = it.message ?: "Setup failed" }
            _isBusy.value = false
        }
    }

    fun login(username: String, password: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            val res = authRepo.login(username, password)
            res.onFailure { _errorMessage.value = it.message ?: "Sign in failed" }
            _isBusy.value = false
        }
    }

    fun logout(currentUser: UserEntity?) {
        viewModelScope.launch {
            authRepo.logout(currentUser)
        }
    }
}
