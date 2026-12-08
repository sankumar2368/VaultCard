package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.CardSortOption
import com.example.domain.CardType
import com.example.domain.ExpiryStatus
import com.example.domain.PaymentCard
import com.example.ui.components.RealisticCardView
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.themeAmberTextColor
import com.example.ui.theme.themeCrimsonTextColor
import com.example.ui.theme.themeGoldTextColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VaultScreen(
    cards: List<PaymentCard>,
    searchQuery: String,
    selectedBankFolder: String?,
    filterFavoritesOnly: Boolean,
    filterCardType: CardType?,
    cardSortOption: CardSortOption,
    revealedCardId: Long?,
    revealCountdownSeconds: Int?,
    clipboardCountdownSeconds: Int?,
    clipboardFieldLabel: String?,
    onSearchQueryChange: (String) -> Unit,
    onSelectBankFolder: (String?) -> Unit,
    onToggleFavoritesFilter: () -> Unit,
    onSelectCardTypeFilter: (CardType?) -> Unit,
    onSelectCardSortOption: (CardSortOption) -> Unit,
    onScanCardClick: () -> Unit,
    onAddManualClick: () -> Unit,
    onToggleFavoriteCard: (PaymentCard) -> Unit,
    onToggleReveal: (PaymentCard) -> Unit,
    onCopyNumber: (PaymentCard) -> Unit,
    onCopyCvv: (PaymentCard) -> Unit,
    onEditCard: (PaymentCard) -> Unit,
    onDeleteCard: (PaymentCard) -> Unit,
    onClearClipboardNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDeleteCard by remember { mutableStateOf<PaymentCard?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val shortDateFormatter = remember {
        SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault())
    }

    // Bank-wise folder counts
    val bankFolders = remember(cards) {
        cards.groupBy { it.normalizedBankFolder }
            .map { (bank, list) -> bank to list.size }
            .sortedByDescending { it.second }
    }

    // Expiring soon (<= 3 months) or expired cards reminder list
    val expiringCards = remember(cards) {
        cards.filter { it.expiryStatus != ExpiryStatus.VALID }
            .sortedBy { it.monthsUntilExpiry ?: 999 }
    }

    val filteredAndSortedCards = remember(
        cards,
        searchQuery,
        selectedBankFolder,
        filterFavoritesOnly,
        filterCardType,
        cardSortOption
    ) {
        val q = searchQuery.trim().lowercase()
        val filtered = cards.filter { card ->
            val matchesBankFolder = selectedBankFolder == null ||
                card.normalizedBankFolder.equals(selectedBankFolder, ignoreCase = true)
            val matchesFavorite = !filterFavoritesOnly || card.isFavorite
            val matchesType = filterCardType == null || card.cardType == filterCardType
            val matchesQuery = if (q.isEmpty()) true else {
                card.nickname.lowercase().contains(q) ||
                    card.bankName.lowercase().contains(q) ||
                    card.cardholderName.lowercase().contains(q) ||
                    card.last4.contains(q) ||
                    card.notes.lowercase().contains(q) ||
                    card.network.displayName.lowercase().contains(q) ||
                    card.cardType.displayName.lowercase().contains(q)
            }
            matchesBankFolder && matchesFavorite && matchesType && matchesQuery
        }

        // Always keep pinned Favourites at the top, then apply the chosen sort option
        when (cardSortOption) {
            CardSortOption.RECENTLY_ACCESSED -> filtered.sortedWith(
                compareByDescending<PaymentCard> { it.isFavorite }
                    .thenByDescending { it.lastAccessedAt ?: it.updatedAt }
            )
            CardSortOption.BANK_NAME -> filtered.sortedWith(
                compareByDescending<PaymentCard> { it.isFavorite }
                    .thenBy { it.normalizedBankFolder.lowercase() }
                    .thenBy { it.displayTitle.lowercase() }
            )
            CardSortOption.CARD_TYPE -> filtered.sortedWith(
                compareByDescending<PaymentCard> { it.isFavorite }
                    .thenBy { it.cardType.name }
                    .thenBy { it.normalizedBankFolder.lowercase() }
            )
            CardSortOption.MOST_USED -> filtered.sortedWith(
                compareByDescending<PaymentCard> { it.isFavorite }
                    .thenByDescending { it.accessCount }
                    .thenByDescending { it.lastAccessedAt ?: 0L }
            )
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Active 30s clipboard countdown banner
            item(key = "clipboard_banner") {
                AnimatedVisibility(visible = clipboardCountdownSeconds != null) {
                    if (clipboardCountdownSeconds != null) {
                        ClipboardCountdownBanner(
                            fieldLabel = clipboardFieldLabel ?: "Secret",
                            remainingSeconds = clipboardCountdownSeconds,
                            onClearNow = onClearClipboardNow
                        )
                    }
                }
            }

            // Executive Vault Stats & Usage Overview Banner
            if (cards.isNotEmpty()) {
                item(key = "executive_stats_header") {
                    VaultExecutiveStatsCard(
                        cards = cards,
                        onAddManualClick = onAddManualClick,
                        onScanCardClick = onScanCardClick
                    )
                }
            }

            // Card Expiry Reminder Banner (High Priority)
            if (expiringCards.isNotEmpty()) {
                item(key = "expiry_reminder_banner") {
                    ExpiryReminderBanner(
                        expiringCards = expiringCards,
                        onEditCard = onEditCard
                    )
                }
            }

            // Bank-Wise Folders Carousel (High Priority)
            if (bankFolders.isNotEmpty()) {
                item(key = "bank_folders_row") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Bank Folders",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (selectedBankFolder != null) {
                                Text(
                                    text = "Show All Banks",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clickable { onSelectBankFolder(null) }
                                        .padding(4.dp)
                                )
                            }
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp)
                        ) {
                            item(key = "bank_folder_all") {
                                BankFolderCard(
                                    bankName = "All Banks",
                                    count = cards.size,
                                    isSelected = selectedBankFolder == null,
                                    onClick = { onSelectBankFolder(null) }
                                )
                            }
                            items(bankFolders, key = { it.first }) { (bankName, count) ->
                                BankFolderCard(
                                    bankName = bankName,
                                    count = count,
                                    isSelected = selectedBankFolder.equals(bankName, ignoreCase = true),
                                    onClick = {
                                        if (selectedBankFolder.equals(bankName, ignoreCase = true)) {
                                            onSelectBankFolder(null)
                                        } else {
                                            onSelectBankFolder(bankName)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Search + Filter + Sort Row
            if (cards.isNotEmpty()) {
                item(key = "card_search_and_filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.search_cards_placeholder),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onSearchQueryChange("") },
                                        modifier = Modifier.testTag("clear_card_search_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Clear search"
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                focusedContainerColor = MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_search_input")
                        )

                        // Filter Chips (Favourites, Credit, Debit) + Sort Selector
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                item(key = "filter_fav") {
                                    FilterChip(
                                        selected = filterFavoritesOnly,
                                        onClick = onToggleFavoritesFilter,
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (filterFavoritesOnly) {
                                                    Icons.Filled.Star
                                                } else {
                                                    Icons.Outlined.StarBorder
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text("Favourites") },
                                        modifier = Modifier.testTag("filter_favorites_chip")
                                    )
                                }
                                item(key = "filter_credit") {
                                    FilterChip(
                                        selected = filterCardType == CardType.CREDIT,
                                        onClick = {
                                            onSelectCardTypeFilter(
                                                if (filterCardType == CardType.CREDIT) null else CardType.CREDIT
                                            )
                                        },
                                        label = { Text("Credit") },
                                        modifier = Modifier.testTag("filter_credit_chip")
                                    )
                                }
                                item(key = "filter_debit") {
                                    FilterChip(
                                        selected = filterCardType == CardType.DEBIT,
                                        onClick = {
                                            onSelectCardTypeFilter(
                                                if (filterCardType == CardType.DEBIT) null else CardType.DEBIT
                                            )
                                        },
                                        label = { Text("Debit") },
                                        modifier = Modifier.testTag("filter_debit_chip")
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            Box {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { sortMenuExpanded = true }
                                        .testTag("vault_sort_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Sort,
                                            contentDescription = "Sort cards",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = cardSortOption.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = sortMenuExpanded,
                                    onDismissRequest = { sortMenuExpanded = false }
                                ) {
                                    CardSortOption.entries.forEach { option ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = option.label,
                                                    fontWeight = if (option == cardSortOption) {
                                                        FontWeight.Bold
                                                    } else {
                                                        FontWeight.Normal
                                                    }
                                                )
                                            },
                                            onClick = {
                                                sortMenuExpanded = false
                                                onSelectCardSortOption(option)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (cards.isEmpty()) {
                item(key = "empty_vault") {
                    EmptyVaultState(
                        onScanCardClick = onScanCardClick,
                        onAddManualClick = onAddManualClick
                    )
                }
            } else if (filteredAndSortedCards.isEmpty()) {
                item(key = "no_search_results") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 42.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "No matching cards",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Try clearing your bank folder, type filter, or search query.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                items(items = filteredAndSortedCards, key = { it.id }) { card ->
                    val isRevealed = revealedCardId == card.id
                    val lastAccessedFormatted = remember(card.lastAccessedAt) {
                        card.lastAccessedAt?.let { shortDateFormatter.format(Date(it)) }
                    }
                    VaultCardItem(
                        card = card,
                        isRevealed = isRevealed,
                        revealCountdownSeconds = if (isRevealed) revealCountdownSeconds else null,
                        lastAccessedText = lastAccessedFormatted,
                        onToggleFavorite = { onToggleFavoriteCard(card) },
                        onToggleReveal = { onToggleReveal(card) },
                        onCopyNumber = { onCopyNumber(card) },
                        onCopyCvv = { onCopyCvv(card) },
                        onEdit = { onEditCard(card) },
                        onDelete = { pendingDeleteCard = card }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(18.dp)) }
        }
    }

    pendingDeleteCard?.let { cardToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteCard = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Remove Card?") },
            text = {
                Text(
                    text = "Permanently erase ${cardToDelete.auditLabel} from this device's encrypted vault? Biometric or PIN confirmation is required.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteCard = null
                        onDeleteCard(cardToDelete)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_card_button")
                ) {
                    Text(stringResource(R.string.action_delete_card))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteCard = null },
                    modifier = Modifier.testTag("cancel_delete_card_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun VaultExecutiveStatsCard(
    cards: List<PaymentCard>,
    onAddManualClick: () -> Unit,
    onScanCardClick: () -> Unit
) {
    val creditCount = cards.count { it.cardType == CardType.CREDIT }
    val debitCount = cards.count { it.cardType == CardType.DEBIT }
    val favCount = cards.count { it.isFavorite }
    val mostUsed = remember(cards) {
        cards.filter { it.accessCount > 0 }.maxByOrNull { it.accessCount }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)
                )
            )
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vault_executive_stats_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "SOVEREIGN HARDWARE VAULT",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${cards.size} Encrypted ${if (cards.size == 1) "Card" else "Cards"}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = onAddManualClick,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(42.dp)
                            .testTag("vault_add_manual_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Add Card",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    Button(
                        onClick = onScanCardClick,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(42.dp)
                            .testTag("vault_scan_card_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DocumentScanner,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Scan",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Metrics strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricPill(
                    label = "Credit",
                    value = creditCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = "Debit",
                    value = debitCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = "Favourites",
                    value = favCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = "Security",
                    value = "AES-256",
                    modifier = Modifier.weight(1.1f)
                )
            }

            // Card Usage Statistics Summary
            if (mostUsed != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.BarChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Most used: ${mostUsed.auditLabel} (${mostUsed.accessCount} ${if (mostUsed.accessCount == 1) "access" else "accesses"})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun BankFolderCard(
    bankName: String,
    count: Int,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("bank_folder_${bankName.lowercase().replace(" ", "_")}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.AccountBalance,
                contentDescription = null,
                tint = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = bankName,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            Surface(
                shape = CircleShape,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun ExpiryReminderBanner(
    expiringCards: List<PaymentCard>,
    onEditCard: (PaymentCard) -> Unit
) {
    val first = expiringCards.first()
    val isExpired = first.expiryStatus == ExpiryStatus.EXPIRED
    val bannerColor = if (isExpired) themeCrimsonTextColor() else themeAmberTextColor()
    val monthsLeft = first.monthsUntilExpiry ?: 0

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bannerColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("expiry_reminder_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isExpired) Icons.Default.EventBusy else Icons.Default.NotificationsActive,
                contentDescription = null,
                tint = bannerColor,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isExpired) {
                        "Card Expired Alert (${expiringCards.size})"
                    } else {
                        "Card Expiry Reminder (${expiringCards.size})"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = bannerColor,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isExpired) {
                        "${first.auditLabel} (${first.formattedExpiry}) has expired. Tap Update to enter your replacement card details."
                    } else if (monthsLeft == 0) {
                        "${first.auditLabel} expires this month (${first.formattedExpiry})."
                    } else {
                        "${first.auditLabel} expires in $monthsLeft ${if (monthsLeft == 1) "month" else "months"} (${first.formattedExpiry})."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            TextButton(
                onClick = { onEditCard(first) },
                modifier = Modifier.testTag("expiry_banner_update_button")
            ) {
                Text(
                    text = "Update",
                    color = bannerColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun VaultCardItem(
    card: PaymentCard,
    isRevealed: Boolean,
    revealCountdownSeconds: Int?,
    lastAccessedText: String?,
    onToggleFavorite: () -> Unit,
    onToggleReveal: () -> Unit,
    onCopyNumber: () -> Unit,
    onCopyCvv: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
        ),
        border = BorderStroke(
            width = if (card.isFavorite) 1.5.dp else 1.dp,
            color = if (card.isFavorite) {
                themeGoldTextColor().copy(alpha = 0.75f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vault_card_item_${card.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card Header Pill Bar: Bank Folder Badge + Expiry Status + Favourite Star
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = card.normalizedBankFolder,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    if (card.expiryStatus != ExpiryStatus.VALID) {
                        val badgeColor = if (card.expiryStatus == ExpiryStatus.EXPIRED) {
                            themeCrimsonTextColor()
                        } else {
                            themeAmberTextColor()
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = badgeColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = card.expiryStatus.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("card_favorite_button_${card.id}")
                ) {
                    Icon(
                        imageVector = if (card.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (card.isFavorite) "Remove from Favourites" else "Pin to Favourites",
                        tint = if (card.isFavorite) themeGoldTextColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            RealisticCardView(
                card = card,
                isRevealed = isRevealed,
                revealCountdownSeconds = revealCountdownSeconds
            )

            // Biometric-gated primary action controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onToggleReveal,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("card_reveal_button_${card.id}"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = if (isRevealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isRevealed) "Hide" else "Reveal",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onCopyNumber,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("card_copy_number_button_${card.id}"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Number",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onCopyCvv,
                    modifier = Modifier
                        .weight(0.85f)
                        .heightIn(min = 48.dp)
                        .testTag("card_copy_cvv_button_${card.id}"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Key,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "CVV",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }

            // Personal Card Notes (if present)
            if (card.notes.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.StickyNote2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = card.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Last Accessed Timestamp + Usage Frequency Count + Edit/Delete bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (lastAccessedText != null) {
                                "Last accessed: $lastAccessedText"
                            } else {
                                "Last accessed: Never viewed/copied"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BarChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Usage: ${card.accessCount} ${if (card.accessCount == 1) "check" else "checks"}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily
                            ),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("card_edit_button_${card.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = stringResource(R.string.action_edit_card),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("card_delete_button_${card.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete_card),
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClipboardCountdownBanner(
    fieldLabel: String,
    remainingSeconds: Int,
    onClearNow: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("clipboard_countdown_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.Timer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "$fieldLabel on clipboard",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = stringResource(R.string.clipboard_countdown_banner, remainingSeconds),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFamily
                        ),
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                    )
                }
            }

            TextButton(
                onClick = onClearNow,
                modifier = Modifier.testTag("clear_clipboard_now_button")
            ) {
                Text(
                    text = stringResource(R.string.action_clear_now),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
private fun EmptyVaultState(
    onScanCardClick: () -> Unit,
    onAddManualClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(132.dp)
                .clip(CircleShape)
                .border(
                    width = 1.5.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                    shape = CircleShape
                )
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_vault_emblem_1796176857870),
                contentDescription = "Empty vault illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = stringResource(R.string.vault_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )

        Text(
            text = stringResource(R.string.vault_empty_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = onScanCardClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("empty_scan_card_button"),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(
                imageVector = Icons.Default.DocumentScanner,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Scan Front & Back Offline",
                fontWeight = FontWeight.Bold
            )
        }

        OutlinedButton(
            onClick = onAddManualClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("empty_add_manual_button"),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(text = stringResource(R.string.action_add_manual))
        }
    }
}
