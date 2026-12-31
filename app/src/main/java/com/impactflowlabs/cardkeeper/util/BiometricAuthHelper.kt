package com.impactflowlabs.cardkeeper.util

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.impactflowlabs.cardkeeper.R

class BiometricAuthHelper(
    private val activity: FragmentActivity,
    private val onSuccess: () -> Unit,
    private val onError: (String) -> Unit = {}
) {
    fun authenticate(
        title: String? = null,
        subtitle: String? = null
    ) {
        val resolvedTitle = title ?: activity.getString(R.string.ui_auth_required)
        val resolvedSubtitle = subtitle ?: activity.getString(R.string.ui_auth_required_share_subtitle)
        val executor = ContextCompat.getMainExecutor(activity)
        val biometricPrompt = BiometricPrompt(activity, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onError(errString.toString())
                }

                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                }
            })

        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(resolvedTitle)
            .setSubtitle(resolvedSubtitle)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or 
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
        } else {
            // On API < 30, the framework doesn't support the BIOMETRIC_STRONG | DEVICE_CREDENTIAL combination
            // in setAllowedAuthenticators. androidx.biometric 1.1.0 throws an exception if we try.
            // setDeviceCredentialAllowed(true) is the correct fallback for older APIs.
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(true)
        }

        val promptInfo = builder.build()

        biometricPrompt.authenticate(promptInfo)
    }
}
