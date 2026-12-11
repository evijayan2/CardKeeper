
package com.impactflowlabs.cardkeeper

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.impactflowlabs.cardkeeper.ui.theme.CardKeeperTheme
import com.impactflowlabs.cardkeeper.util.KeyManager
import java.util.concurrent.Executor

class AuthActivity : FragmentActivity() {

    private lateinit var executor: Executor
    private lateinit var biometricPrompt: BiometricPrompt
    private lateinit var promptInfo: BiometricPrompt.PromptInfo

    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            // We don't strictly need to check if granted here, we just want to prompt.
            // Even if denied, we proceed to Main Activity.
            proceedToMain()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
        android.util.Log.i("CardKeeperLifecycle", "AuthActivity: onCreate")
        System.out.println("CardKeeperUI: AuthActivity: onCreate called")
        
        executor = ContextCompat.getMainExecutor(this)
        
        biometricPrompt = BiometricPrompt(this, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    Toast.makeText(applicationContext,
                        "Authentication error: $errString", Toast.LENGTH_SHORT)
                        .show()
                    // If error is fatal (like user canceled), maybe close app?
                    if (errorCode == BiometricPrompt.ERROR_USER_CANCELED || 
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                        finish()
                    }
                }

                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    checkNotificationPermissionAndProceed()
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    Toast.makeText(applicationContext, "Authentication failed",
                        Toast.LENGTH_SHORT)
                        .show()
                }
            })

        promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Biometric login for Kards")
            .setSubtitle("Log in using your biometric credential")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()


        setContent {
            CardKeeperTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val isKeyCreated = KeyManager.isKeyCreated(this)
                    
                    if (isKeyCreated) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Verifying Security...")
                        }
                        
                        LaunchedEffect(Unit) {
                             checkAndAuthenticate()
                        }
                    } else {
                        com.impactflowlabs.cardkeeper.ui.auth.WelcomeScreen(
                            onRegisterClick = {
                                checkAndAuthenticate()
                            },
                            onQuitClick = {
                                finishAffinity()
                            }
                        )
                    }
                }
            }
        }
    }

    private fun checkAndAuthenticate() {
        val biometricManager = BiometricManager.from(this)
        when (biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)) {
            BiometricManager.BIOMETRIC_SUCCESS -> {
                biometricPrompt.authenticate(promptInfo)
            }
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> {
                 Toast.makeText(this, "No biometric features available", Toast.LENGTH_LONG).show()
                 // If no hardware, we MUST fall back to Device Credential (PIN/Pattern) check
                 // However, canAuthenticate(BIOMETRIC_STRONG or DEVICE_CREDENTIAL) returns ERROR_NO_HARDWARE 
                 // effectively only if NEITHER is available or supported correctly in this combo check? 
                 // Actually, if DEVICE_CREDENTIAL is allowed, it should return SUCCESS if PIN is set.
                 // If it returns NO_HARDWARE, it might mean the device has no biometrics AND maybe no PIN capability?
                 // Safer to fail here for this strict security app.
                 showSecurityRequiredDialog()
            }
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> {
                Toast.makeText(this, "Biometric features are currently unavailable.", Toast.LENGTH_SHORT).show()
                finish()
            }
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                // Prompts the user to create credentials that your app accepts.
                showSecurityRequiredDialog()
            }
            else -> {
                unlockAndProceed()
            }
        }
    }

    private fun checkNotificationPermissionAndProceed() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            when {
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED -> {
                    proceedToMain()
                }
                else -> {
                    requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        } else {
            proceedToMain()
        }
    }

    private fun proceedToMain() {
        try {
            // This will either generate new key or fetch existing one
            KeyManager.getOrCreatePassphrase(applicationContext)
            
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        } catch (e: Exception) {
            Toast.makeText(this, "Failed to unlock storage: ${e.message}", Toast.LENGTH_LONG).show()
            e.printStackTrace()
        }
    }

    private fun unlockAndProceed() {
        // This is now handled by checkNotificationPermissionAndProceed
        checkNotificationPermissionAndProceed()
    }

    private fun showSecurityRequiredDialog() {
        AlertDialog.Builder(this)
            .setTitle("Device Security Required")
            .setMessage("To secure your data, Kards requires your device to be protected by a Lock Screen (PIN, Pattern, or Password) or Biometrics.\n\nPlease set up security in Android Settings and try again.")
            .setPositiveButton("Exit") { _, _ ->
                finishAffinity()
            }
            .setCancelable(false)
            .show()
    }
}
