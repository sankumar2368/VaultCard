package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.VaultDatabase
import com.example.data.repository.ThemePreferencesRepository
import com.example.data.repository.VaultRepository
import com.example.domain.AuditActionType
import com.example.domain.AuditDateFilter
import com.example.domain.AuditLogEntry
import com.example.domain.AuthPreference
import com.example.domain.CardSortOption
import com.example.domain.CardType
import com.example.domain.PaymentCard
import com.example.domain.ScannedCardDraft
import com.example.domain.ThemeMode
import com.example.security.BiometricAuthManager
import com.example.security.EncryptedBackupManager
import com.example.security.KeystoreCryptoManager
import com.example.security.SecureClipboardManager
import com.example.security.VaultPasscodeManager
import com.example.util.AuditReportPdfExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class VaultTab { VAULT, SCAN, AUDIT_LOG }

enum class VaultSubScreen { NONE, SCANNER, EDITOR }

enum class BackupDialogMode { EXPORT, RESTORE }

data class PendingFallbackPinRequest(
    val title: String,
    val subtitle: String,
    val isFirstTimeSetup: Boolean,
    val targetLabelForAudit: String = "Vault Lock",
    val errorMessage: String? = null,
    val onVerified: (authMethod: String) -> Unit
)

data class PendingBackupOperation(
    val mode: BackupDialogMode,
    val targetUri: Uri
)

data class VaultUiState(
    val isLocked: Boolean = true,
    val isAuthPromptActive: Boolean = false,
    val activeTab: VaultTab = VaultTab.VAULT,
    val subScreen: VaultSubScreen = VaultSubScreen.NONE,
    val cards: List<PaymentCard> = emptyList(),
    val auditLogs: List<AuditLogEntry> = emptyList(),
    val revealedCardId: Long? = null,
    val revealCountdownSeconds: Int? = null,
    // Vault filters & folders
    val cardSearchQuery: String = "",
    val selectedBankFolder: String? = null,
    val filterFavoritesOnly: Boolean = false,
    val filterCardType: CardType? = null,
    val cardSortOption: CardSortOption = CardSortOption.RECENTLY_ACCESSED,
    // Audit log filters
    val auditSearchQuery: String = "",
    val auditFilterAction: AuditActionType? = null,
    val auditFilterCardLabel: String? = null,
    val auditDateFilter: AuditDateFilter = AuditDateFilter.ALL_TIME,
    // Editor & scanner
    val editingCard: PaymentCard? = null,
    val scannedDraft: ScannedCardDraft? = null,
    val lastAuthMethod: String = "Face Lock + PIN",
    // Clipboard countdown
    val clipboardCountdownSeconds: Int? = null,
    val clipboardFieldLabel: String? = null,
    // Themes & security setup
    val themeMode: ThemeMode = ThemeMode.OBSIDIAN_GOLD,
    val authPreference: AuthPreference = AuthPreference.FACE_OR_PIN,
    val hasVaultPinConfigured: Boolean = false,
    val onboardingLoaded: Boolean = false,
    val hasSeenOnboarding: Boolean = true,
    val hasConfiguredSecurity: Boolean = true,
    val showSecuritySetupPrompt: Boolean = false,
    val showHowToUseGuide: Boolean = false,
    val pendingBackupOperation: PendingBackupOperation? = null,
    val snackbarMessage: String? = null,
    val pendingPinRequest: PendingFallbackPinRequest? = null
)

class VaultViewModel(application: Application) : AndroidViewModel(application) {

    private val cryptoManager = KeystoreCryptoManager()
    private val database = VaultDatabase.getInstance(application)
    private val repository = VaultRepository(
        cardDao = database.cardDao(),
        auditLogDao = database.auditLogDao(),
        cryptoManager = cryptoManager
    )
    private val themeRepository = ThemePreferencesRepository(application)
    private val biometricAuthManager = BiometricAuthManager(application)
    private val passcodeManager = VaultPasscodeManager(application, cryptoManager)
    private val clipboardManager = SecureClipboardManager(application, viewModelScope)

    private val _uiState = MutableStateFlow(VaultUiState())
    val uiState: StateFlow<VaultUiState> = _uiState.asStateFlow()

    private var revealTimerJob: Job? = null

