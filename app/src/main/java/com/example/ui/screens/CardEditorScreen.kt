package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.CardGradientStyle
import com.example.domain.CardNetwork
import com.example.domain.CardType
import com.example.domain.LuhnValidator
import com.example.domain.PaymentCard
import com.example.domain.ScannedCardDraft
import com.example.ui.components.RealisticCardSurface
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.themeAmberTextColor
import com.example.ui.theme.themeEmeraldTextColor
import com.example.ui.theme.themeGoldTextColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardEditorScreen(
    existingCard: PaymentCard?,
    scannedDraft: ScannedCardDraft?,
    allExistingCards: List<PaymentCard>,
    onBack: () -> Unit,
    onRescanClick: () -> Unit,
    onSave: (card: PaymentCard, isEdit: Boolean) -> Unit
) {
    val isEdit = existingCard != null

    var nickname by remember(existingCard, scannedDraft) {
        mutableStateOf(
            existingCard?.nickname ?: scannedDraft?.bankName.orEmpty()
        )
    }
    var bankName by remember(existingCard, scannedDraft) {
        mutableStateOf(existingCard?.bankName ?: scannedDraft?.bankName.orEmpty())
    }
    var cardholderName by remember(existingCard, scannedDraft) {
        mutableStateOf(existingCard?.cardholderName ?: scannedDraft?.cardholderName.orEmpty())
    }
    var cardNumber by remember(existingCard, scannedDraft) {
        mutableStateOf(existingCard?.digits ?: scannedDraft?.cardNumber.orEmpty())
    }
    var expiryText by remember(existingCard, scannedDraft) {
        val m = existingCard?.expiryMonth ?: scannedDraft?.expiryMonth.orEmpty()
        val y = existingCard?.expiryYear ?: scannedDraft?.expiryYear.orEmpty()
        mutableStateOf(if (m.isNotBlank() || y.isNotBlank()) "$m/$y" else "")
    }
    var cvv by remember(existingCard, scannedDraft) {
        mutableStateOf(existingCard?.cvv ?: scannedDraft?.cvv.orEmpty())
    }
    var cardType by remember(existingCard, scannedDraft) {
        mutableStateOf(existingCard?.cardType ?: scannedDraft?.cardType ?: CardType.CREDIT)
    }
    var network by remember(existingCard, scannedDraft) {
        val initialNum = existingCard?.digits ?: scannedDraft?.cardNumber.orEmpty()
        val autoNet = CardNetwork.detectFromNumber(initialNum)
        mutableStateOf(
            existingCard?.network
                ?: scannedDraft?.network?.takeIf { it != CardNetwork.OTHER }
                ?: autoNet
        )
    }
    var selectedGradient by remember(existingCard) {
        mutableStateOf(existingCard?.gradientStyle ?: CardGradientStyle.OBSIDIAN_CARBON)
    }
    var isFavorite by remember(existingCard) {
        mutableStateOf(existingCard?.isFavorite ?: false)
    }
    var notes by remember(existingCard) {
        mutableStateOf(existingCard?.notes.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }
    var pendingDuplicateConfirm by remember { mutableStateOf<Pair<PaymentCard, PaymentCard>?>(null) }

    val digits = LuhnValidator.digitsOnly(cardNumber)
    val luhnValid = digits.length >= 13 && LuhnValidator.isValid(digits)
    val expiryDigits = expiryText.filter { it.isDigit() }
    val parsedMonth = expiryDigits.take(2)
    val parsedYear = expiryDigits.drop(2).take(2)

    // Live duplicate card detection against existing encrypted cards in vault
    val matchingDuplicate: PaymentCard? = remember(digits, bankName, cardType, allExistingCards, existingCard) {
        if (digits.length < 4) null
        else {
            allExistingCards.firstOrNull { saved ->
                if (existingCard != null && saved.id == existingCard.id) return@firstOrNull false
                val exactPanMatch = digits.length >= 13 && saved.digits == digits
                val sameBankAndLast4 = digits.length >= 4 &&
                    saved.last4 == digits.takeLast(4) &&
                    saved.cardType == cardType &&
                    saved.bankName.isNotBlank() &&
                    saved.bankName.equals(bankName.trim(), ignoreCase = true)
                exactPanMatch || sameBankAndLast4
            }
        }
    }

    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isEdit) {
                            stringResource(R.string.editor_title_edit)
                        } else {
                            stringResource(R.string.editor_title_new)
                        },
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Navigate back"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { isFavorite = !isFavorite },
                        modifier = Modifier.testTag("editor_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Toggle Favourite",
                            tint = if (isFavorite) themeGoldTextColor() else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!isEdit) {
                        IconButton(
                            onClick = onRescanClick,
                            modifier = Modifier.testTag("editor_scan_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DocumentScanner,
                                contentDescription = stringResource(R.string.action_scan_card)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Live realistic preview of the card being created/edited
                RealisticCardSurface(
                    nickname = nickname,
                    bankName = bankName,
                    cardholderName = cardholderName,
                    cardNumber = digits,
                    expiryMonth = parsedMonth,
                    expiryYear = parsedYear,
                    cvv = cvv,
                    cardType = cardType,
                    network = network,
                    gradient = selectedGradient,
                    isRevealed = true
                )

                // Duplicate Card Detection Warning Banner
                if (matchingDuplicate != null) {
                    val warnColor = themeAmberTextColor()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = warnColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, warnColor.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("duplicate_card_warning_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = warnColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Duplicate Card Detected",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = warnColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${matchingDuplicate.auditLabel} (${matchingDuplicate.bankName}) is already saved in your vault. Saving will let you update the existing card or keep both.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Custom Card Design Finish Selector (12 Luxury Finishes)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.field_gradient),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        items(CardGradientStyle.entries) { style ->
                            val isSelected = selectedGradient == style
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedGradient = style }
                                    .padding(4.dp)
                                    .testTag("gradient_swatch_${style.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    Color(style.startColor),
                                                    Color(style.midColor),
                                                    Color(style.endColor)
                                                )
                                            )
                                        )
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outline
                                            },
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selected ${style.label}",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = style.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }

                // Card Type & Favourite Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CardType.entries.forEach { type ->
                        FilterChip(
                            selected = cardType == type,
                            onClick = { cardType = type },
                            label = { Text(type.displayName) },
                            modifier = Modifier.testTag("card_type_${type.name.lowercase()}")
                        )
                    }
                    FilterChip(
                        selected = isFavorite,
                        onClick = { isFavorite = !isFavorite },
                        leadingIcon = {
                            Icon(
                                imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Favourite") },
                        modifier = Modifier.testTag("card_favorite_chip")
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.field_network),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(
                            listOf(
                                CardNetwork.VISA,
                                CardNetwork.MASTERCARD,
                                CardNetwork.RUPAY,
                                CardNetwork.AMEX,
                                CardNetwork.OTHER
                            )
                        ) { net ->
                            FilterChip(
                                selected = network == net,
                                onClick = { network = net },
                                label = { Text(net.displayName) },
                                modifier = Modifier.testTag("card_network_${net.name.lowercase()}")
                            )
                        }
                    }
                }

                // Card Number + Live Luhn Validation
                OutlinedTextField(
                    value = LuhnValidator.formatFull(digits, network),
                    onValueChange = { input ->
                        val clean = input.filter { it.isDigit() }.take(19)
                        cardNumber = clean
                        val detected = CardNetwork.detectFromNumber(clean)
                        if (detected != CardNetwork.OTHER) {
                            network = detected
                        }
                        validationError = null
                    },
                    label = { Text(stringResource(R.string.field_card_number)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
                    supportingText = {
                        if (digits.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (luhnValid) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (luhnValid) themeEmeraldTextColor() else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (luhnValid) {
                                        stringResource(R.string.luhn_valid)
                                    } else {
                                        stringResource(R.string.luhn_invalid)
                                    },
                                    color = if (luhnValid) themeEmeraldTextColor() else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    },
                    isError = digits.length >= 13 && !luhnValid,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_card_number_input")
                )

                // Expiry + CVV Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = expiryText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(4)
                            expiryText = when {
                                clean.length > 2 -> "${clean.substring(0, 2)}/${clean.substring(2)}"
                                else -> clean
                            }
                            validationError = null
                        },
                        label = { Text(stringResource(R.string.field_expiry)) },
                        placeholder = { Text("MM/YY") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_expiry_input")
                    )

                    OutlinedTextField(
                        value = cvv,
                        onValueChange = { raw ->
                            cvv = raw.filter { it.isDigit() }.take(4)
                            validationError = null
                        },
                        label = { Text(stringResource(R.string.field_cvv)) },
                        placeholder = { Text(if (network == CardNetwork.AMEX) "4 digits" else "3 digits") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_cvv_input")
                    )
                }

                // Bank Name & Nickname
                OutlinedTextField(
                    value = bankName,
                    onValueChange = {
                        bankName = it
                        validationError = null
                    },
                    label = { Text(stringResource(R.string.field_bank_name)) },
                    placeholder = { Text("e.g. HDFC Bank, SBI, ICICI Bank") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_bank_name_input")
                )

                OutlinedTextField(
                    value = nickname,
                    onValueChange = { nickname = it },
                    label = { Text(stringResource(R.string.field_nickname)) },
                    placeholder = { Text("e.g. Travel Rewards, Salary Debit") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_nickname_input")
                )

                OutlinedTextField(
                    value = cardholderName,
                    onValueChange = { cardholderName = it.uppercase() },
                    label = { Text(stringResource(R.string.field_cardholder_name)) },
                    placeholder = { Text("NAME ON CARD") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_cardholder_input")
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.field_notes)) },
                    placeholder = { Text("Personal reminders, billing cycle, lounge perks, limits…") },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_notes_input")
                )

                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Button(
                    onClick = {
                        val monthInt = parsedMonth.toIntOrNull()
                        when {
                            digits.length !in 13..19 -> {
                                validationError = "Enter a valid 13–19 digit card number."
                            }
                            !LuhnValidator.isValid(digits) -> {
                                validationError = "Card number failed the Luhn checksum check. Please verify the digits."
                            }
                            monthInt == null || monthInt !in 1..12 || parsedYear.length != 2 -> {
                                validationError = "Enter a valid expiry date in MM/YY format."
                            }
                            cvv.length !in 3..4 -> {
                                validationError = "Enter a valid 3- or 4-digit CVV."
                            }
                            else -> {
                                val candidateCard = PaymentCard(
                                    id = existingCard?.id ?: 0L,
                                    nickname = nickname.trim(),
                                    bankName = bankName.trim().ifBlank { network.displayName },
                                    cardholderName = cardholderName.trim(),
                                    cardNumber = digits,
                                    expiryMonth = parsedMonth.padStart(2, '0'),
                                    expiryYear = parsedYear,
                                    cvv = cvv.trim(),
                                    cardType = cardType,
                                    network = network,
                                    gradientId = selectedGradient.id,
                                    notes = notes.trim(),
                                    isFavorite = isFavorite,
                                    accessCount = existingCard?.accessCount ?: 0,
                                    lastAccessedAt = existingCard?.lastAccessedAt,
                                    createdAt = existingCard?.createdAt ?: System.currentTimeMillis(),
                                    updatedAt = System.currentTimeMillis()
                                )
                                if (!isEdit && matchingDuplicate != null) {
                                    pendingDuplicateConfirm = candidateCard to matchingDuplicate
                                } else {
                                    onSave(candidateCard, isEdit)
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("editor_save_card_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_save_card),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    pendingDuplicateConfirm?.let { (newCard, existingDup) ->
        AlertDialog(
            onDismissRequest = { pendingDuplicateConfirm = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = themeAmberTextColor()
                )
            },
            title = { Text("Duplicate Card Entry") },
            text = {
                Text(
                    text = "${existingDup.auditLabel} (${existingDup.bankName}) already exists in your vault. Would you like to update the existing card or save this as a separate entry?",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDuplicateConfirm = null
                        onSave(
                            newCard.copy(
                                id = existingDup.id,
                                accessCount = existingDup.accessCount,
                                lastAccessedAt = existingDup.lastAccessedAt,
                                createdAt = existingDup.createdAt
                            ),
                            true
                        )
                    },
                    modifier = Modifier.testTag("duplicate_update_existing_button")
                ) {
                    Text("Update Existing")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = { pendingDuplicateConfirm = null },
                        modifier = Modifier.testTag("duplicate_cancel_button")
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    OutlinedButton(
                        onClick = {
                            pendingDuplicateConfirm = null
                            onSave(newCard, false)
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("duplicate_save_both_button")
                    ) {
                        Text("Keep Both")
                    }
                }
            }
        )
    }
}
