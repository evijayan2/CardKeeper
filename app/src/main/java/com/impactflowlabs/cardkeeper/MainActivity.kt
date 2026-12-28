package com.impactflowlabs.cardkeeper

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.rememberNavController
import com.impactflowlabs.cardkeeper.ui.navigation.CardKeeperNavHost
import com.impactflowlabs.cardkeeper.ui.theme.CardKeeperTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private var lastBackgroundTime = 0L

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
        
        // Trigger background migrations atomically so backup export/restore cannot interleave
        // between image repair and legacy-document mirror reconstruction.
        val app = application as CardKeeperApplication
        lifecycleScope.launch {
            try {
                app.container.vaultWriteLock.runExclusively {
                    app.container.imageMigrationManager.performMigrationLocked()
                    app.container.legacyDocumentMigrationManager.performMigrationLocked()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e(
                    "MainActivity",
                    "Startup migration failed: ${e.javaClass.simpleName}"
                )
            }
        }

        setContent {
            CardKeeperApp()
        }

        // KARDS-303: silently reconcile Pro entitlement after unlock.
        reconcileBilling(app)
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
            } catch (e: Exception) {
                e.printStackTrace()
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
