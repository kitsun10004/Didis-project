package com.pooks.app.data.repository

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

data class AuthUser(
    val uid: String,
    val displayName: String?,
    val email: String?,
    val phoneNumber: String?,
    val photoUrl: String?,
    val providers: List<String>
)

sealed class AuthResult {
    data class Success(val user: AuthUser) : AuthResult()
    data object Cancelled : AuthResult()
    data class NeedsAccountLinking(
        val email: String,
        val existingProvider: String,
        val message: String
    ) : AuthResult()
    data class Error(val message: String) : AuthResult()
}

sealed class PhoneAuthStep {
    data object Idle : PhoneAuthStep()
    data object SendingCode : PhoneAuthStep()
    data class AwaitingOtp(
        val fullPhoneNumber: String,
        val verificationId: String
    ) : PhoneAuthStep()
    data object Verifying : PhoneAuthStep()
    data class Verified(val user: AuthUser) : PhoneAuthStep()
    data class Error(val message: String, val keepOtpStep: Boolean = false) : PhoneAuthStep()
}

class AuthRepository(private val context: Context) {
    val isFirebaseAvailable: Boolean = runCatching {
        FirebaseApp.getApps(context).isNotEmpty()
    }.getOrDefault(false)

    private val auth: FirebaseAuth? = if (isFirebaseAvailable) {
        runCatching { FirebaseAuth.getInstance() }.getOrNull()
    } else null

    private val credentialManager: CredentialManager by lazy {
        CredentialManager.create(context)
    }

    private val _currentUser = MutableStateFlow(auth?.currentUser?.toAuthUser())
    val currentUser: StateFlow<AuthUser?> = _currentUser.asStateFlow()

    private val _phoneAuthStep = MutableStateFlow<PhoneAuthStep>(PhoneAuthStep.Idle)
    val phoneAuthStep: StateFlow<PhoneAuthStep> = _phoneAuthStep.asStateFlow()

