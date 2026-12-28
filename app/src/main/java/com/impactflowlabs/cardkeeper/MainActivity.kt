package com.impactflowlabs.cardkeeper

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.rememberNavController
import com.impactflowlabs.cardkeeper.ui.navigation.CardKeeperNavHost
import com.impactflowlabs.cardkeeper.ui.theme.CardKeeperTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private sealed interface StartupState {
    data object Loading : StartupState
    data object Ready : StartupState
    data class Failed(val message: String) : StartupState
}

class MainActivity : FragmentActivity() {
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
                    "Kards could not prepare your vault. Your data is still safe. Try again."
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
            lastBackgroundTime = 0L
            reconcileBilling(app)
            return
        }
        checkAutoLock()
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

    private fun checkAutoLock() {
        if (lastBackgroundTime == 0L) return
        val app = application as CardKeeperApplication
        lifecycleScope.launch {
            try {
                val timeoutMinutes = app.container.userPreferencesRepository.autoLockTimeout.first()
                if (timeoutMinutes != -1) {
                    val elapsed = System.currentTimeMillis() - lastBackgroundTime
                    val timeoutMs = timeoutMinutes * 60 * 1000L
                    if (timeoutMinutes == 0 || elapsed >= timeoutMs) {
                        com.impactflowlabs.cardkeeper.util.KeyManager.lock()
                        startActivity(android.content.Intent(this@MainActivity, AuthActivity::class.java))
                        finish()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) {
                    android.util.Log.w(
                        "MainActivity",
                        "Auto-lock check failed: ${e.javaClass.simpleName}"
                    )
                }
            }
        }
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
                Text("Try again")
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

    CardKeeperTheme(darkTheme = useDarkTheme) {
        CardKeeperNavHost(
            navController = navController,
            modifier = Modifier.fillMaxSize()
        )
    }
}
