
package com.impactflowlabs.cardkeeper

import android.Manifest
import android.app.AlertDialog
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.pack.SharedPrefsRegionPackPreferences
import com.impactflowlabs.cardkeeper.ui.settings.FallbackPasswordDialog
import com.impactflowlabs.cardkeeper.ui.settings.FallbackRecoveryDialog
import com.impactflowlabs.cardkeeper.ui.theme.CardKeeperTheme
import com.impactflowlabs.cardkeeper.util.KeyManager
import com.impactflowlabs.cardkeeper.util.RegionDeviceHelper
import java.security.UnrecoverableKeyException
import java.util.Locale
import java.util.concurrent.Executor
import javax.crypto.AEADBadTagException

private enum class AuthFallbackDialogState {
    NONE,
    SETUP,
    RECOVERY
}

class AuthActivity : FragmentActivity() {

    private lateinit var executor: Executor
    private lateinit var biometricPrompt: BiometricPrompt
    private lateinit var promptInfo: BiometricPrompt.PromptInfo
    private var pendingInitialPackId: String? = null
    private var shouldPersistInitialPack: Boolean = false
    private var fallbackDialogState by mutableStateOf(AuthFallbackDialogState.NONE)

    private val requestPermissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
            // Proceed to main regardless of whether permissions were granted or denied
            proceedToMain()
        }

    private val keyguardLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            if (shouldPersistInitialPack) {
                SharedPrefsRegionPackPreferences(applicationContext)
                    .applyInitialRegionSelection(pendingInitialPackId)
                shouldPersistInitialPack = false
                pendingInitialPackId = null
            }
            checkPermissionsAndProceed()
        } else {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
        if (BuildConfig.DEBUG) {
            android.util.Log.i("CardKeeperLifecycle", "AuthActivity: onCreate")
        }
        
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
                    if (shouldPersistInitialPack) {
                        SharedPrefsRegionPackPreferences(applicationContext)
                            .applyInitialRegionSelection(pendingInitialPackId)
                        shouldPersistInitialPack = false
                        pendingInitialPackId = null
                    }
                    checkPermissionsAndProceed()
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    Toast.makeText(applicationContext, "Authentication failed",
                        Toast.LENGTH_SHORT)
                        .show()
                }
            })

        val allowedAuthenticators = allowedAuthenticators()

        val promptBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Biometric login for Kards")
            .setSubtitle("Log in using your biometric credential")
            .setAllowedAuthenticators(allowedAuthenticators)

        if ((allowedAuthenticators and BiometricManager.Authenticators.DEVICE_CREDENTIAL) == 0) {
            promptBuilder.setNegativeButtonText("Cancel")
        }

        promptInfo = promptBuilder.build()


        val regionPrefs = SharedPrefsRegionPackPreferences(this)
        val suggestedEntry = if (!KeyManager.isKeyCreated(this) && !regionPrefs.isOnboardingCompleted()) {
            runCatching {
                val raw = assets.open("packs/pack-index.json").bufferedReader().use { it.readText() }
                val packs = RegionPackParser.parseIndex(raw).packs
                val suggestedId = RegionDeviceHelper.suggestDefaultPackId(this, packs.map { it.packId }.toSet())
                packs.firstOrNull { it.packId == suggestedId }
            }.getOrNull()
        } else {
            null
        }
        val localeTag = Locale.getDefault().toLanguageTag()

        setContent {
            CardKeeperTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val isKeyCreated = remember { KeyManager.isKeyCreated(this) }
                    
                    if (isKeyCreated) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Verifying Security...")
                        }
                        
                        LaunchedEffect(Unit) {
                            if (fallbackDialogState == AuthFallbackDialogState.NONE) {
                                checkAndAuthenticate()
                            }
                        }
                    } else {
                        var includeSuggestedPack by remember { mutableStateOf(suggestedEntry != null) }
                        com.impactflowlabs.cardkeeper.ui.auth.WelcomeScreen(
                            suggestedPackLabel = suggestedEntry?.localizedDisplayName(localeTag),
                            suggestedPackSelected = includeSuggestedPack,
                            onSuggestedPackToggle = { checked ->
                                includeSuggestedPack = checked
                            },
                            onRegisterClick = {
                                pendingInitialPackId = if (includeSuggestedPack) suggestedEntry?.packId else null
                                shouldPersistInitialPack = true
                                checkAndAuthenticate()
                            },
                            onQuitClick = {
                                finishAffinity()
                            }
                        )
                    }

                    when (fallbackDialogState) {
                        AuthFallbackDialogState.SETUP -> FallbackPasswordDialog(
                            dismissLabel = "Later",
                            allowOutsideDismiss = false,
                            onDismiss = {
                                fallbackDialogState = AuthFallbackDialogState.NONE
                                launchMainActivity()
                            },
                            onSaved = {
                                fallbackDialogState = AuthFallbackDialogState.NONE
                                launchMainActivity()
                            }
                        )
                        AuthFallbackDialogState.RECOVERY -> FallbackRecoveryDialog(
                            onRecovered = {
                                fallbackDialogState = AuthFallbackDialogState.NONE
                                launchMainActivity()
                            },
                            onExit = { finishAffinity() }
                        )
                        AuthFallbackDialogState.NONE -> Unit
                    }
                }
            }
        }
    }

    private fun checkAndAuthenticate() {
        val allowedAuthenticators = allowedAuthenticators()
        val biometricManager = BiometricManager.from(this)
        when (biometricManager.canAuthenticate(allowedAuthenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> {
                biometricPrompt.authenticate(promptInfo)
            }
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> {
                 // Device has no biometric hardware (no fingerprint sensor)
                 // On API < 30, fall back to device credential (PIN/pattern) if available
                 if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                     showDeviceCredentialFallback()
                 } else {
                     Toast.makeText(this, "No biometric features available", Toast.LENGTH_LONG).show()
                     showSecurityRequiredDialog()
                 }
            }
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> {
                Toast.makeText(this, "Biometric features are currently unavailable.", Toast.LENGTH_SHORT).show()
                finish()
            }
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                    showDeviceCredentialFallback()
                } else {
                    // Prompts the user to create credentials that your app accepts.
                    showSecurityRequiredDialog()
                }
            }
            else -> {
                unlockAndProceed()
            }
        }
    }

    /** Shows the system Device Credential dialog (PIN/pattern/password) for API < 30. */
    private fun showDeviceCredentialFallback() {
        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!keyguardManager.isDeviceSecure) {
            // Device has no PIN/pattern/password set — user must set one in Android Settings
            showSecurityRequiredDialog()
            return
        }
        val intent = keyguardManager.createConfirmDeviceCredentialIntent(
            "Authenticate to access your Kards vault",
            "Please enter your PIN, pattern, or password to continue."
        )
        if (intent != null) {
            keyguardLauncher.launch(intent)
        } else {
            // Fallback if intent couldn't be created
            showSecurityRequiredDialog()
        }
    }

    private fun allowedAuthenticators(): Int {
        // DEVICE_CREDENTIAL (PIN/pattern/password) combined with BIOMETRIC_STRONG is only supported on API 30+.
        // On API 29 and below, fall back to biometrics only; PIN-only devices will fail canAuthenticate
        // and be routed to the device-security-setup dialog (matching existing behavior).
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_STRONG
        }
    }

    private fun checkPermissionsAndProceed() {
        val permissionsToRequest = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionsToRequest.add(Manifest.permission.CAMERA)
        }

        if (permissionsToRequest.isNotEmpty()) {
            requestPermissionsLauncher.launch(permissionsToRequest.toTypedArray())
        } else {
            proceedToMain()
        }
    }

    private fun proceedToMain() {
        try {
            // This will either generate new key or fetch existing one
            KeyManager.getOrCreatePassphrase(applicationContext)
            if (!KeyManager.hasFallbackPassword(applicationContext)) {
                fallbackDialogState = AuthFallbackDialogState.SETUP
            } else {
                launchMainActivity()
            }
        } catch (e: KeyPermanentlyInvalidatedException) {
            showFallbackRecoveryDialog()
        } catch (e: AEADBadTagException) {
            showFallbackRecoveryDialog()
        } catch (e: UnrecoverableKeyException) {
            showFallbackRecoveryDialog()
        } catch (_: Exception) {
            Toast.makeText(this, "Failed to unlock secure storage. Please try again.", Toast.LENGTH_LONG).show()
        }
    }

    private fun launchMainActivity() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun showFallbackRecoveryDialog() {
        if (!KeyManager.hasFallbackPassword(applicationContext)) {
            Toast.makeText(
                this,
                "Device security key was invalidated and no fallback password was set.",
                Toast.LENGTH_LONG
            ).show()
            showSecurityRequiredDialog()
            return
        }
        fallbackDialogState = AuthFallbackDialogState.RECOVERY
    }

    private fun unlockAndProceed() {
        checkPermissionsAndProceed()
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
