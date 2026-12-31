package com.impactflowlabs.cardkeeper

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.rememberNavController
import com.impactflowlabs.cardkeeper.ui.navigation.CardKeeperNavHost
import com.impactflowlabs.cardkeeper.ui.notification.NotificationPromptPolicy
import com.impactflowlabs.cardkeeper.ui.notification.NotificationPromptUpdate
import com.impactflowlabs.cardkeeper.ui.theme.CardKeeperTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private sealed interface StartupState {
    data object Loading : StartupState
    data object Ready : StartupState
    data class Failed(val message: String) : StartupState
}

class MainActivity : AppCompatActivity() {
    private var lastBackgroundTime = 0L
    private val startupState = mutableStateOf<StartupState>(StartupState.Loading)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
        
        if (!com.impactflowlabs.cardkeeper.util.KeyManager.isUnlocked()) {
            if (com.impactflowlabs.cardkeeper.util.KeyManager.isKeyCreated(this)) {
                startActivity(android.content.Intent(this, AuthActivity::class.java))
                finish()
                return
            }
        }
        
        val app = application as CardKeeperApplication
        startStartupMigrations(app)

        setContent {
            when (val state = startupState.value) {
                StartupState.Ready -> CardKeeperApp()
                StartupState.Loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
                is StartupState.Failed -> StartupFailureScreen(
                    message = state.message,
                    onRetry = {
                        startupState.value = StartupState.Loading
                        startStartupMigrations(app)
                    }
                )
            }
        }

        // KARDS-303: silently reconcile Pro entitlement after unlock.
        reconcileBilling(app)
    }

    // Runs startup migrations atomically and holds back vault UI until they finish so
    // Home, lists, expiry reminders, and export counts only see migrated records.
    private fun startStartupMigrations(app: CardKeeperApplication) {
        lifecycleScope.launch {
            // Decide the auto-lock first, before any vault UI can compose.
            val shouldLock = try {
                shouldAutoLock(app)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Fail closed: lock when the timeout cannot be read.
                true
            }
            if (shouldLock) {
                lockAndGoToAuth()
                return@launch
            }
            try {
                app.container.vaultWriteLock.runExclusively {
                    app.container.imageMigrationManager.performMigrationLocked()
                    app.container.legacyDocumentMigrationManager.performMigrationLocked()
                }
                startupState.value = StartupState.Ready
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e(
                    "MainActivity",
                    "Startup migration failed: ${e.javaClass.simpleName}"
                )
                startupState.value = StartupState.Failed(
                    getString(R.string.ui_vault_prepare_failed)
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        lastBackgroundTime = System.currentTimeMillis()
    }

    override fun onResume() {
        super.onResume()
        val app = application as CardKeeperApplication
        if (app.isExternalActionActive) {
            app.isExternalActionActive = false
            // Skip this one auto-lock check but keep the background timestamp.
            reconcileBilling(app)
            return
        }
        // Hide vault UI while the async timeout read is still pending.
        if (startupState.value == StartupState.Ready) {
            startupState.value = StartupState.Loading
            checkAutoLock(app)
        }
        reconcileBilling(app)
    }

    private fun reconcileBilling(app: CardKeeperApplication) {
        if (!com.impactflowlabs.cardkeeper.util.KeyManager.isUnlocked()) return
        lifecycleScope.launch {
            try {
                app.container.billingRepository.reconcile()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e(
                    "MainActivity",
                    "Billing reconcile failed: ${e.javaClass.simpleName}"
                )
            }
        }
    }

    private fun checkAutoLock(app: CardKeeperApplication) {
        lifecycleScope.launch {
            val shouldLock = try {
                shouldAutoLock(app)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                true // Fail closed when the timeout cannot be read.
            }
            if (shouldLock) {
                lockAndGoToAuth()
            } else {
                startupState.value = StartupState.Ready
            }
        }
    }

    private suspend fun shouldAutoLock(app: CardKeeperApplication): Boolean {
        val timeoutMinutes = app.container.userPreferencesRepository.autoLockTimeout.first()
        if (timeoutMinutes == -1) return false
        if (timeoutMinutes == 0) return true
        if (lastBackgroundTime == 0L) return false
        val elapsed = System.currentTimeMillis() - lastBackgroundTime
        return elapsed >= timeoutMinutes * 60 * 1000L
    }

    private fun lockAndGoToAuth() {
        com.impactflowlabs.cardkeeper.util.KeyManager.lock()
        startActivity(android.content.Intent(this@MainActivity, AuthActivity::class.java))
        finish()
    }
}

@Composable
private fun StartupFailureScreen(
    message: String,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )
            Button(onClick = onRetry) {
                Text(stringResource(R.string.ui_try_again))
            }
        }
    }
}