    init {
        _uiState.update { it.copy(hasVaultPinConfigured = passcodeManager.hasPasscodeConfigured()) }
        viewModelScope.launch {
            combine(
                themeRepository.hasSeenOnboarding,
                themeRepository.hasConfiguredSecurity
            ) { seen, configured -> seen to configured }
                .collect { (seen, configured) ->
                    _uiState.update { state ->
                        state.copy(
                            onboardingLoaded = true,
                            hasSeenOnboarding = seen,
                            hasConfiguredSecurity = configured
                        )
                    }
                }
        }
        viewModelScope.launch {
            combine(
                repository.cards,
                repository.auditLogs,
                themeRepository.themeMode,
                themeRepository.authPreference,
                combine(
                    clipboardManager.remainingSeconds,
                    clipboardManager.copiedFieldLabel
                ) { sec, label -> sec to label }
            ) { cards, logs, theme, authPref, clipPair ->
                FiveTuple(cards, logs, theme, authPref, clipPair)
            }.collect { (cards, logs, theme, authPref, clipPair) ->
                _uiState.update { state ->
                    state.copy(
                        cards = cards,
                        auditLogs = logs,
                        themeMode = theme,
                        authPreference = authPref,
                        clipboardCountdownSeconds = clipPair.first,
                        clipboardFieldLabel = clipPair.second
                    )
                }
            }
        }
    }

    /**
     * Automatically hides all revealed card details and locks the vault on ON_PAUSE.
     */
    fun onAppPaused() {
        hideRevealedDetails()
        val currentlyAuthenticating = _uiState.value.isAuthPromptActive
        if (!currentlyAuthenticating) {
            _uiState.update {
                it.copy(
                    isLocked = true,
                    subScreen = VaultSubScreen.NONE,
                    activeTab = if (it.activeTab == VaultTab.SCAN) VaultTab.VAULT else it.activeTab,
                    pendingPinRequest = null
                )
            }
        }
    }

    fun lockVaultNow() {
        hideRevealedDetails()
        clipboardManager.clearClipboardNow()
        _uiState.update {
            it.copy(
                isLocked = true,
                subScreen = VaultSubScreen.NONE,
                activeTab = if (it.activeTab == VaultTab.SCAN) VaultTab.VAULT else it.activeTab,
                pendingPinRequest = null
            )
        }
    }

    fun unlockVault(activity: FragmentActivity) {
        authenticateAction(
            activity = activity,
            title = "Unlock VaultCard",
            subtitle = "Authenticate to access your encrypted card vault",
            targetLabelForAudit = "Vault Unlock"
        ) { authMethod ->
            _uiState.update {
                it.copy(
                    isLocked = false,
                    lastAuthMethod = authMethod
                )
            }
        }
    }

    fun toggleFavoriteCard(card: PaymentCard) {
        viewModelScope.launch {
            repository.toggleFavorite(card)
            val msg = if (!card.isFavorite) {
                "Pinned ${card.displayTitle} to Favourites"
            } else {
                "Removed ${card.displayTitle} from Favourites"
            }
            _uiState.update { it.copy(snackbarMessage = msg) }
        }
    }

    fun toggleRevealCard(activity: FragmentActivity, card: PaymentCard) {
        if (_uiState.value.revealedCardId == card.id) {
            hideRevealedDetails()
            return
        }
        authenticateAction(
            activity = activity,
            title = "Reveal Card Details",
            subtitle = "Verify identity to reveal ${card.auditLabel}",
            targetLabelForAudit = card.auditLabel
        ) { authMethod ->
            revealCardWithAutoHide(card.id)
            _uiState.update { it.copy(lastAuthMethod = authMethod) }
            viewModelScope.launch {
                repository.recordCardAccessed(
                    card = card,
                    actionType = AuditActionType.DETAILS_VIEWED,
                    authMethod = authMethod
                )
            }
        }
    }

