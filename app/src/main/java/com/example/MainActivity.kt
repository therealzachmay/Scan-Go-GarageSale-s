package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.configureAppCheck
import com.example.data.auth.attemptAutoSignIn
import com.example.data.auth.signOut
import com.example.data.repository.SalesRepository
import com.example.ui.AppTab
import com.example.ui.MainViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CheckoutPassSheet
import com.example.ui.screens.MySalesScreen
import com.example.ui.screens.NearbySalesScreen
import com.example.ui.screens.PosterStudioScreen
import com.example.ui.screens.PrintExportSheet
import com.example.ui.screens.ScanViewScreen
import com.example.ui.screens.StrategyCoachSheet
import com.example.ui.theme.ScanGoTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {

    private var deepLinkSaleCode by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Initialize Firebase App Check with launch intent BEFORE Compose UI, ViewModels, or Firebase ops.
        configureAppCheck(this, intent)

        // Extract optional /s/{saleCode} deep link from scanned QR code URL
        deepLinkSaleCode = extractSaleCode(intent)

        enableEdgeToEdge()
        setContent {
            ScanGoTheme {
                ScanGoRootApp(
                    incomingSaleCode = deepLinkSaleCode,
                    onConsumeIncomingSaleCode = { deepLinkSaleCode = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSaleCode(intent)?.let { deepLinkSaleCode = it }
    }

    private fun extractSaleCode(intent: Intent?): String? {
        val data = intent?.data ?: return null
        val segments = data.pathSegments
        val idx = segments.indexOf("s")
        return if (idx != -1 && idx + 1 < segments.size) {
            segments[idx + 1].trim().takeIf { it.isNotBlank() }
        } else {
            null
        }
    }
}

@Composable
private fun ScanGoRootApp(
    incomingSaleCode: String?,
    onConsumeIncomingSaleCode: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    if (currentUser == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        }
    } else {
        val uid = currentUser!!.uid
        key(uid) {
            val viewModel: MainViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val appCtx = context.applicationContext
                        MainViewModel(
                            appContext = appCtx,
                            userId = uid,
                            salesRepository = SalesRepository(appCtx)
                        )
                    }
                }
            )

            LaunchedEffect(incomingSaleCode) {
                if (!incomingSaleCode.isNullOrBlank()) {
                    viewModel.handleIncomingSaleCode(incomingSaleCode)
                    onConsumeIncomingSaleCode()
                }
            }

            AuthenticatedAppScaffold(
                viewModel = viewModel,
                credentialManager = credentialManager,
                onSignOut = {
                    signOut(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = { currentUser = null }
                    )
                },
                onAccountDeleted = { currentUser = null }
            )
        }
    }
}

