package com.pooks.app.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pooks.app.data.local.SettingsDataStore
import com.pooks.app.data.model.AppPreferences
import com.pooks.app.data.model.BookEntity
import com.pooks.app.data.repository.AuthRepository
import com.pooks.app.data.repository.AuthResult
import com.pooks.app.data.repository.AuthUser
import com.pooks.app.data.repository.ImportManager
import com.pooks.app.data.repository.PendingImport
import com.pooks.app.data.repository.PhoneAuthStep
import com.pooks.app.data.repository.SyncRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class LaunchDestination {
    SPLASH,
    LOGIN,
    HOME
}

data class AuthUiState(
    val isLoading: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
    val isPhoneMode: Boolean = false,
    val otpSent: Boolean = false,
    val phoneNumberDigits: String = "",
    val formattedTargetPhone: String? = null,
    val otpCode: String = ""
)

class MainViewModel(
    private val authRepository: AuthRepository,
    private val syncRepository: SyncRepository,
    private val settingsDataStore: SettingsDataStore,
    private val importManager: ImportManager
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = settingsDataStore.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferences())

    val currentUser: StateFlow<AuthUser?> = authRepository.currentUser

    private val _destination = MutableStateFlow(LaunchDestination.SPLASH)
    val destination: StateFlow<LaunchDestination> = _destination.asStateFlow()

    private val _launchError = MutableStateFlow<String?>(null)
    val launchError: StateFlow<String?> = _launchError.asStateFlow()

    private val _authUiState = MutableStateFlow(AuthUiState())
    val authUiState: StateFlow<AuthUiState> = _authUiState.asStateFlow()

    private val _pendingImport = MutableStateFlow<PendingImport?>(null)
    val pendingImport: StateFlow<PendingImport?> = _pendingImport.asStateFlow()

    private val _importError = MutableStateFlow<String?>(null)
    val importError: StateFlow<String?> = _importError.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private var initialized = false

    init {
        viewModelScope.launch {
            authRepository.phoneAuthStep.collect { step ->
                when (step) {
                    PhoneAuthStep.Idle -> Unit
                    PhoneAuthStep.SendingCode -> {
                        _authUiState.value = _authUiState.value.copy(
                            isLoading = true,
                            message = null,
                            isError = false
                        )
                    }
                    is PhoneAuthStep.AwaitingOtp -> {
                        _authUiState.value = _authUiState.value.copy(
                            isLoading = false,
                            isPhoneMode = true,
                            otpSent = true,
                            formattedTargetPhone = step.fullPhoneNumber,
                            message = "OTP sent to ${step.fullPhoneNumber}",
                            isError = false
                        )
                    }
                    PhoneAuthStep.Verifying -> {
                        _authUiState.value = _authUiState.value.copy(
                            isLoading = true,
                            message = null,
                            isError = false
                        )
                    }
                    is PhoneAuthStep.Verified -> {
                        settingsDataStore.setGuestMode(false)
                        syncRepository.mergeAndSyncLibrary()
                        authRepository.resetPhoneAuth()
                        _authUiState.value = AuthUiState()
                        _destination.value = LaunchDestination.HOME
                    }
                    is PhoneAuthStep.Error -> {
                        _authUiState.value = _authUiState.value.copy(
                            isLoading = false,
                            otpSent = if (step.keepOtpStep) true else _authUiState.value.otpSent,
                            message = step.message,
                            isError = true
                        )
                    }
                }
            }
        }
    }

    fun runLaunchSequence(activityContext: Context) {
        if (initialized) return
        initialized = true
        viewModelScope.launch {
            val startMs = System.currentTimeMillis()
            // Max 8 s init timeout; proceed non-blockingly if exceeded
            val initResult = withTimeoutOrNull(8_000L) {
                try {
                    val user = authRepository.currentUser.value
                    if (user != null) {
                        syncRepository.mergeAndSyncLibrary()
                    } else {
                        val prefs = settingsDataStore.preferences.first()
                        if (!prefs.guestMode && authRepository.isFirebaseAvailable) {
                            val autoSignedIn = authRepository.attemptSilentGoogleSignIn(activityContext)
                            if (autoSignedIn) {
                                syncRepository.mergeAndSyncLibrary()
                            }
                        }
                    }
                    null
                } catch (e: Exception) {
                    e.localizedMessage
                }
            }

            if (initResult != null) {
                _launchError.value = initResult
            }

            // Guarantee minimum 0.8 s display time
            val elapsed = System.currentTimeMillis() - startMs
            if (elapsed < 800L) {
                delay(800L - elapsed)
            }

            val signedIn = authRepository.currentUser.value != null
            _destination.value = if (signedIn) LaunchDestination.HOME else LaunchDestination.LOGIN
        }
    }

    fun clearLaunchError() {
        _launchError.value = null
    }

    fun continueWithGoogle(activityContext: Context) {
        viewModelScope.launch {
            _authUiState.value = AuthUiState(isLoading = true)
            when (val result = authRepository.signInWithGoogle(activityContext)) {
                is AuthResult.Success -> {
                    settingsDataStore.setGuestMode(false)
                    syncRepository.mergeAndSyncLibrary()
                    _authUiState.value = AuthUiState()
                    _destination.value = LaunchDestination.HOME
                }
                AuthResult.Cancelled -> {
                    _authUiState.value = AuthUiState(
                        isLoading = false,
                        message = "Sign-in was cancelled. You can try again or continue as guest.",
                        isError = false
                    )
                }
                is AuthResult.NeedsAccountLinking -> {
                    _authUiState.value = AuthUiState(
                        isLoading = false,
                        message = result.message,
                        isError = false
                    )
                }
                is AuthResult.Error -> {
                    _authUiState.value = AuthUiState(
                        isLoading = false,
                        message = result.message,
                        isError = true
                    )
                }
            }
        }
    }

    fun openPhoneLoginMode() {
        authRepository.resetPhoneAuth()
        _authUiState.value = AuthUiState(isPhoneMode = true)
    }

    fun exitPhoneLoginMode() {
        authRepository.resetPhoneAuth()
        _authUiState.value = AuthUiState()
    }

    fun editPhoneNumber() {
        authRepository.resetPhoneAuth()
        _authUiState.value = _authUiState.value.copy(
            isLoading = false,
            otpSent = false,
            otpCode = "",
            message = null,
            isError = false
        )
    }

    fun updatePhoneDigits(input: String) {
        val digits = input.filter { it.isDigit() }.take(10)
        _authUiState.value = _authUiState.value.copy(
            phoneNumberDigits = digits,
            message = if (_authUiState.value.isError) null else _authUiState.value.message,
            isError = false
        )
    }

    fun updateOtpCode(input: String) {
        val digits = input.filter { it.isDigit() }.take(6)
        _authUiState.value = _authUiState.value.copy(
            otpCode = digits,
            message = if (_authUiState.value.isError) null else _authUiState.value.message,
            isError = false
        )
    }

    fun sendIndiaOtp(activityContext: Context, isResend: Boolean = false) {
        val digits = _authUiState.value.phoneNumberDigits
        authRepository.startIndiaPhoneVerification(
            activityContext = activityContext,
            nationalTenDigits = digits,
            isResend = isResend
        )
    }

    fun verifyPhoneOtp() {
        val otp = _authUiState.value.otpCode
        viewModelScope.launch {
            authRepository.verifyPhoneOtp(otp)
        }
    }

    fun continueAsGuest() {
        viewModelScope.launch {
            authRepository.resetPhoneAuth()
            settingsDataStore.setGuestMode(true)
            _authUiState.value = AuthUiState()
            _destination.value = LaunchDestination.HOME
        }
    }

    fun openLoginScreen() {
        authRepository.resetPhoneAuth()
        _authUiState.value = AuthUiState()
        _destination.value = LaunchDestination.LOGIN
    }

    fun stageImportFromUri(uri: Uri) {
        viewModelScope.launch {
            _isImporting.value = true
            _importError.value = null
            val result = importManager.stageImport(uri)
            _isImporting.value = false
            result.onSuccess { pending ->
                _pendingImport.value = pending
            }.onFailure { err ->
                _importError.value = err.localizedMessage ?: "Couldn't import this file."
            }
        }
    }

    fun confirmImport(title: String, author: String, onImported: (BookEntity) -> Unit = {}) {
        val pending = _pendingImport.value ?: return
        viewModelScope.launch {
            _isImporting.value = true
            val result = importManager.finalizeImport(pending, title, author)
            _isImporting.value = false
            result.onSuccess { book ->
                // Clear staged state only after the database commit succeeds. On failure
                // the staged file remains available for a retry.
                _pendingImport.value = null
                if (authRepository.currentUser.value != null) {
                    syncRepository.pushBookMetadata(book)
                }
                onImported(book)
            }.onFailure { err ->
                _importError.value = err.localizedMessage ?: "Failed to save imported book."
            }
        }
    }

    fun cancelImport() {
        _pendingImport.value?.let { importManager.discardPending(it) }
        _pendingImport.value = null
    }

    fun clearImportError() {
        _importError.value = null
    }

    fun clearAuthMessage() {
        _authUiState.value = _authUiState.value.copy(message = null)
    }
}
