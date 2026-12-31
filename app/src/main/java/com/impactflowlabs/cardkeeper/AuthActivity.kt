
package com.impactflowlabs.cardkeeper

import android.app.AlertDialog
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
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

class AuthActivity : AppCompatActivity() {

    private lateinit var executor: Executor
    private lateinit var biometricPrompt: BiometricPrompt
    private lateinit var promptInfo: BiometricPrompt.PromptInfo
    private var pendingInitialPackId: String? = null
    private var shouldPersistInitialPack: Boolean = false
    private var fallbackDialogState by mutableStateOf(AuthFallbackDialogState.NONE)
    private var authError by mutableStateOf<String?>(null)
    private var authAttempt by mutableIntStateOf(0)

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
            proceedToMain()
        } else {
            finish()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_FALLBACK_DIALOG_STATE, fallbackDialogState.name)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Restore the fallback dialog across rotation and process death.
        savedInstanceState?.getString(KEY_FALLBACK_DIALOG_STATE)?.let { saved ->
            fallbackDialogState = runCatching { AuthFallbackDialogState.valueOf(saved) }
                .getOrDefault(AuthFallbackDialogState.NONE)
        }
        window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
        if (BuildConfig.DEBUG) {
            android.util.Log.i("CardKeeperLifecycle", "AuthActivity: onCreate")
        }
        
        executor = ContextCompat.getMainExecutor(this)
        
        biometricPrompt = BiometricPrompt(this, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                        finish()
                        return
                    }
                    // Lockout, timeout and other errors must not leave the user on a dead-end spinner.
                    authError = getString(R.string.ui_auth_error_format, errString)
                }

                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    authError = null
                    if (shouldPersistInitialPack) {
                        SharedPrefsRegionPackPreferences(applicationContext)
                            .applyInitialRegionSelection(pendingInitialPackId)
                        shouldPersistInitialPack = false
                        pendingInitialPackId = null
                    }
                    proceedToMain()
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    Toast.makeText(applicationContext, getString(R.string.ui_auth_failed),
                        Toast.LENGTH_SHORT)
                        .show()
                }
            })

        val allowedAuthenticators = allowedAuthenticators()

        val promptBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.ui_biometric_login_title))
            .setSubtitle(getString(R.string.ui_biometric_login_subtitle))
            .setAllowedAuthenticators(allowedAuthenticators)

        if ((allowedAuthenticators and BiometricManager.Authenticators.DEVICE_CREDENTIAL) == 0) {
            promptBuilder.setNegativeButtonText(getString(R.string.ui_cancel))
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
                        val error = authError
                        if (error != null) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = stringResource(R.string.could_not_verify_identity),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = error,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Spacer(modifier = Modifier.height(24.dp))
                                Button(
                                    onClick = {
                                        authError = null
                                        authAttempt += 1
                                    },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    Text(stringResource(R.string.ui_try_again))
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                TextButton(
                                    onClick = { finishAffinity() },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    Text(stringResource(R.string.ui_exit))
                                }
                            }
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.ui_verifying_security))
                            }
                        }

                        LaunchedEffect(authAttempt) {
                            if (fallbackDialogState == AuthFallbackDialogState.NONE && authError == null) {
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
                            dismissLabel = stringResource(R.string.ui_later),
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
                     Toast.makeText(this, getString(R.string.ui_no_biometrics), Toast.LENGTH_LONG).show()
                     showSecurityRequiredDialog()
                 }
            }
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> {
                showAuthError(getString(R.string.ui_biometrics_unavailable))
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
                // Unknown status: fail closed instead of skipping authentication.
                showAuthError(getString(R.string.ui_device_security_error))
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
            getString(R.string.ui_device_credential_title),
            getString(R.string.ui_device_credential_subtitle)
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
            Toast.makeText(this, getString(R.string.ui_unlock_failed), Toast.LENGTH_LONG).show()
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
                getString(R.string.ui_key_invalidated_no_fallback),
                Toast.LENGTH_LONG
            ).show()
            showSecurityRequiredDialog()
            return
        }
        fallbackDialogState = AuthFallbackDialogState.RECOVERY
    }

    private fun showAuthError(message: String) {
        authError = message
    }

    private fun showSecurityRequiredDialog() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.ui_device_security_required))
            .setMessage(getString(R.string.ui_device_security_required_message))
            .setPositiveButton(getString(R.string.ui_exit)) { _, _ ->
                finishAffinity()
            }
            .setCancelable(false)
            .show()
    }

    companion object {
        private const val KEY_FALLBACK_DIALOG_STATE = "fallback_dialog_state"
    }
}
