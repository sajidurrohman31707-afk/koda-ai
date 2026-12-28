package com.example.security

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

data class DeviceSecurityState(
    val isDeviceLocked: Boolean,
    val isLockScreenSecure: Boolean,
    val biometricCapability: String,
    val canAuthenticate: Boolean,
)

object BiometricAuthHelper {
    fun inspectDeviceSecurity(context: Context): DeviceSecurityState {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val isLocked = km.isDeviceLocked
        val isSecure = km.isDeviceSecure

        val bm = BiometricManager.from(context)
        val authenticators = allowedAuthenticators()
        val result = bm.canAuthenticate(authenticators)
        val capability = when (result) {
            BiometricManager.BIOMETRIC_SUCCESS -> "Biometric / Device Credential ready"
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "No biometric or lock screen credential enrolled"
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> "No biometric sensor (use device PIN/pattern)"
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "Biometric hardware temporarily unavailable"
            else -> "Device authentication unavailable"
        }
        return DeviceSecurityState(
            isDeviceLocked = isLocked,
            isLockScreenSecure = isSecure,
            biometricCapability = capability,
            canAuthenticate = result == BiometricManager.BIOMETRIC_SUCCESS,
        )
    }

    private fun allowedAuthenticators(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }
    }

    /**
     * Launches Android's official BiometricPrompt / device credential screen.
     * Never stores or inspects the user's PIN, pattern, or password.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val km = activity.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (km.isDeviceLocked) {
            onError("Device is locked. Please unlock your phone using Android's lock screen first.")
            return
        }

        val state = inspectDeviceSecurity(activity)
        if (!state.canAuthenticate) {
            onError(
                "Android screen lock or biometric is not configured on this device. Set a screen lock in Settings to enable hardware-backed Admin verification."
            )
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onError(errString.toString().ifBlank { "Authentication cancelled." })
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    // Prompt stays open for retry; caller logs final error/cancel.
                }
            },
        )

        val promptInfo = try {
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(allowedAuthenticators())
                .build()
        } catch (_: IllegalArgumentException) {
            @Suppress("DEPRECATION")
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setDeviceCredentialAllowed(true)
                .build()
        }

        prompt.authenticate(promptInfo)
    }
}