@Composable
private fun CardKeeperApp() {
    val context = LocalContext.current
    val userPreferencesRepository = (context.applicationContext as CardKeeperApplication).container.userPreferencesRepository
    val themeMode by userPreferencesRepository.themeMode.collectAsState(initial = "SYSTEM")
    
    val useDarkTheme = when (themeMode) {
        "DARK" -> true
        "LIGHT" -> false
        else -> isSystemInDarkTheme()
    }

    // Create NavController at this level so it survives theme changes
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    var showNotificationPrompt by remember { mutableStateOf(false) }
    val applyNotificationPromptUpdate: (NotificationPromptUpdate?) -> Unit = { update ->
        if (update != null) {
            scope.launch {
                runCatching {
                    if (update.markPromptShown) {
                        userPreferencesRepository.saveNotificationPromptShown(true)
                    }
                    update.notificationsEnabled?.let { enabled ->
                        userPreferencesRepository.saveNotificationsEnabled(enabled)
                    }
                }
            }
        }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        applyNotificationPromptUpdate(NotificationPromptPolicy.onPermissionResult(granted))
    }

    // One-time contextual POST_NOTIFICATIONS prompt. Notifications default to on,
    // so the permission must be requested here; skip/deny turns reminders off.
    LaunchedEffect(userPreferencesRepository, context) {
        val permissionGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        val promptAlreadyShown = runCatching {
            userPreferencesRepository.notificationPromptShown.first()
        }.getOrDefault(true)
        val notificationsEnabled = runCatching {
            userPreferencesRepository.notificationsEnabled.first()
        }.getOrDefault(false)
        val decision = NotificationPromptPolicy.onStart(
            sdkAtLeastTiramisu = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
            permissionGranted = permissionGranted,
            promptAlreadyShown = promptAlreadyShown,
            notificationsEnabled = notificationsEnabled
        )
        applyNotificationPromptUpdate(decision.update)
        if (decision.showPrompt) {
            showNotificationPrompt = true
        }
    }

    CardKeeperTheme(darkTheme = useDarkTheme) {
        CardKeeperNavHost(
            navController = navController,
            modifier = Modifier.fillMaxSize()
        )

        if (showNotificationPrompt) {
            AlertDialog(
                onDismissRequest = {
                    showNotificationPrompt = false
                    applyNotificationPromptUpdate(NotificationPromptPolicy.onSkip())
                },
                title = { Text(stringResource(R.string.ui_notification_prompt_title)) },
                text = {
                    Text(stringResource(R.string.ui_notification_prompt_body))
                },
                confirmButton = {
                    TextButton(onClick = {
                        showNotificationPrompt = false
                        applyNotificationPromptUpdate(NotificationPromptPolicy.onAllowRequested())
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }) {
                        Text(stringResource(R.string.ui_turn_on))
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showNotificationPrompt = false
                        applyNotificationPromptUpdate(NotificationPromptPolicy.onSkip())
                    }) {
                        Text(stringResource(R.string.ui_not_now))
                    }
                }
            )
        }
    }
}
