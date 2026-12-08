package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.ChooseSecurityLockDialog
import com.example.ui.components.CurrencyMandanaBackground
import com.example.ui.components.EncryptedBackupPasswordDialog
import com.example.ui.components.SecuritySettingsSheet
import com.example.ui.scanner.CardScannerScreen
import com.example.ui.screens.AuditLogScreen
import com.example.ui.screens.CardEditorScreen
import com.example.ui.screens.LockScreen
import com.example.ui.screens.VaultPasscodeDialog
import com.example.ui.screens.VaultScreen
import com.example.ui.screens.WelcomeGuideScreen
import com.example.ui.theme.VaultCardTheme
import com.example.viewmodel.BackupDialogMode
import com.example.viewmodel.VaultSubScreen
import com.example.viewmodel.VaultTab
import com.example.viewmodel.VaultViewModel

/**
 * Single-activity entry point for VaultCard.
 * - Enforces FLAG_SECURE on the Activity window to block screenshots, screen recording, and recents previews.
 * - Extends FragmentActivity to support AndroidX BiometricPrompt (Fingerprint, Face Lock, Face + PIN, Device PIN).
 * - Automatically locks the vault and hides revealed card details on ON_PAUSE.
 */
class MainActivity : FragmentActivity() {

    private val viewModel: VaultViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Block screenshots, screen recordings, and Recent Apps thumbnail previews
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            VaultCardTheme(themeMode = uiState.themeMode) {
                VaultCardApp(
                    activity = this,
                    viewModel = viewModel
                )
            }
        }
    }

    override fun onPause() {
        super.onPause()
        // Immediately hide any revealed card details and lock when leaving foreground
        viewModel.onAppPaused()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VaultCardApp(
    activity: FragmentActivity,
    viewModel: VaultViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var hasAutoPromptedOnce by rememberSaveable { mutableStateOf(false) }
    var showSecuritySheet by remember { mutableStateOf(false) }

    val showFirstTimeWelcome = uiState.onboardingLoaded && !uiState.hasSeenOnboarding

    // SAF launcher for exporting encrypted vault backup (.vcbak JSON)
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.prepareEncryptedBackupOperation(
                activity = activity,
                mode = BackupDialogMode.EXPORT,
                uri = uri
            )
        }
    }

    // SAF launcher for restoring encrypted vault backup
    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.prepareEncryptedBackupOperation(
                activity = activity,
                mode = BackupDialogMode.RESTORE,
                uri = uri
            )
        }
    }

    // Dismiss sheet automatically whenever vault locks
    LaunchedEffect(uiState.isLocked) {
        if (uiState.isLocked) {
            showSecuritySheet = false
        }
    }

    // Prompt biometric/PIN unlock once on launch after first-time welcome has been seen
    LaunchedEffect(
        uiState.isLocked,
        uiState.onboardingLoaded,
        uiState.hasSeenOnboarding,
        uiState.showSecuritySetupPrompt
    ) {
        if (
            uiState.onboardingLoaded &&
            uiState.hasSeenOnboarding &&
            uiState.isLocked &&
            !uiState.showSecuritySetupPrompt &&
            !hasAutoPromptedOnce
        ) {
            hasAutoPromptedOnce = true
            viewModel.unlockVault(activity)
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.dismissSnackbar()
        }
    }

    when {
        showFirstTimeWelcome -> {
            WelcomeGuideScreen(
                isFirstLaunch = true,
                onFinish = {
                    viewModel.completeFirstTimeOnboarding()
                }
            )
        }

        uiState.isLocked -> {
            LockScreen(
                onUnlockClick = { viewModel.unlockVault(activity) },
                currentAuthPreference = uiState.authPreference,
                onChangeSecurityMethodClick = { viewModel.openSecuritySetupPrompt() }
            )
        }

        uiState.showHowToUseGuide -> {
            WelcomeGuideScreen(
                isFirstLaunch = false,
                onFinish = { viewModel.closeHowToUseGuide() }
            )
        }

        uiState.subScreen == VaultSubScreen.SCANNER -> {
            CardScannerScreen(
                onClose = { viewModel.closeSubScreen() },
                onScanAborted = { draft -> viewModel.onScanAborted(draft) },
                onManualEntry = { viewModel.openManualEditor() },
                onScanComplete = { draft -> viewModel.onScanCompleted(draft) }
            )
        }

        uiState.subScreen == VaultSubScreen.EDITOR -> {
            CardEditorScreen(
                existingCard = uiState.editingCard,
                scannedDraft = uiState.scannedDraft,
                allExistingCards = uiState.cards,
                onBack = { viewModel.closeSubScreen() },
                onRescanClick = { viewModel.openScanner() },
                onSave = { card, isEdit -> viewModel.saveCard(card, isEdit) }
            )
        }

        else -> {
            CurrencyMandanaBackground {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        border = androidx.compose.foundation.BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Shield,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .padding(7.dp)
                                                .size(20.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = stringResource(R.string.app_name),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${uiState.authPreference.title} · ${uiState.themeMode.label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { viewModel.cycleThemeMode() },
                                    modifier = Modifier.testTag("theme_toggle_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Palette,
                                        contentDescription = stringResource(R.string.action_toggle_theme),
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                IconButton(
                                    onClick = { showSecuritySheet = true },
                                    modifier = Modifier.testTag("lock_now_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = stringResource(R.string.sheet_security_title),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                titleContentColor = MaterialTheme.colorScheme.onSurface,
                                actionIconContentColor = MaterialTheme.colorScheme.onSurface
                            )
                        )
                    },
                    bottomBar = {
                        val navItemColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurface
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            tonalElevation = 10.dp
                        ) {
                            // Left Tab: Vault
                            NavigationBarItem(
                                selected = uiState.activeTab == VaultTab.VAULT,
                                onClick = { viewModel.selectTab(VaultTab.VAULT) },
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.activeTab == VaultTab.VAULT) {
                                            Icons.Filled.CreditCard
                                        } else {
                                            Icons.Outlined.CreditCard
                                        },
                                        contentDescription = stringResource(R.string.nav_vault)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.nav_vault),
                                        fontWeight = if (uiState.activeTab == VaultTab.VAULT) FontWeight.Bold else FontWeight.SemiBold
                                    )
                                },
                                colors = navItemColors,
                                modifier = Modifier.testTag("nav_tab_vault")
                            )

                            // Middle Tab: Scan Card (Centered between Vault and Access Log)
                            NavigationBarItem(
                                selected = uiState.activeTab == VaultTab.SCAN,
                                onClick = { viewModel.selectTab(VaultTab.SCAN) },
                                icon = {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(
                                                brush = Brush.linearGradient(
                                                    colors = listOf(
                                                        MaterialTheme.colorScheme.primary,
                                                        MaterialTheme.colorScheme.secondary
                                                    )
                                                )
                                            )
                                            .border(
                                                width = 1.5.dp,
                                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f),
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DocumentScanner,
                                            contentDescription = "Scan Card",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = "Scan Card",
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = Color.Transparent,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    unselectedTextColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("nav_tab_scan")
                            )

                            // Right Tab: Access Log
                            NavigationBarItem(
                                selected = uiState.activeTab == VaultTab.AUDIT_LOG,
                                onClick = { viewModel.selectTab(VaultTab.AUDIT_LOG) },
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.activeTab == VaultTab.AUDIT_LOG) {
                                            Icons.Filled.History
                                        } else {
                                            Icons.Outlined.History
                                        },
                                        contentDescription = stringResource(R.string.nav_access_log)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.nav_access_log),
                                        fontWeight = if (uiState.activeTab == VaultTab.AUDIT_LOG) FontWeight.Bold else FontWeight.SemiBold
                                    )
                                },
                                colors = navItemColors,
                                modifier = Modifier.testTag("nav_tab_audit_log")
                            )
                        }
                    }
                ) { innerPadding ->
                    when (uiState.activeTab) {
                        VaultTab.VAULT, VaultTab.SCAN -> {
                            VaultScreen(
                                cards = uiState.cards,
                                searchQuery = uiState.cardSearchQuery,
                                selectedBankFolder = uiState.selectedBankFolder,
                                filterFavoritesOnly = uiState.filterFavoritesOnly,
                                filterCardType = uiState.filterCardType,
                                cardSortOption = uiState.cardSortOption,
                                revealedCardId = uiState.revealedCardId,
                                revealCountdownSeconds = uiState.revealCountdownSeconds,
                                clipboardCountdownSeconds = uiState.clipboardCountdownSeconds,
                                clipboardFieldLabel = uiState.clipboardFieldLabel,
                                onSearchQueryChange = viewModel::updateCardSearchQuery,
                                onSelectBankFolder = viewModel::selectBankFolder,
                                onToggleFavoritesFilter = viewModel::toggleFavoritesFilter,
                                onSelectCardTypeFilter = viewModel::selectCardTypeFilter,
                                onSelectCardSortOption = viewModel::selectCardSortOption,
                                onScanCardClick = viewModel::openScanner,
                                onAddManualClick = viewModel::openManualEditor,
                                onToggleFavoriteCard = viewModel::toggleFavoriteCard,
                                onToggleReveal = { card -> viewModel.toggleRevealCard(activity, card) },
                                onCopyNumber = { card -> viewModel.copyCardNumber(activity, card) },
                                onCopyCvv = { card -> viewModel.copyCardCvv(activity, card) },
                                onEditCard = { card -> viewModel.requestEditCard(activity, card) },
                                onDeleteCard = { card -> viewModel.requestDeleteCard(activity, card) },
                                onClearClipboardNow = viewModel::clearClipboardNow,
                                modifier = Modifier.padding(innerPadding)
                            )
                        }

                        VaultTab.AUDIT_LOG -> {
                            AuditLogScreen(
                                logs = uiState.auditLogs,
                                cards = uiState.cards,
                                searchQuery = uiState.auditSearchQuery,
                                selectedFilter = uiState.auditFilterAction,
                                selectedCardLabel = uiState.auditFilterCardLabel,
                                selectedDateFilter = uiState.auditDateFilter,
                                onSearchQueryChange = viewModel::updateAuditSearchQuery,
                                onFilterChange = viewModel::updateAuditFilter,
                                onCardFilterChange = viewModel::updateAuditCardFilter,
                                onDateFilterChange = viewModel::updateAuditDateFilter,
                                onExportPdfToUri = { uri, filteredLogs ->
                                    viewModel.exportPdfReportToUri(activity, uri, filteredLogs)
                                },
                                onSharePdfReport = { filteredLogs ->
                                    viewModel.sharePdfReportNow(activity, filteredLogs)
                                },
                                onClearHistoryAuthenticated = {
                                    viewModel.requestClearAuditHistory(activity)
                                },
                                modifier = Modifier.padding(innerPadding)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSecuritySheet && !uiState.isLocked) {
        SecuritySettingsSheet(
            selectedAuthPreference = uiState.authPreference,
            selectedThemeMode = uiState.themeMode,
            hasVaultPinConfigured = uiState.hasVaultPinConfigured,
            onSelectAndActivateAuthPreference = { preference ->
                viewModel.selectAndActivateAuthPreference(activity, preference)
            },
            onSelectThemeMode = viewModel::selectThemeMode,
            onChangeVaultPinClick = viewModel::openSetOrChangeVaultPin,
            onExportEncryptedBackupClick = {
                showSecuritySheet = false
                exportBackupLauncher.launch("VaultCard_Encrypted_Backup.vcbak")
            },
            onRestoreEncryptedBackupClick = {
                showSecuritySheet = false
                restoreBackupLauncher.launch(arrayOf("*/*"))
            },
            onHowToUseClick = viewModel::openHowToUseGuide,
            onLockNowClick = viewModel::lockVaultNow,
            onFeedbackMessage = viewModel::showMessage,
            onDismiss = { showSecuritySheet = false }
        )
    }

    // Security lock selection & immediate activation dialog
    if (uiState.showSecuritySetupPrompt) {
        ChooseSecurityLockDialog(
            currentPreference = uiState.authPreference,
            onSelectAndActivate = { preference ->
                viewModel.selectAndActivateAuthPreference(activity, preference)
            },
            onDismiss = {
                viewModel.dismissSecuritySetupPrompt()
            }
        )
    }

    // Encrypted backup export / restore password dialog
    uiState.pendingBackupOperation?.let { backupOp ->
        EncryptedBackupPasswordDialog(
            operation = backupOp,
            onSubmitPassword = { password, onError ->
                viewModel.executeBackupOperation(activity, password, onError)
            },
            onDismiss = viewModel::cancelBackupOperation
        )
    }

    // Fallback Vault Passcode modal (shown when Vault 6-Digit PIN mode is chosen or device has no screen lock)
    uiState.pendingPinRequest?.let { request ->
        VaultPasscodeDialog(
            request = request,
            onSubmit = viewModel::submitFallbackPin,
            onDismiss = viewModel::cancelFallbackPin
        )
    }
}
