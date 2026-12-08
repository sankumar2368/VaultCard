package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AuditActionType
import com.example.domain.AuditDateFilter
import com.example.domain.AuditLogEntry
import com.example.domain.PaymentCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.themeAmberTextColor
import com.example.ui.theme.themeBlueTextColor
import com.example.ui.theme.themeCrimsonTextColor
import com.example.ui.theme.themeCyanTextColor
import com.example.ui.theme.themeEmeraldTextColor
import com.example.ui.theme.themeGoldTextColor
import com.example.ui.theme.themePurpleTextColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AuditLogScreen(
    logs: List<AuditLogEntry>,
    cards: List<PaymentCard>,
    searchQuery: String,
    selectedFilter: AuditActionType?,
    selectedCardLabel: String?,
    selectedDateFilter: AuditDateFilter,
    onSearchQueryChange: (String) -> Unit,
    onFilterChange: (AuditActionType?) -> Unit,
    onCardFilterChange: (String?) -> Unit,
    onDateFilterChange: (AuditDateFilter) -> Unit,
    onExportPdfToUri: (Uri, List<AuditLogEntry>) -> Unit,
    onSharePdfReport: (List<AuditLogEntry>) -> Unit,
    onClearHistoryAuthenticated: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateFormatter = remember {
        SimpleDateFormat("MMM dd, yyyy · hh:mm:ss a", Locale.getDefault())
    }
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    val cardLabelOptions = remember(cards, logs) {
        val fromCards = cards.map { it.auditLabel }
        val fromLogs = logs.map { it.cardLabel }.filter { it.contains("••••") }
        (fromCards + fromLogs).distinct()
    }

    val filteredLogs = remember(
        logs,
        searchQuery,
        selectedFilter,
        selectedCardLabel,
        selectedDateFilter
    ) {
        val q = searchQuery.trim().lowercase()
        val now = System.currentTimeMillis()
        val cutoff = selectedDateFilter.windowMillis?.let { now - it }

        logs.filter { entry ->
            val matchesAction = selectedFilter == null || entry.actionType == selectedFilter
            val matchesCard = selectedCardLabel == null ||
                entry.cardLabel.equals(selectedCardLabel, ignoreCase = true) ||
                entry.cardLabel.contains(selectedCardLabel, ignoreCase = true)
            val matchesDate = cutoff == null || entry.timestampMillis >= cutoff
            val matchesSearch = if (q.isEmpty()) true else {
                val formattedDate = dateFormatter.format(Date(entry.timestampMillis)).lowercase()
                entry.cardLabel.lowercase().contains(q) ||
                    entry.actionType.displayLabel.lowercase().contains(q) ||
                    entry.authMethod.lowercase().contains(q) ||
                    formattedDate.contains(q)
            }
            matchesAction && matchesCard && matchesDate && matchesSearch
        }
    }

    val pdfSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            onExportPdfToUri(uri, filteredLogs)
        }
    }

    val failedAuthCount = remember(logs) {
        logs.count { it.actionType == AuditActionType.AUTH_FAILED }
    }
    val scanSuccessCount = remember(logs) {
        logs.count { it.actionType == AuditActionType.SCAN_SUCCEEDED }
    }
    val scanFailCount = remember(logs) {
        logs.count { it.actionType == AuditActionType.SCAN_FAILED }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header & Tamper-Protected Status Card + PDF Export / Clear Actions
            item(key = "audit_header") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.audit_log_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${logs.size} hardware-encrypted events · Protected against modification",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Security Counters: Failed Logins + Scan Success/Fail
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AuditCounterPill(
                                label = "Failed Logins",
                                value = failedAuthCount.toString(),
                                accent = if (failedAuthCount > 0) themeCrimsonTextColor() else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            AuditCounterPill(
                                label = "Scans OK",
                                value = scanSuccessCount.toString(),
                                accent = themeEmeraldTextColor(),
                                modifier = Modifier.weight(1f)
                            )
                            AuditCounterPill(
                                label = "Scans Incomplete",
                                value = scanFailCount.toString(),
                                accent = if (scanFailCount > 0) themeAmberTextColor() else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1.1f)
                            )
                        }

                        // Action Bar: Export PDF Report + Share PDF + Clear History (Auth Gated)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    pdfSaveLauncher.launch("VaultCard_Audit_Report.pdf")
                                },
                                modifier = Modifier
                                    .weight(1.15f)
                                    .height(44.dp)
                                    .testTag("audit_save_pdf_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PictureAsPdf,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Export PDF",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = { onSharePdfReport(filteredLogs) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("audit_share_pdf_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Share PDF",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = { showClearConfirmDialog = true },
                                enabled = logs.isNotEmpty(),
                                modifier = Modifier
                                    .weight(0.95f)
                                    .height(44.dp)
                                    .testTag("audit_clear_history_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Clear Log",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Search bar
            item(key = "audit_search") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.audit_search_placeholder),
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
                                modifier = Modifier.testTag("clear_audit_search_button")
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
                        .testTag("audit_search_input")
                )
            }

            // Date Filter Row (All Dates, Today, Last 7 Days, Last 30 Days)
            item(key = "audit_date_filters") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(AuditDateFilter.entries) { dateOpt ->
                        FilterChip(
                            selected = selectedDateFilter == dateOpt,
                            onClick = { onDateFilterChange(dateOpt) },
                            label = { Text(dateOpt.label) },
                            modifier = Modifier.testTag("audit_date_filter_${dateOpt.name.lowercase()}")
                        )
                    }
                }
            }

            // Card Filter Row (Filter logs by specific Card)
            if (cardLabelOptions.isNotEmpty()) {
                item(key = "audit_card_filters") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item(key = "card_filter_all") {
                            FilterChip(
                                selected = selectedCardLabel == null,
                                onClick = { onCardFilterChange(null) },
                                label = { Text("All Cards") },
                                modifier = Modifier.testTag("audit_card_filter_all")
                            )
                        }
                        items(cardLabelOptions) { label ->
                            FilterChip(
                                selected = selectedCardLabel == label,
                                onClick = {
                                    onCardFilterChange(if (selectedCardLabel == label) null else label)
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            // Activity Type Filter Chips
            item(key = "audit_action_filters") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item(key = "filter_all") {
                        FilterChip(
                            selected = selectedFilter == null,
                            onClick = { onFilterChange(null) },
                            label = { Text("All Activities") },
                            modifier = Modifier.testTag("audit_filter_all")
                        )
                    }
                    items(AuditActionType.entries) { actionType ->
                        FilterChip(
                            selected = selectedFilter == actionType,
                            onClick = {
                                onFilterChange(if (selectedFilter == actionType) null else actionType)
                            },
                            label = { Text(actionType.displayLabel) },
                            modifier = Modifier.testTag("audit_filter_${actionType.name.lowercase()}")
                        )
                    }
                }
            }

            if (filteredLogs.isEmpty()) {
                item(key = "audit_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 44.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Text(
                            text = if (logs.isEmpty()) {
                                stringResource(R.string.audit_empty_title)
                            } else {
                                "No Matching Audit Entries"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (logs.isEmpty()) {
                                stringResource(R.string.audit_empty_subtitle)
                            } else {
                                "Try clearing your card filter, date filter, or search term."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = filteredLogs,
                    key = { _, entry -> entry.id }
                ) { index, entry ->
                    AuditTimelineRow(
                        entry = entry,
                        formattedTimestamp = dateFormatter.format(Date(entry.timestampMillis)),
                        isLast = index == filteredLogs.lastIndex
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteSweep,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Clear Activity History?") },
            text = {
                Text(
                    text = "This will erase prior activity log entries after verifying your identity (Fingerprint, Face Lock, or PIN). A tamper-evident 'Activity History Cleared' event will be recorded.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirmDialog = false
                        onClearHistoryAuthenticated()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_clear_history_button")
                ) {
                    Text("Authenticate & Clear")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearConfirmDialog = false }
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun AuditCounterPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = accent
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
private fun AuditTimelineRow(
    entry: AuditLogEntry,
    formattedTimestamp: String,
    isLast: Boolean
) {
    val (icon, accentColor) = actionVisuals(entry.actionType)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("audit_entry_${entry.id}"),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(36.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = entry.actionType.displayLabel,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(54.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
            ),
            border = BorderStroke(
                width = 1.dp,
                color = if (entry.actionType == AuditActionType.AUTH_FAILED) {
                    themeCrimsonTextColor().copy(alpha = 0.6f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            ),
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = entry.actionType.displayLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = accentColor,
                        fontWeight = FontWeight.Bold
                    )

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = entry.authMethod,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text(
                    text = entry.cardLabel,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = formattedTimestamp,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun actionVisuals(actionType: AuditActionType): Pair<ImageVector, Color> = when (actionType) {
    AuditActionType.CARD_ADDED -> Icons.Default.AddCard to themeEmeraldTextColor()
    AuditActionType.DETAILS_VIEWED -> Icons.Default.Visibility to themeGoldTextColor()
    AuditActionType.NUMBER_COPIED -> Icons.Default.ContentCopy to themeBlueTextColor()
    AuditActionType.CVV_COPIED -> Icons.Default.Key to themeAmberTextColor()
    AuditActionType.CARD_EDITED -> Icons.Default.Edit to themePurpleTextColor()
    AuditActionType.CARD_DELETED -> Icons.Default.DeleteOutline to themeCrimsonTextColor()
    AuditActionType.AUTH_FAILED -> Icons.Default.ErrorOutline to themeCrimsonTextColor()
    AuditActionType.SCAN_SUCCEEDED -> Icons.Default.DocumentScanner to themeEmeraldTextColor()
    AuditActionType.SCAN_FAILED -> Icons.Default.WarningAmber to themeAmberTextColor()
    AuditActionType.BACKUP_EXPORTED -> Icons.Default.Backup to themeCyanTextColor()
    AuditActionType.VAULT_RESTORED -> Icons.Default.Restore to themeEmeraldTextColor()
    AuditActionType.LOGS_CLEARED -> Icons.Default.DeleteSweep to themeAmberTextColor()
}