    fun copyCardNumber(activity: FragmentActivity, card: PaymentCard) {
        authenticateAction(
            activity = activity,
            title = "Copy Card Number",
            subtitle = "Verify identity to copy number for ${card.displayTitle}",
            targetLabelForAudit = card.auditLabel
        ) { authMethod ->
            clipboardManager.copySensitive(
                label = "Card Number",
                value = card.digits,
                autoClearSeconds = SecureClipboardManager.DEFAULT_CLEAR_SECONDS
            )
            _uiState.update {
                it.copy(
                    lastAuthMethod = authMethod,
                    snackbarMessage = "Card number copied · Auto-clears in 30s"
                )
            }
            viewModelScope.launch {
                repository.recordCardAccessed(
                    card = card,
                    actionType = AuditActionType.NUMBER_COPIED,
                    authMethod = authMethod
                )
            }
        }
    }

    fun copyCardCvv(activity: FragmentActivity, card: PaymentCard) {
        authenticateAction(
            activity = activity,
            title = "Copy Security Code (CVV)",
            subtitle = "Verify identity to copy CVV for ${card.displayTitle}",
            targetLabelForAudit = card.auditLabel
        ) { authMethod ->
            clipboardManager.copySensitive(
                label = "CVV",
                value = card.cvv,
                autoClearSeconds = SecureClipboardManager.DEFAULT_CLEAR_SECONDS
            )
            _uiState.update {
                it.copy(
                    lastAuthMethod = authMethod,
                    snackbarMessage = "CVV copied · Auto-clears in 30s"
                )
            }
            viewModelScope.launch {
                repository.recordCardAccessed(
                    card = card,
                    actionType = AuditActionType.CVV_COPIED,
                    authMethod = authMethod
                )
            }
        }
    }

    fun requestEditCard(activity: FragmentActivity, card: PaymentCard) {
        authenticateAction(
            activity = activity,
            title = "Edit Card Details",
            subtitle = "Verify identity to edit ${card.auditLabel}",
            targetLabelForAudit = card.auditLabel
        ) { authMethod ->
            hideRevealedDetails()
            _uiState.update {
                it.copy(
                    lastAuthMethod = authMethod,
                    editingCard = card,
                    scannedDraft = null,
                    subScreen = VaultSubScreen.EDITOR
                )
            }
        }
    }

    fun requestDeleteCard(activity: FragmentActivity, card: PaymentCard) {
        authenticateAction(
            activity = activity,
            title = "Delete Card",
            subtitle = "Verify identity to permanently remove ${card.auditLabel}",
            targetLabelForAudit = card.auditLabel
        ) { authMethod ->
            hideRevealedDetails()
            viewModelScope.launch {
                repository.deleteCard(card, authMethod)
                _uiState.update {
                    it.copy(snackbarMessage = "${card.displayTitle} removed from vault")
                }
            }
        }
    }

    fun requestClearAuditHistory(activity: FragmentActivity) {
        authenticateAction(
            activity = activity,
            title = "Clear Activity Audit Log",
            subtitle = "Authenticate to clear prior activity logs",
            targetLabelForAudit = "Activity Audit Log"
        ) { authMethod ->
            viewModelScope.launch {
                repository.clearAuditHistory(authMethod)
                _uiState.update {
                    it.copy(snackbarMessage = "Activity history cleared & recorded")
                }
            }
        }
    }

