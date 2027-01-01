package com.impactflowlabs.cardkeeper.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.R
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import com.impactflowlabs.cardkeeper.ui.document.CategorySecurityPolicy
import com.impactflowlabs.cardkeeper.util.BiometricAuthHelper
import com.impactflowlabs.cardkeeper.util.SecureClipboardHelper
import com.impactflowlabs.cardkeeper.util.findFragmentActivity
import kotlinx.coroutines.launch

object CardKeeperDestinations {
    const val HOME_ROUTE = "home?tab={tab}"
    const val ADD_DOCUMENT_ROUTE =
            "add_document?qualifiedTypeId={qualifiedTypeId}&recordId={recordId}&autoScan={autoScan}"
    const val VIEW_DOCUMENT_ROUTE =
        "view_document/{recordId}?showBarcode={showBarcode}&showExport={showExport}"
    const val SEARCH_ROUTE = "search"
    const val SETTINGS_ROUTE = "settings"
    const val EXPIRATIONS_ROUTE = "expirations"
    const val REGION_PACKS_ROUTE = "region_packs"
}

@Composable
fun CardKeeperNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    pendingRecordId: String? = null,
    onPendingRecordIdConsumed: () -> Unit = {}
) {
    var proUpsellTrigger by remember { mutableStateOf<ProTrigger?>(null) }
    Box(modifier = modifier) {
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.fillMaxSize()
        ) {
            composable(
                route = CardKeeperDestinations.HOME_ROUTE,
                arguments = listOf(navArgument("tab") {
                    type = NavType.IntType
                    defaultValue = -1  // -1 means no tab change
                })
            ) { backStackEntry ->
                val targetTab = backStackEntry.arguments?.getInt("tab") ?: -1
                val homeViewModel: com.impactflowlabs.cardkeeper.ui.viewmodel.HomeViewModel =
                    androidx.lifecycle.viewmodel.compose.viewModel(
                        factory = com.impactflowlabs.cardkeeper.ui.viewmodel.AppViewModelProvider.Factory
                    )
                val context = LocalContext.current
                val isPro by remember(context) {
                    (context.applicationContext as CardKeeperApplication).container.billingRepository.isPro
                }.collectAsState()
                val enabledPackIds = com.impactflowlabs.cardkeeper.pack.rememberEnabledRegionPackIds(context)
                val packCountriesByPackId = com.impactflowlabs.cardkeeper.pack.rememberPackCountriesByPackId(context)
                val packDocumentTypes = com.impactflowlabs.cardkeeper.pack.rememberBundledPackDocumentTypes(context, enabledPackIds)
                val localeTag = remember(context) {
                    com.impactflowlabs.cardkeeper.util.AppLanguage.effectiveLocaleTag(context)
                }
                val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }

                // Observe global snackbar messages
                LaunchedEffect(Unit) {
                    com.impactflowlabs.cardkeeper.ui.common.SnackbarManager.messages.collect { message ->
                        snackbarHostState.showSnackbar(
                            message = message.message,
                            actionLabel = message.actionLabel,
                            withDismissAction = message.withDismissAction,
                            duration = androidx.compose.material3.SnackbarDuration.Short
                        )
                    }
                }

                // Use key() to force stable composition and prevent rendering glitches
                androidx.compose.runtime.key("home_screen_stable") {
                    com.impactflowlabs.cardkeeper.ui.home.HomeScreen(
                        navigateToSearch = {
                            navController.navigate(CardKeeperDestinations.SEARCH_ROUTE)
                        },
                        navigateToSettings = {
                            navController.navigate(CardKeeperDestinations.SETTINGS_ROUTE)
                        },
                        navigateToDocumentEntry = { qualifiedTypeId ->
                            navController.navigate(
                                "add_document?qualifiedTypeId=${android.net.Uri.encode(qualifiedTypeId)}"
                            )
                        },
                        navigateToScanDocument = {
                            navController.navigate(
                                "add_document?qualifiedTypeId=${android.net.Uri.encode("global:credit_card")}&autoScan=true"
                            )
                        },
                        navigateToDocumentView = { recordId ->
                            navController.navigate("view_document/${android.net.Uri.encode(recordId)}")
                        },
                        navigateToDocumentBarcode = { recordId ->
                            navController.navigate(
                                "view_document/${android.net.Uri.encode(recordId)}?showBarcode=true"
                            )
                        },
                        navigateToDocumentExport = { recordId ->
                            navController.navigate(
                                "view_document/${android.net.Uri.encode(recordId)}?showExport=true"
                            )
                        },
                        onCopyPrimaryNumber = { record, number ->
                            val copy = {
                                SecureClipboardHelper.copy(
                                    context = context,
                                    label = number.label,
                                    text = number.value,
                                    sensitive = number.sensitive
                                )
                            }
                            val activity = context.findFragmentActivity()
                            if (
                                activity != null &&
                                CategorySecurityPolicy.requiresBiometricForReveal(
                                    record.category,
                                    number.sensitive
                                )
                            ) {
                                BiometricAuthHelper(
                                    activity = activity,
                                    onSuccess = copy,
                                    onError = { error ->
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.ui_auth_failed_format, error),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                ).authenticate(
                                    title = context.getString(R.string.ui_auth_required),
                                    subtitle = context.getString(R.string.ui_copy_sensitive_number)
                                )
                            } else {
                                copy()
                            }
                        },
                        viewModel = homeViewModel,
                        initialTab = if (targetTab >= 0) targetTab else null,
                        enabledPackIds = enabledPackIds,
                        packCountriesByPackId = packCountriesByPackId,
                        packDocumentTypes = packDocumentTypes,
                        localeTag = localeTag,
                        isPro = isPro,
                        snackbarHostState = snackbarHostState
                    )
                }
            }
            composable(route = CardKeeperDestinations.SEARCH_ROUTE) {
                val searchViewModel: com.impactflowlabs.cardkeeper.ui.viewmodel.SearchViewModel =
                    androidx.lifecycle.viewmodel.compose.viewModel(
                        factory = com.impactflowlabs.cardkeeper.ui.viewmodel.AppViewModelProvider.Factory
                    )
                com.impactflowlabs.cardkeeper.ui.search.SearchRoute(
                    onNavigateBack = {
                        navController.popBackStack()
                    },
                    onDocumentResultClick = { recordId ->
                        navController.navigate("view_document/${android.net.Uri.encode(recordId)}")
                    },
                    viewModel = searchViewModel
                )
            }
            settingsDestination(navController) { trigger -> proUpsellTrigger = trigger }
            regionPacksDestination(navController) { trigger -> proUpsellTrigger = trigger }
            composable(route = CardKeeperDestinations.EXPIRATIONS_ROUTE) {
                com.impactflowlabs.cardkeeper.ui.settings.ExpirationsRoute(
                    navigateBack = { navController.popBackStack() },
                    onItemClick = { route -> navController.navigate(route) }
                )
            }
            composable(
                route = CardKeeperDestinations.ADD_DOCUMENT_ROUTE,
                arguments = listOf(
                    navArgument("qualifiedTypeId") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("recordId") {
                        type = NavType.StringType
                        defaultValue = ""
                        nullable = true
                    },
                    navArgument("autoScan") {
                        type = NavType.BoolType
                        defaultValue = false
                    }
                )
            ) { backStackEntry ->
                val qualifiedTypeId = backStackEntry.arguments?.getString("qualifiedTypeId").orEmpty()
                val recordId = backStackEntry.arguments?.getString("recordId")?.takeIf { it.isNotBlank() }
                val autoScan = backStackEntry.arguments?.getBoolean("autoScan") == true
                com.impactflowlabs.cardkeeper.ui.document.DynamicAddDocumentRoute(
                    qualifiedTypeId = qualifiedTypeId,
                    recordId = recordId,
                    autoScan = autoScan,
                    navigateBack = { savedTab ->
                        if (savedTab != null) {
                            navController.navigate("home?tab=$savedTab") {
                                popUpTo("home") { inclusive = false }
                                launchSingleTop = true
                            }
                        } else {
                            navController.popBackStack()
                        }
                    },
                    onRequestProUpgrade = { trigger -> proUpsellTrigger = trigger }
                )
            }
            composable(
                route = CardKeeperDestinations.VIEW_DOCUMENT_ROUTE,
                arguments = listOf(
                    navArgument("recordId") { type = NavType.StringType },
                    navArgument("showBarcode") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                    navArgument("showExport") {
                        type = NavType.BoolType
                        defaultValue = false
                    }
                )
            ) { backStackEntry ->
                val recordId = backStackEntry.arguments?.getString("recordId").orEmpty()
                com.impactflowlabs.cardkeeper.ui.document.ViewDocumentRoute(
                    recordId = recordId,
                    navigateBack = { navController.popBackStack() },
                    initialShowBarcode = backStackEntry.arguments?.getBoolean("showBarcode") == true,
                    initialShowExport = backStackEntry.arguments?.getBoolean("showExport") == true,
                    onEditRoute = { route -> navController.navigate(route) },
                    onRequestProUpgrade = { trigger -> proUpsellTrigger = trigger }
                )
            }
        }

        // Notification taps open the document detail once the nav graph is ready.
        LaunchedEffect(pendingRecordId) {
            if (!pendingRecordId.isNullOrBlank()) {
                navController.navigate("view_document/${android.net.Uri.encode(pendingRecordId)}")
                onPendingRecordIdConsumed()
            }
        }

        proUpsellTrigger?.let { trigger ->
            val context = LocalContext.current
            val app = context.applicationContext as CardKeeperApplication
            val billingRepository = remember(app) { app.container.billingRepository }
            val proState by billingRepository.state.collectAsState()
            val scope = rememberCoroutineScope()
            val hostActivity = remember(context) { context.findFragmentActivity() }
            val staleMessage = remember(trigger) { proState.message }
            LaunchedEffect(trigger) {
                if (staleMessage != null) billingRepository.clearMessageIf(staleMessage)
                billingRepository.reconcile()
            }
            com.impactflowlabs.cardkeeper.ui.monetization.ProUpgradeBottomSheet(
                trigger = trigger,
                proState = proState,
                onBuy = {
                    hostActivity?.let { activity ->
                        scope.launch { billingRepository.startPurchase(activity) }
                    }
                },
                onRestore = { scope.launch { billingRepository.restorePurchases() } },
                onDismiss = { proUpsellTrigger = null }
            )
        }
    }
}