    private var pendingLinkCredential: AuthCredential? = null
    private var storedVerificationId: String? = null
    private var storedResendToken: PhoneAuthProvider.ForceResendingToken? = null
    private var storedFullPhoneNumber: String? = null

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        _currentUser.value = firebaseAuth.currentUser?.toAuthUser()
    }

    init {
        auth?.addAuthStateListener(authListener)
    }

    fun getCurrentUid(): String? = auth?.currentUser?.uid

    suspend fun attemptSilentGoogleSignIn(activityContext: Context): Boolean {
        val firebaseAuth = auth ?: return false
        if (firebaseAuth.currentUser != null) return true
        val activity = activityContext.findActivity() ?: return false
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            return false
        }
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        return try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val authCred = GoogleAuthProvider.getCredential(token, null)
                firebaseAuth.signInWithCredential(authCred).await()
                _currentUser.value = firebaseAuth.currentUser?.toAuthUser()
                true
            } else {
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun signInWithGoogle(activityContext: Context): AuthResult {
        val firebaseAuth = auth ?: return AuthResult.Error(
            "Sign-in is unavailable without Firebase configuration. You can continue as a guest."
        )
        val activity = activityContext.findActivity() ?: return AuthResult.Error(
            "Unable to start Google Sign-In right now."
        )
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            return AuthResult.Error(
                "Google Sign-In is not configured yet. You can continue as a guest."
            )
        }

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val googleCred = GoogleAuthProvider.getCredential(token, null)
                val result = firebaseAuth.signInWithCredential(googleCred).await()
                val user = result.user
                val pending = pendingLinkCredential
                if (pending != null && user != null) {
                    runCatching { user.linkWithCredential(pending).await() }
                    pendingLinkCredential = null
                }
                val authUser = firebaseAuth.currentUser?.toAuthUser()
                    ?: return AuthResult.Error("Sign-in didn't return an account. Please try again.")
                _currentUser.value = authUser
                AuthResult.Success(authUser)
            } else {
                AuthResult.Error("Unexpected sign-in credential received. Please try again.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            AuthResult.Cancelled
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            AuthResult.Error("Couldn't sign in with Google. Please try again or continue as guest.")
        }
    }

    /**
     * Starts Firebase Phone Authentication restricted strictly to India (+91).
     */
    fun startIndiaPhoneVerification(
        activityContext: Context,
        nationalTenDigits: String,
        isResend: Boolean = false
    ) {
        val firebaseAuth = auth ?: run {
            _phoneAuthStep.value = PhoneAuthStep.Error(
                "Phone sign-in is unavailable without Firebase configuration. You can continue as a guest."
            )
            return
        }
        val activity = activityContext.findActivity() ?: run {
            _phoneAuthStep.value = PhoneAuthStep.Error("Unable to start phone verification right now.")
            return
        }
        val digitsOnly = nationalTenDigits.filter { it.isDigit() }
        if (!isValidIndiaMobileNumber(digitsOnly)) {
            _phoneAuthStep.value = PhoneAuthStep.Error(
                "Enter a valid 10-digit Indian mobile number (starting with 6–9)."
            )
            return
        }

        val fullPhoneNumber = "$INDIA_COUNTRY_CODE$digitsOnly"
        storedFullPhoneNumber = fullPhoneNumber
        _phoneAuthStep.value = PhoneAuthStep.SendingCode

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                // Instant or auto-retrieval verification succeeded
                firebaseAuth.signInWithCredential(credential)
                    .addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            val authUser = firebaseAuth.currentUser?.toAuthUser()
                            if (authUser != null) {
                                _currentUser.value = authUser
                                _phoneAuthStep.value = PhoneAuthStep.Verified(authUser)
                            } else {
                                _phoneAuthStep.value = PhoneAuthStep.Error(
                                    "Phone verification didn't return an account. Please try again."
                                )
                            }
                        } else {
                            handlePhoneCredentialFailure(task.exception)
                        }
                    }
            }

            override fun onVerificationFailed(e: FirebaseException) {
                Log.w("Auth", "Phone verification failed: ${e.message}", e)
                val friendly = when {
                    e is FirebaseAuthInvalidCredentialsException ->
                        "That doesn't look like a valid Indian mobile number."
                    e is FirebaseTooManyRequestsException ->
                        "Too many OTP attempts. Please wait a bit and try again."
                    e.message?.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) == true ||
                        e.message?.contains("not enabled", ignoreCase = true) == true ->
                        "Phone sign-in isn't enabled yet in Firebase Console. Enable Phone under Authentication → Sign-in method."
                    e.message?.contains("SMS", ignoreCase = true) == true ->
                        "Couldn't send the SMS right now. Please try again shortly."
                    else ->
                        "Couldn't send OTP right now. Ensure Phone sign-in is enabled in Firebase Console, or continue with Google."
                }
                _phoneAuthStep.value = PhoneAuthStep.Error(friendly)
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                storedVerificationId = verificationId
                storedResendToken = token
                _phoneAuthStep.value = PhoneAuthStep.AwaitingOtp(
                    fullPhoneNumber = fullPhoneNumber,
                    verificationId = verificationId
                )
            }
        }

        val optionsBuilder = PhoneAuthOptions.newBuilder(firebaseAuth)
            .setPhoneNumber(fullPhoneNumber)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)

        if (isResend) {
            storedResendToken?.let { optionsBuilder.setForceResendingToken(it) }
        }

        try {
            PhoneAuthProvider.verifyPhoneNumber(optionsBuilder.build())
        } catch (e: Exception) {
            Log.e("Auth", "Failed to start phone verification", e)
            _phoneAuthStep.value = PhoneAuthStep.Error(
                "Couldn't start phone verification. Please try again or continue with Google."
            )
        }
    }

    suspend fun verifyPhoneOtp(otpCode: String): AuthResult {
        val firebaseAuth = auth ?: return AuthResult.Error(
            "Phone sign-in is unavailable without Firebase configuration."
        )
        val verificationId = storedVerificationId ?: return AuthResult.Error(
            "Your OTP session expired. Please request a new code."
        )
        val cleanOtp = otpCode.filter { it.isDigit() }
        if (cleanOtp.length != 6) {
            _phoneAuthStep.value = PhoneAuthStep.Error(
                message = "Enter the 6-digit OTP sent to your phone.",
                keepOtpStep = true
            )
            return AuthResult.Error("Enter the 6-digit OTP sent to your phone.")
        }

        _phoneAuthStep.value = PhoneAuthStep.Verifying
        return try {
            val credential = PhoneAuthProvider.getCredential(verificationId, cleanOtp)
            val result = firebaseAuth.signInWithCredential(credential).await()
            val authUser = result.user?.toAuthUser()
                ?: return AuthResult.Error("Verification didn't return an account. Please try again.")
            _currentUser.value = authUser
            _phoneAuthStep.value = PhoneAuthStep.Verified(authUser)
            AuthResult.Success(authUser)
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            val msg = "Incorrect OTP. Please check the 6-digit code and try again."
            _phoneAuthStep.value = PhoneAuthStep.Error(msg, keepOtpStep = true)
            AuthResult.Error(msg)
        } catch (e: FirebaseAuthUserCollisionException) {
            pendingLinkCredential = e.updatedCredential
            val msg = "This phone number is already linked to another account. Sign in with Google to link it."
            _phoneAuthStep.value = PhoneAuthStep.Error(msg, keepOtpStep = false)
            AuthResult.NeedsAccountLinking(
                email = e.email.orEmpty(),
                existingProvider = "Google",
                message = msg
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Auth", "OTP verification failed: ${e.message}", e)
            val msg = "Couldn't verify that code. Please try again."
            _phoneAuthStep.value = PhoneAuthStep.Error(msg, keepOtpStep = true)
            AuthResult.Error(msg)
        }
    }

    private fun handlePhoneCredentialFailure(e: Exception?) {
        val msg = when (e) {
            is FirebaseAuthInvalidCredentialsException -> "The verification code is invalid or expired."
            is FirebaseAuthUserCollisionException -> {
                pendingLinkCredential = e.updatedCredential
                "This phone number is already linked to another account."
            }
            else -> "Couldn't complete phone sign-in. Please try again."
        }
        _phoneAuthStep.value = PhoneAuthStep.Error(msg)
    }

    fun getLastRequestedPhoneNumber(): String? = storedFullPhoneNumber

    fun getStoredVerificationId(): String? = storedVerificationId

    fun resetPhoneAuth() {
        storedVerificationId = null
        storedResendToken = null
        storedFullPhoneNumber = null
        _phoneAuthStep.value = PhoneAuthStep.Idle
    }

    suspend fun signOut() {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                resetPhoneAuth()
                auth?.signOut()
                _currentUser.value = null
            }
        }
    }

    suspend fun deleteAccount(): Result<Unit> = withContext(NonCancellable) {
        val user = auth?.currentUser ?: return@withContext Result.failure(
            IllegalStateException("No signed-in account to delete.")
        )
        return@withContext try {
            user.delete().await()
            runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
            resetPhoneAuth()
            _currentUser.value = null
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "Please sign out and sign in again before deleting your account."
                )
            )
        }
    }

    fun release() {
        auth?.removeAuthStateListener(authListener)
    }

    private fun FirebaseUser.toAuthUser(): AuthUser = AuthUser(
        uid = uid,
        displayName = displayName,
        email = email,
        phoneNumber = phoneNumber,
        photoUrl = photoUrl?.toString(),
        providers = providerData.map { it.providerId }
    )

    companion object {
        const val INDIA_COUNTRY_CODE = "+91"

        fun isValidIndiaMobileNumber(digitsOnly: String): Boolean {
            return digitsOnly.length == 10 && digitsOnly.first() in listOf('6', '7', '8', '9')
        }
    }
}
