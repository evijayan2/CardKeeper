package com.impactflowlabs.cardkeeper

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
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
import com.impactflowlabs.cardkeeper.util.AutoLockPolicy
import com.impactflowlabs.cardkeeper.util.AutoLockTracker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private sealed interface StartupState {
    data object Loading : StartupState
    data object Ready : StartupState
    data class Failed(val message: String) : StartupState
}

class MainActivity : AppCompatActivity() {
    /** Set before finishing for AuthActivity so onStop does not record a fresh background time. */
    private var locking = false
    private val startupState = mutableStateOf<StartupState>(StartupState.Loading)
    private val pendingRecordId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
        capturePendingRecordId(intent)

        if (!com.impactflowlabs.cardkeeper.util.KeyManager.isUnlocked()) {
            if (com.impactflowlabs.cardkeeper.util.KeyManager.isKeyCreated(this)) {
                startActivity(Intent(this, AuthActivity::class.java))
                finish()
                return
            }
        }
        
        val app = application as CardKeeperApplication
        startStartupMigrations(app)

        setContent {
            when (val state = startupState.value) {
                StartupState.Ready -> CardKeeperApp(
                    pendingRecordId = pendingRecordId.value,
                    onPendingRecordIdConsumed = {
                        pendingRecordId.value = null
                        app.pendingRecordId = null
                    }
                )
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

    public override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // The intent is consumed here; the launch intent stays untouched for lifecycle observers.
        capturePendingRecordId(intent)
    }

    /** Keeps a notification's record id across the AuthActivity round trip. */
    private fun capturePendingRecordId(intent: Intent?) {
        val app = application as CardKeeperApplication
        val recordId = intent?.getStringExtra(EXTRA_RECORD_ID)?.takeIf { it.isNotBlank() }
        if (recordId != null) {
            app.pendingRecordId = recordId
        }
        pendingRecordId.value = app.pendingRecordId
    }

    override fun onStop() {
        super.onStop()
        // Rotation / locale recreation is not a background event.
        if (!isChangingConfigurations && !locking) {
            AutoLockTracker.recordBackground(this)
        }
    }

    override fun onResume() {
        super.onResume()
        val app = application as CardKeeperApplication
        if (app.isExternalActionActive) {
            app.isExternalActionActive = false
            // Returning from an external picker/scanner starts a fresh inactivity window.
            AutoLockTracker.clear(this)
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
        return AutoLockPolicy.shouldLock(
            timeoutMinutes = timeoutMinutes,
            lastBackgroundAtMs = AutoLockTracker.lastBackgroundAt(this),
            nowMs = SystemClock.elapsedRealtime()
        )
    }

    private fun lockAndGoToAuth() {
        locking = true
        com.impactflowlabs.cardkeeper.util.KeyManager.lock()
        AutoLockTracker.clear(this)
        startActivity(Intent(this@MainActivity, AuthActivity::class.java))
        finish()
    }

    private companion object {
        const val EXTRA_RECORD_ID = "record_id"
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
private fun CardKeeperApp(
    pendingRecordId: String? = null,
    onPendingRecordIdConsumed: () -> Unit = {}
) {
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
            modifier = Modifier.fillMaxSize(),
            pendingRecordId = pendingRecordId,
            onPendingRecordIdConsumed = onPendingRecordIdConsumed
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
