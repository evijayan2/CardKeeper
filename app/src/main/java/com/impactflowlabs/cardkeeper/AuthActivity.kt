
package com.impactflowlabs.cardkeeper

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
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
import com.impactflowlabs.cardkeeper.ui.theme.CardKeeperTheme
import com.impactflowlabs.cardkeeper.util.KeyManager
import com.impactflowlabs.cardkeeper.util.RegionDeviceHelper
import java.security.UnrecoverableKeyException
import java.util.Locale
import java.util.concurrent.Executor
import javax.crypto.AEADBadTagException

class AuthActivity : FragmentActivity() {

    private lateinit var executor: Executor
    private lateinit var biometricPrompt: BiometricPrompt
    private lateinit var promptInfo: BiometricPrompt.PromptInfo
    private var pendingInitialPackId: String? = null
    private var shouldPersistInitialPack: Boolean = false

    private val requestPermissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
            // Proceed to main regardless of whether permissions were granted or denied
            proceedToMain()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
        android.util.Log.i("CardKeeperLifecycle", "AuthActivity: onCreate")
        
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

        promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Biometric login for Kards")
            .setSubtitle("Log in using your biometric credential")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()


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
                    val isKeyCreated = KeyManager.isKeyCreated(this)
                    
                    if (isKeyCreated) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Verifying Security...")
                        }
                        
                        LaunchedEffect(Unit) {
                             checkAndAuthenticate()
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
                showFallbackSetupDialog()
            } else {
                launchMainActivity()
            }
        } catch (e: KeyPermanentlyInvalidatedException) {
            showFallbackRecoveryDialog()
        } catch (e: AEADBadTagException) {
            showFallbackRecoveryDialog()
        } catch (e: UnrecoverableKeyException) {
            showFallbackRecoveryDialog()
        } catch (e: Exception) {
            Toast.makeText(this, "Failed to unlock storage: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun launchMainActivity() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun showFallbackSetupDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        val warning = TextView(this).apply {
            text = com.impactflowlabs.cardkeeper.util.FallbackPasswordPolicy.ZERO_SERVER_WARNING
        }
        val passwordInput = EditText(this).apply {
            hint = "Fallback Master Password"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        container.addView(warning)
        container.addView(passwordInput)

        AlertDialog.Builder(this)
            .setTitle("Set Fallback Master Password")
            .setView(container)
            .setCancelable(false)
            .setPositiveButton("Save & Continue") { _, _ ->
                val result = KeyManager.setupOrUpdateFallbackPassword(
                    applicationContext,
                    passwordInput.text?.toString().orEmpty()
                )
                if (result.isValid) {
                    Toast.makeText(this, "Fallback password saved.", Toast.LENGTH_SHORT).show()
                    launchMainActivity()
                } else {
                    Toast.makeText(this, result.errorMessage ?: "Invalid password.", Toast.LENGTH_LONG).show()
                    showFallbackSetupDialog()
                }
            }
            .setNegativeButton("Later") { _, _ ->
                launchMainActivity()
            }
            .show()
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

        val input = EditText(this).apply {
            hint = "Fallback Master Password"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this)
            .setTitle("Vault Recovery Required")
            .setMessage("Your device lock screen or biometrics changed. Enter your Fallback Master Password to unlock Kards.")
            .setView(input)
            .setCancelable(false)
            .setPositiveButton("Recover Vault") { _, _ ->
                val result = KeyManager.recoverAndRewrapKeystore(
                    applicationContext,
                    input.text?.toString().orEmpty()
                )
                if (result.isSuccess) {
                    Toast.makeText(this, "Vault recovered.", Toast.LENGTH_SHORT).show()
                    launchMainActivity()
                } else {
                    Toast.makeText(
                        this,
                        result.exceptionOrNull()?.message ?: "Incorrect fallback password.",
                        Toast.LENGTH_LONG
                    ).show()
                    showFallbackRecoveryDialog()
                }
            }
            .setNegativeButton("Exit") { _, _ -> finishAffinity() }
            .show()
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
