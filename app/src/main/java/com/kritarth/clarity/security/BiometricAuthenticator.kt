package com.kritarth.clarity.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.kritarth.clarity.domain.repository.AppLockController
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Outcome of one authentication attempt. */
sealed interface AuthResult {
    /** The user authenticated; [AppLockController.markUnlocked] has already been called. */
    data object Success : AuthResult

    /** The user dismissed the prompt (back, outside tap or system cancel); the app stays locked. */
    data object Cancelled : AuthResult

    /** Authentication could not run or ended with a terminal error (lockout, no credential enrolled, ...). */
    data class Error(val code: Int, val message: String) : AuthResult
}

/**
 * Biometric app lock via [BiometricPrompt] (BIOMETRIC_STRONG or the device credential). Call from the main thread
 * with a [FragmentActivity]. Nothing is stored: the prompt only gates the UI.
 */
class BiometricAuthenticator(private val appLock: AppLockController) {

    /** True when strong biometrics or a device credential is enrolled and usable. */
    fun canAuthenticate(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    /** Shows the prompt and suspends until it finishes. Cancelling the coroutine dismisses the prompt. */
    suspend fun authenticate(activity: FragmentActivity, title: String, subtitle: String? = null): AuthResult =
        suspendCancellableCoroutine { continuation ->
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    appLock.markUnlocked()
                    if (continuation.isActive) continuation.resume(AuthResult.Success)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    val outcome = when (errorCode) {
                        BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                        BiometricPrompt.ERROR_CANCELED,
                        -> AuthResult.Cancelled

                        else -> AuthResult.Error(errorCode, errString.toString())
                    }
                    if (continuation.isActive) continuation.resume(outcome)
                }
                // onAuthenticationFailed (a non-matching attempt) is not terminal; the prompt stays open.
            }

            val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback)
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .apply { if (subtitle != null) setSubtitle(subtitle) }
                .setAllowedAuthenticators(AUTHENTICATORS)
                .build()
            continuation.invokeOnCancellation { prompt.cancelAuthentication() }
            prompt.authenticate(info)
        }

    private companion object {
        const val AUTHENTICATORS = BIOMETRIC_STRONG or DEVICE_CREDENTIAL
    }
}