    fun exportPdfReportToUri(context: Context, uri: Uri, filteredLogs: List<AuditLogEntry>) {
        viewModelScope.launch {
            val resultMessage = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        AuditReportPdfExporter.writePdfToStream(
                            logs = filteredLogs,
                            totalCardsCount = _uiState.value.cards.size,
                            outputStream = out
                        )
                    }
                    "PDF Activity Report saved (${filteredLogs.size} events)"
                } catch (e: Exception) {
                    "Failed to save PDF report: ${e.message ?: "Error"}"
                }
            }
            _uiState.update { it.copy(snackbarMessage = resultMessage) }
        }
    }

    fun sharePdfReportNow(context: Context, filteredLogs: List<AuditLogEntry>) {
        val msg = AuditReportPdfExporter.exportAndSharePdfReport(
            context = context,
            logs = filteredLogs,
            totalCardsCount = _uiState.value.cards.size
        )
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun prepareEncryptedBackupOperation(
        activity: FragmentActivity,
        mode: BackupDialogMode,
        uri: Uri
    ) {
        val actionTitle = if (mode == BackupDialogMode.EXPORT) {
            "Export Encrypted Vault Backup"
        } else {
            "Restore Encrypted Vault Backup"
        }
        authenticateAction(
            activity = activity,
            title = actionTitle,
            subtitle = "Verify identity before accessing encrypted backup",
            targetLabelForAudit = actionTitle
        ) { authMethod ->
            _uiState.update {
                it.copy(
                    lastAuthMethod = authMethod,
                    pendingBackupOperation = PendingBackupOperation(mode = mode, targetUri = uri)
                )
            }
        }
    }

    fun cancelBackupOperation() {
        _uiState.update { it.copy(pendingBackupOperation = null) }
    }

    fun executeBackupOperation(
        context: Context,
        password: String,
        onError: (String) -> Unit
    ) {
        val pending = _uiState.value.pendingBackupOperation ?: return
        val authMethod = _uiState.value.lastAuthMethod

        viewModelScope.launch {
            try {
                when (pending.mode) {
                    BackupDialogMode.EXPORT -> {
                        val cardsSnapshot = repository.getAllDecryptedCardsSnapshot()
                        if (cardsSnapshot.isEmpty()) {
                            onError("Your vault has no cards to export yet.")
                            return@launch
                        }
                        val encryptedJson = withContext(Dispatchers.Default) {
                            EncryptedBackupManager.createEncryptedBackupPayload(cardsSnapshot, password)
                        }
                        withContext(Dispatchers.IO) {
                            context.contentResolver.openOutputStream(pending.targetUri)?.use { out ->
                                out.write(encryptedJson.toByteArray(Charsets.UTF_8))
                            }
                        }
                        repository.recordAuditEvent(
                            cardLabel = "Exported ${cardsSnapshot.size} encrypted card(s)",
                            actionType = AuditActionType.BACKUP_EXPORTED,
                            authMethod = authMethod
                        )
                        _uiState.update {
                            it.copy(
                                pendingBackupOperation = null,
                                snackbarMessage = "Encrypted backup exported (${cardsSnapshot.size} cards)"
                            )
                        }
                    }

                    BackupDialogMode.RESTORE -> {
                        val rawJson = withContext(Dispatchers.IO) {
                            context.contentResolver.openInputStream(pending.targetUri)?.use { input ->
                                input.bufferedReader(Charsets.UTF_8).readText()
                            }.orEmpty()
                        }
                        val decryptedCards = withContext(Dispatchers.Default) {
                            EncryptedBackupManager.decryptBackupPayload(rawJson, password)
                        }
                        val (imported, skipped) = repository.importRestoredCards(
                            incomingCards = decryptedCards,
                            authMethod = authMethod
                        )
                        _uiState.update {
                            it.copy(
                                pendingBackupOperation = null,
                                snackbarMessage = "Restored $imported card(s) · $skipped duplicate(s) skipped"
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                onError(e.message ?: "Backup operation failed.")
            }
        }
    }

    fun openScanner() {
        hideRevealedDetails()
        _uiState.update {
            it.copy(
                editingCard = null,
                scannedDraft = null,
                activeTab = VaultTab.SCAN,
                subScreen = VaultSubScreen.SCANNER
            )
        }
    }

    fun openManualEditor() {
        hideRevealedDetails()
        _uiState.update {
            it.copy(
                editingCard = null,
                scannedDraft = null,
                activeTab = VaultTab.VAULT,
                subScreen = VaultSubScreen.EDITOR
            )
        }
    }

    /**
     * Records whether the offline card scan succeeded or was incomplete in the encrypted Audit Log
     * before opening the pre-filled review editor.
     */
    fun onScanCompleted(draft: ScannedCardDraft) {
        val authMethod = _uiState.value.lastAuthMethod
        viewModelScope.launch {
            val succeeded = draft.hasCoreDetails
            val bankPart = draft.bankName.ifBlank { draft.network.displayName }
            val last4Part = if (draft.cardNumber.length >= 4) {
                "•••• ${draft.cardNumber.takeLast(4)}"
            } else {
                "No valid PAN"
            }
            repository.recordAuditEvent(
                cardLabel = "OCR Scan ($bankPart $last4Part)",
                actionType = if (succeeded) AuditActionType.SCAN_SUCCEEDED else AuditActionType.SCAN_FAILED,
                authMethod = "$authMethod · Offline ML Kit"
            )
        }
        _uiState.update {
            it.copy(
                editingCard = null,
                scannedDraft = draft,
                activeTab = VaultTab.VAULT,
                subScreen = VaultSubScreen.EDITOR
            )
        }
    }

    /**
     * Records an aborted/failed scan when the user closes the scanner without capturing a valid card.
     */
    fun onScanAborted(draft: ScannedCardDraft) {
        val authMethod = _uiState.value.lastAuthMethod
        viewModelScope.launch {
            repository.recordAuditEvent(
                cardLabel = if (draft.bankName.isNotBlank()) {
                    "OCR Scan Cancelled (${draft.bankName})"
                } else {
                    "OCR Scan Cancelled / Incomplete"
                },
                actionType = AuditActionType.SCAN_FAILED,
                authMethod = "$authMethod · Offline ML Kit"
            )
        }
    }

    fun closeSubScreen() {
        _uiState.update {
            it.copy(
                editingCard = null,
                scannedDraft = null,
                activeTab = if (it.activeTab == VaultTab.SCAN) VaultTab.VAULT else it.activeTab,
                subScreen = VaultSubScreen.NONE
            )
        }
    }

    fun saveCard(card: PaymentCard, isEdit: Boolean) {
        val authMethod = _uiState.value.lastAuthMethod
        viewModelScope.launch {
            repository.saveCard(card = card, isEdit = isEdit, authMethod = authMethod)
            _uiState.update {
                it.copy(
                    editingCard = null,
                    scannedDraft = null,
                    subScreen = VaultSubScreen.NONE,
                    snackbarMessage = if (isEdit) {
                        "${card.displayTitle} updated & encrypted"
                    } else {
                        "${card.displayTitle} encrypted & saved"
                    }
                )
            }
        }
    }

    fun clearClipboardNow() {
        clipboardManager.clearClipboardNow()
        _uiState.update { it.copy(snackbarMessage = "Clipboard cleared") }
    }

    fun selectTab(tab: VaultTab) {
        hideRevealedDetails()
        if (tab == VaultTab.SCAN) {
            openScanner()
        } else {
            _uiState.update {
                it.copy(
                    activeTab = tab,
                    subScreen = VaultSubScreen.NONE
                )
            }
        }
    }

    fun updateCardSearchQuery(query: String) {
        _uiState.update { it.copy(cardSearchQuery = query) }
    }

    fun selectBankFolder(bankName: String?) {
        _uiState.update { it.copy(selectedBankFolder = bankName) }
    }

    fun toggleFavoritesFilter() {
        _uiState.update { it.copy(filterFavoritesOnly = !it.filterFavoritesOnly) }
    }

    fun selectCardTypeFilter(cardType: CardType?) {
        _uiState.update { it.copy(filterCardType = cardType) }
    }

    fun selectCardSortOption(sortOption: CardSortOption) {
        _uiState.update { it.copy(cardSortOption = sortOption) }
    }

    fun updateAuditSearchQuery(query: String) {
        _uiState.update { it.copy(auditSearchQuery = query) }
    }

    fun updateAuditFilter(actionType: AuditActionType?) {
        _uiState.update { it.copy(auditFilterAction = actionType) }
    }

    fun updateAuditCardFilter(cardLabel: String?) {
        _uiState.update { it.copy(auditFilterCardLabel = cardLabel) }
    }

    fun updateAuditDateFilter(dateFilter: AuditDateFilter) {
        _uiState.update { it.copy(auditDateFilter = dateFilter) }
    }

    fun selectThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            themeRepository.setThemeMode(mode)
            _uiState.update { it.copy(snackbarMessage = "Theme: ${mode.label}") }
        }
    }

    fun cycleThemeMode() {
        val all = ThemeMode.entries
        val currentIdx = all.indexOf(_uiState.value.themeMode).coerceAtLeast(0)
        val next = all[(currentIdx + 1) % all.size]
        selectThemeMode(next)
    }

    /**
     * Selects AND immediately activates/verifies the chosen security lock method
     * (Face Lock + PIN, Fingerprint Lock, Face Lock Only, Device PIN, or Vault 6-Digit PIN)
     * so the user experiences and confirms the lock right away.
     */
    fun selectAndActivateAuthPreference(
        activity: FragmentActivity,
        preference: AuthPreference
    ) {
        if (preference == AuthPreference.VAULT_PIN && !passcodeManager.hasPasscodeConfigured()) {
            _uiState.update {
                it.copy(
                    pendingPinRequest = PendingFallbackPinRequest(
                        title = "Set Vault 6-Digit PIN",
                        subtitle = "Create a hardware-encrypted 6-digit PIN to activate Vault PIN lock.",
                        isFirstTimeSetup = true,
                        targetLabelForAudit = "Security Lock Setup",
                        onVerified = { authMethod ->
                            viewModelScope.launch {
                                themeRepository.setAuthPreference(AuthPreference.VAULT_PIN)
                                _uiState.update { state ->
                                    state.copy(
                                        isLocked = false,
                                        lastAuthMethod = authMethod,
                                        hasVaultPinConfigured = true,
                                        hasConfiguredSecurity = true,
                                        showSecuritySetupPrompt = false,
                                        snackbarMessage = "Activated: ${AuthPreference.VAULT_PIN.title}"
                                    )
                                }
                            }
                        }
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            themeRepository.setAuthPreference(preference)
            _uiState.update {
                it.copy(
                    authPreference = preference,
                    hasConfiguredSecurity = true,
                    showSecuritySetupPrompt = false
                )
            }

            // Immediately run the authentication prompt to verify & activate the chosen security mode
            biometricAuthManager.authenticate(
                activity = activity,
                title = "Activate ${preference.title}",
                subtitle = "Verify now to activate ${preference.title}",
                preference = preference,
                onPromptLaunched = {
                    _uiState.update { it.copy(isAuthPromptActive = true) }
                },
                onSuccess = { authMethod ->
                    _uiState.update {
                        it.copy(
                            isAuthPromptActive = false,
                            isLocked = false,
                            lastAuthMethod = authMethod,
                            snackbarMessage = "${preference.title} activated"
                        )
                    }
                },
                onAuthFailedAttempt = { failedMethod ->
                    recordFailedLoginAttempt("Security Activation", failedMethod)
                },
                onCancelledOrError = { errorMsg ->
                    _uiState.update {
                        it.copy(
                            isAuthPromptActive = false,
                            snackbarMessage = errorMsg ?: "${preference.title} selected"
                        )
                    }
                },
                onFallbackPinRequired = {
                    _uiState.update {
                        it.copy(
                            isAuthPromptActive = false,
                            pendingPinRequest = PendingFallbackPinRequest(
                                title = "Activate ${preference.title}",
                                subtitle = "Enter your 6-digit Vault PIN to activate security lock.",
                                isFirstTimeSetup = !passcodeManager.hasPasscodeConfigured(),
                                targetLabelForAudit = "Security Activation",
                                onVerified = { authMethod ->
                                    _uiState.update { state ->
                                        state.copy(
                                            isLocked = false,
                                            lastAuthMethod = authMethod,
                                            snackbarMessage = "${preference.title} activated"
                                        )
                                    }
                                }
                            )
                        )
                    }
                }
            )
        }
    }

    fun openSecuritySetupPrompt() {
        _uiState.update { it.copy(showSecuritySetupPrompt = true) }
    }

    fun dismissSecuritySetupPrompt() {
        viewModelScope.launch {
            themeRepository.markSecurityConfigured()
            _uiState.update {
                it.copy(
                    hasConfiguredSecurity = true,
                    showSecuritySetupPrompt = false
                )
            }
        }
    }

    fun openSetOrChangeVaultPin() {
        _uiState.update {
            it.copy(
                pendingPinRequest = PendingFallbackPinRequest(
                    title = if (passcodeManager.hasPasscodeConfigured()) {
                        "Change Vault 6-Digit PIN"
                    } else {
                        "Set Vault 6-Digit PIN"
                    },
                    subtitle = "Choose a new 6-digit hardware-encrypted Vault PIN.",
                    isFirstTimeSetup = true,
                    targetLabelForAudit = "Vault 6-Digit PIN",
                    onVerified = {
                        _uiState.update { state ->
                            state.copy(
                                hasVaultPinConfigured = true,
                                snackbarMessage = "Vault 6-digit PIN updated"
                            )
                        }
                    }
                )
            )
        }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun completeFirstTimeOnboarding() {
        viewModelScope.launch {
            themeRepository.markOnboardingSeen()
            _uiState.update { state ->
                state.copy(
                    hasSeenOnboarding = true,
                    showSecuritySetupPrompt = !state.hasConfiguredSecurity
                )
            }
        }
    }

    fun openHowToUseGuide() {
        _uiState.update { it.copy(showHowToUseGuide = true) }
    }

    fun closeHowToUseGuide() {
        _uiState.update { it.copy(showHowToUseGuide = false) }
    }

    fun dismissSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun submitFallbackPin(pin: String) {
        val request = _uiState.value.pendingPinRequest ?: return
        if (pin.length != 6 || !pin.all { it.isDigit() }) {
            _uiState.update {
                it.copy(pendingPinRequest = request.copy(errorMessage = "Enter all 6 digits"))
            }
            return
        }

        if (request.isFirstTimeSetup) {
            passcodeManager.setPasscode(pin)
            _uiState.update {
                it.copy(
                    pendingPinRequest = null,
                    isAuthPromptActive = false,
                    hasVaultPinConfigured = true
                )
            }
            request.onVerified("Vault 6-Digit PIN")
        } else {
            if (passcodeManager.verifyPasscode(pin)) {
                _uiState.update { it.copy(pendingPinRequest = null, isAuthPromptActive = false) }
                request.onVerified("Vault 6-Digit PIN")
            } else {
                recordFailedLoginAttempt(request.targetLabelForAudit, "Vault 6-Digit PIN")
                _uiState.update {
                    it.copy(
                        pendingPinRequest = request.copy(
                            errorMessage = "Incorrect passcode. Failed attempt logged."
                        )
                    )
                }
            }
        }
    }

    fun cancelFallbackPin() {
        _uiState.update { it.copy(pendingPinRequest = null, isAuthPromptActive = false) }
    }

    private fun recordFailedLoginAttempt(targetLabel: String, authMethod: String) {
        viewModelScope.launch {
            repository.recordAuditEvent(
                cardLabel = targetLabel,
                actionType = AuditActionType.AUTH_FAILED,
                authMethod = authMethod
            )
        }
    }

    private fun authenticateAction(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        targetLabelForAudit: String,
        onAuthenticated: (authMethod: String) -> Unit
    ) {
        val selectedPreference = _uiState.value.authPreference
        biometricAuthManager.authenticate(
            activity = activity,
            title = title,
            subtitle = subtitle,
            preference = selectedPreference,
            onPromptLaunched = {
                _uiState.update { it.copy(isAuthPromptActive = true) }
            },
            onSuccess = { authMethod ->
                _uiState.update { it.copy(isAuthPromptActive = false) }
                onAuthenticated(authMethod)
            },
            onAuthFailedAttempt = { failedMethod ->
                recordFailedLoginAttempt(targetLabelForAudit, failedMethod)
            },
            onCancelledOrError = { errorMsg ->
                _uiState.update {
                    it.copy(
                        isAuthPromptActive = false,
                        snackbarMessage = errorMsg
                    )
                }
            },
            onFallbackPinRequired = {
                _uiState.update {
                    it.copy(
                        isAuthPromptActive = false,
                        pendingPinRequest = PendingFallbackPinRequest(
                            title = title,
                            subtitle = subtitle,
                            isFirstTimeSetup = !passcodeManager.hasPasscodeConfigured(),
                            targetLabelForAudit = targetLabelForAudit,
                            onVerified = onAuthenticated
                        )
                    )
                }
            }
        )
    }

    private fun revealCardWithAutoHide(cardId: Long) {
        revealTimerJob?.cancel()
        revealTimerJob = viewModelScope.launch {
            _uiState.update { it.copy(revealedCardId = cardId) }
            for (sec in REVEAL_AUTO_HIDE_SECONDS downTo 1) {
                _uiState.update { it.copy(revealCountdownSeconds = sec) }
                delay(1_000L)
            }
            hideRevealedDetails()
        }
    }

    private fun hideRevealedDetails() {
        revealTimerJob?.cancel()
        revealTimerJob = null
        _uiState.update {
            it.copy(revealedCardId = null, revealCountdownSeconds = null)
        }
    }

    private data class FiveTuple<A, B, C, D, E>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E
    )

    companion object {
        private const val REVEAL_AUTO_HIDE_SECONDS = 45
    }
}