@Composable
private fun AuthenticatedAppScaffold(
    viewModel: MainViewModel,
    credentialManager: CredentialManager,
    onSignOut: () -> Unit,
    onAccountDeleted: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val studioForm by viewModel.studioState.collectAsStateWithLifecycle()
    val hostSalesState by viewModel.hostSalesState.collectAsStateWithLifecycle()
    val publicSalesState by viewModel.publicSalesState.collectAsStateWithLifecycle()
    val scannedSaleState by viewModel.scannedSaleState.collectAsStateWithLifecycle()
    val billingStatus by viewModel.billingStatus.collectAsStateWithLifecycle()
    val isUnlocking by viewModel.isUnlocking.collectAsStateWithLifecycle()
    val isDeletingAccount by viewModel.isDeletingAccount.collectAsStateWithLifecycle()
    val checkoutTarget by viewModel.checkoutTarget.collectAsStateWithLifecycle()
    val showCheckoutSheet by viewModel.showCheckoutSheet.collectAsStateWithLifecycle()
    val showPrintSheet by viewModel.showPrintSheet.collectAsStateWithLifecycle()
    val showCoachSheet by viewModel.showCoachSheet.collectAsStateWithLifecycle()
    val aiCoachState by viewModel.aiCoachState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.messages.collectLatest { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        AppTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        AppTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (selectedTab) {
                        AppTab.STUDIO -> PosterStudioScreen(
                            form = studioForm,
                            qrBaseUrl = viewModel.getQrBaseUrl(),
                            onUpdateForm = viewModel::updateStudio,
                            onTogglePayment = viewModel::togglePaymentMethod,
                            onAddTag = viewModel::addHighlightTag,
                            onRemoveTag = viewModel::removeHighlightTag,
                            onNewDraft = viewModel::startNewPosterDraft,
                            onSaveDraft = { viewModel.saveDraft() },
                            onUnlockClick = viewModel::openCheckoutForCurrentPoster,
                            onPrintClick = { viewModel.openPrintSheet() },
                            onPreviewQrClick = {
                                viewModel.previewLocalSaleInScanView(studioForm.asGarageSale())
                            },
                            onPolishWithAi = viewModel::polishCopyWithAi,
                            onOpenCoach = viewModel::openCoachSheet
                        )
                        AppTab.MY_SALES -> MySalesScreen(
                            state = hostSalesState,
                            qrBaseUrl = viewModel.getQrBaseUrl(),
                            isDeletingAccount = isDeletingAccount,
                            onCreateNew = viewModel::startNewPosterDraft,
                            onEditSale = viewModel::loadSaleIntoStudio,
                            onPrintSale = { sale -> viewModel.openPrintSheet(sale) },
                            onPreviewQr = viewModel::previewLocalSaleInScanView,
                            onTogglePause = viewModel::toggleRainPause,
                            onRenewOrUnlock = viewModel::openCheckoutForRenewal,
                            onDeleteSale = viewModel::deleteSale,
                            onRestorePurchases = viewModel::restorePurchases,
                            onDeleteAccount = {
                                viewModel.deleteAccountAndData(
                                    credentialManager = credentialManager,
                                    onDeleted = onAccountDeleted
                                )
                            },
                            onSignOut = onSignOut
                        )
                        AppTab.SCAN_VIEW -> ScanViewScreen(
                            state = scannedSaleState,
                            onLookupSaleCode = viewModel::handleIncomingSaleCode,
                            onBrowseNearby = { viewModel.selectTab(AppTab.NEARBY) }
                        )
                        AppTab.NEARBY -> NearbySalesScreen(
                            state = publicSalesState,
                            onOpenSalePreview = { sale ->
                                viewModel.handleIncomingSaleCode(sale.saleCode)
                            }
                        )
                    }
                }
            }
        }

        if (showCheckoutSheet) {
            CheckoutPassSheet(
                targetSale = checkoutTarget,
                billingStatus = billingStatus,
                isUnlocking = isUnlocking,
                onDismiss = viewModel::dismissCheckoutSheet,
                onPayWithGooglePlay = viewModel::startPlayBillingCheckout,
                onRetryBilling = viewModel::retryBillingConnection,
                onRestorePurchases = viewModel::restorePurchases,
                onSandboxUnlock = viewModel::triggerSandboxUnlock
            )
        }

        if (showPrintSheet) {
            PrintExportSheet(
                selectedFormat = studioForm.printFormat,
                isUnlocked = studioForm.isUnlocked(),
                isPrinting = studioForm.isPrinting,
                onSelectFormat = { fmt -> viewModel.updateStudio { it.copy(printFormat = fmt) } },
                onPrint = { fmt -> viewModel.exportAndPrint(context, fmt, shareInstead = false) },
                onSharePdf = { fmt -> viewModel.exportAndPrint(context, fmt, shareInstead = true) },
                onUnlockInstead = viewModel::openCheckoutForCurrentPoster,
                onDismiss = viewModel::dismissPrintSheet
            )
        }

        if (showCoachSheet) {
            StrategyCoachSheet(
                state = aiCoachState,
                onAsk = viewModel::askStrategyCoach,
                onDismiss = viewModel::dismissCoachSheet
            )
        }
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.STUDIO -> if (selected) Icons.Filled.Brush else Icons.Outlined.Brush
    AppTab.MY_SALES -> if (selected) Icons.Filled.ListAlt else Icons.Outlined.ListAlt
    AppTab.SCAN_VIEW -> if (selected) Icons.Filled.QrCodeScanner else Icons.Outlined.QrCodeScanner
    AppTab.NEARBY -> if (selected) Icons.Filled.Map else Icons.Outlined.Map
}
