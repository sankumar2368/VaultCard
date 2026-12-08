package com.example.domain

import java.util.Calendar

enum class CardNetwork(val displayName: String, val expectedCvvLength: Int) {
    VISA("Visa", 3),
    MASTERCARD("Mastercard", 3),
    RUPAY("RuPay", 3),
    AMEX("Amex", 4),
    OTHER("Card", 3);

    companion object {
        fun fromStored(value: String): CardNetwork =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: OTHER

        fun detectFromNumber(rawNumber: String): CardNetwork {
            val digits = LuhnValidator.digitsOnly(rawNumber)
            if (digits.isEmpty()) return OTHER
            if (digits.startsWith("34") || digits.startsWith("37")) return AMEX
            if (digits.startsWith("4")) return VISA

            // RuPay BIN ranges (60, 6521, 6522, 81, 82, 508, 353, 356)
            val prefix2 = digits.take(2).toIntOrNull() ?: -1
            val prefix3 = digits.take(3).toIntOrNull() ?: -1
            val prefix4 = digits.take(4).toIntOrNull() ?: -1
            if (prefix2 == 60 || prefix2 == 81 || prefix2 == 82 ||
                prefix3 == 508 || prefix3 == 353 || prefix3 == 356 ||
                prefix4 == 6521 || prefix4 == 6522 || digits.startsWith("65")
            ) {
                return RUPAY
            }

            // Mastercard BIN ranges (51-55 and 2221-2720)
            if (prefix2 in 51..55 || prefix4 in 2221..2720) {
                return MASTERCARD
            }
            return OTHER
        }
    }
}

enum class CardType(val displayName: String) {
    CREDIT("Credit"),
    DEBIT("Debit");

    companion object {
        fun fromStored(value: String): CardType =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: CREDIT
    }
}

enum class CardGradientStyle(
    val id: String,
    val label: String,
    val startColor: Long,
    val midColor: Long,
    val endColor: Long,
    val shimmerColor: Long
) {
    OBSIDIAN_CARBON(
        id = "obsidian_carbon",
        label = "Obsidian",
        startColor = 0xFF141923,
        midColor = 0xFF1F2736,
        endColor = 0xFF0D1118,
        shimmerColor = 0xFFD4AF37
    ),
    MIDNIGHT_SAPPHIRE(
        id = "midnight_sapphire",
        label = "Sapphire",
        startColor = 0xFF0B1F44,
        midColor = 0xFF153B7A,
        endColor = 0xFF08142E,
        shimmerColor = 0xFF60A5FA
    ),
    EMERALD_RESERVE(
        id = "emerald_reserve",
        label = "Emerald",
        startColor = 0xFF062C27,
        midColor = 0xFF0E5A4F,
        endColor = 0xFF041C19,
        shimmerColor = 0xFF34D399
    ),
    CHAMPAGNE_BRONZE(
        id = "champagne_bronze",
        label = "Champagne",
        startColor = 0xFF3D2E14,
        midColor = 0xFF6B5022,
        endColor = 0xFF231A0A,
        shimmerColor = 0xFFF2D27A
    ),
    CRIMSON_VELVET(
        id = "crimson_velvet",
        label = "Crimson",
        startColor = 0xFF43111B,
        midColor = 0xFF7A1D31,
        endColor = 0xFF24080E,
        shimmerColor = 0xFFFDA4AF
    ),
    TITANIUM_SLATE(
        id = "titanium_slate",
        label = "Titanium",
        startColor = 0xFF28313E,
        midColor = 0xFF475569,
        endColor = 0xFF1E242E,
        shimmerColor = 0xFFCBD5E1
    ),
    AMETHYST_LUXE(
        id = "amethyst_luxe",
        label = "Amethyst",
        startColor = 0xFF271447,
        midColor = 0xFF4C2480,
        endColor = 0xFF150A28,
        shimmerColor = 0xFFC4B5FD
    ),
    OCEAN_ABYSS(
        id = "ocean_abyss",
        label = "Ocean",
        startColor = 0xFF0A2E3D,
        midColor = 0xFF115E78,
        endColor = 0xFF061B24,
        shimmerColor = 0xFF67E8F9
    ),
    ROSE_GOLD_COUTURE(
        id = "rose_gold_couture",
        label = "Rose Gold",
        startColor = 0xFF4A252C,
        midColor = 0xFF7D434E,
        endColor = 0xFF2B1318,
        shimmerColor = 0xFFFBCFE8
    ),
    ROYAL_PLATINUM(
        id = "royal_platinum",
        label = "Platinum",
        startColor = 0xFF1E293B,
        midColor = 0xFF334155,
        endColor = 0xFF0F172A,
        shimmerColor = 0xFFE2E8F0
    ),
    CYBER_AURORA(
        id = "cyber_aurora",
        label = "Aurora",
        startColor = 0xFF0F2942,
        midColor = 0xFF1D4E5F,
        endColor = 0xFF1F1638,
        shimmerColor = 0xFF5EEAD4
    ),
    SOVEREIGN_ONYX_GOLD(
        id = "sovereign_onyx_gold",
        label = "Onyx Gold",
        startColor = 0xFF1C1917,
        midColor = 0xFF292524,
        endColor = 0xFF0C0A09,
        shimmerColor = 0xFFFBBF24
    );

    companion object {
        fun fromId(id: String): CardGradientStyle =
            entries.firstOrNull { it.id == id } ?: OBSIDIAN_CARBON
    }
}

enum class ExpiryStatus(val label: String) {
    VALID("Active"),
    EXPIRING_SOON("Expiring Soon"),
    EXPIRED("Expired")
}

data class PaymentCard(
    val id: Long = 0L,
    val nickname: String,
    val bankName: String,
    val cardholderName: String,
    val cardNumber: String,
    val expiryMonth: String,
    val expiryYear: String,
    val cvv: String,
    val cardType: CardType,
    val network: CardNetwork,
    val gradientId: String,
    val notes: String = "",
    val isFavorite: Boolean = false,
    val accessCount: Int = 0,
    val lastAccessedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val digits: String get() = LuhnValidator.digitsOnly(cardNumber)
    val last4: String get() = if (digits.length >= 4) digits.takeLast(4) else digits.padStart(4, '•')
    val maskedNumber: String get() = LuhnValidator.formatMasked(digits, network)
    val formattedFullNumber: String get() = LuhnValidator.formatFull(digits, network)
    val formattedExpiry: String
        get() = if (expiryMonth.isNotBlank() && expiryYear.isNotBlank()) {
            "${expiryMonth.padStart(2, '0')}/${expiryYear.takeLast(2).padStart(2, '0')}"
        } else {
            "••/••"
        }
    val displayTitle: String
        get() = nickname.ifBlank { bankName.ifBlank { "${network.displayName} ${cardType.displayName}" } }
    val normalizedBankFolder: String
        get() = bankName.trim().ifBlank { "Other Bank" }
    val auditLabel: String
        get() = "$displayTitle •••• $last4"
    val gradientStyle: CardGradientStyle
        get() = CardGradientStyle.fromId(gradientId)

    /**
     * Number of months remaining until the end of the card's expiry month.
     * Negative values indicate the card has already expired.
     */
    val monthsUntilExpiry: Int?
        get() {
            val expMonth = expiryMonth.toIntOrNull() ?: return null
            val expYearRaw = expiryYear.toIntOrNull() ?: return null
            if (expMonth !in 1..12) return null
            val expYear = if (expYearRaw < 100) 2000 + expYearRaw else expYearRaw

            val cal = Calendar.getInstance()
            val currentYear = cal.get(Calendar.YEAR)
            val currentMonth = cal.get(Calendar.MONTH) + 1
            return (expYear - currentYear) * 12 + (expMonth - currentMonth)
        }

    val expiryStatus: ExpiryStatus
        get() {
            val months = monthsUntilExpiry ?: return ExpiryStatus.VALID
            return when {
                months < 0 -> ExpiryStatus.EXPIRED
                months <= 3 -> ExpiryStatus.EXPIRING_SOON
                else -> ExpiryStatus.VALID
            }
        }
}

enum class CardSortOption(val label: String) {
    RECENTLY_ACCESSED("Recently Accessed"),
    BANK_NAME("Bank (A–Z)"),
    CARD_TYPE("Card Type (Credit/Debit)"),
    MOST_USED("Most Used")
}

enum class AuditActionType(val displayLabel: String) {
    CARD_ADDED("Card Added"),
    DETAILS_VIEWED("Details Viewed"),
    NUMBER_COPIED("Card Number Copied"),
    CVV_COPIED("CVV Copied"),
    CARD_EDITED("Card Edited"),
    CARD_DELETED("Card Deleted"),
    AUTH_FAILED("Failed Login Attempt"),
    SCAN_SUCCEEDED("Card Scan Succeeded"),
    SCAN_FAILED("Card Scan Incomplete"),
    BACKUP_EXPORTED("Encrypted Backup Exported"),
    VAULT_RESTORED("Vault Restored"),
    LOGS_CLEARED("Activity History Cleared");

    companion object {
        fun fromStored(value: String): AuditActionType =
            entries.firstOrNull { it.name == value } ?: DETAILS_VIEWED
    }
}

enum class AuditDateFilter(val label: String, val windowMillis: Long?) {
    ALL_TIME("All Dates", null),
    TODAY("Today", 24L * 60 * 60 * 1000L),
    LAST_7_DAYS("Last 7 Days", 7L * 24 * 60 * 60 * 1000L),
    LAST_30_DAYS("Last 30 Days", 30L * 24 * 60 * 60 * 1000L)
}

data class AuditLogEntry(
    val id: Long = 0L,
    val cardLabel: String,
    val actionType: AuditActionType,
    val authMethod: String,
    val timestampMillis: Long
)

/**
 * Measured font geometry of the embossed/printed Card Number line from ML Kit OCR.
 * Used to enforce that the Cardholder Name is extracted ONLY from lines printed in the
 * same personalization font family (matching font height scale, monospaced character pitch/aspect
 * ratio, ALL-CAPS casing, and lower personalization zone below the card number).
 */
data class CardFontSignature(
    val fontHeightPx: Float,
    val charPitchPx: Float,
    val charAspectRatio: Float,
    val panCenterY: Int = 0,
    val panBottomY: Int = 0,
    val panLeftX: Int = 0,
    val capturedOnBackSide: Boolean = false
)

data class ScannedCardDraft(
    val bankName: String = "",
    val cardholderName: String = "",
    val cardNumber: String = "",
    val expiryMonth: String = "",
    val expiryYear: String = "",
    val cvv: String = "",
    val cardType: CardType = CardType.CREDIT,
    val network: CardNetwork = CardNetwork.OTHER,
    val luhnValid: Boolean = false,
    val numberFontSignature: CardFontSignature? = null,
    val fontMatchedHolder: Boolean = false
) {
    val hasCoreDetails: Boolean
        get() = luhnValid || (cardNumber.length >= 13 && (expiryMonth.isNotBlank() || cvv.isNotBlank()))
}

enum class ThemeMode(
    val label: String,
    val subtitle: String,
    val isDark: Boolean,
    val previewPrimaryHex: Long,
    val previewBgHex: Long
) {
    OBSIDIAN_GOLD(
        label = "Obsidian Gold",
        subtitle = "Deep obsidian carbon & brushed champagne gold",
        isDark = true,
        previewPrimaryHex = 0xFFD9B45A,
        previewBgHex = 0xFF090D14
    ),
    EMERALD_RESERVE(
        label = "Emerald Reserve",
        subtitle = "Private-bank forest green & mint bullion",
        isDark = true,
        previewPrimaryHex = 0xFF34D399,
        previewBgHex = 0xFF061512
    ),
    ROYAL_AMETHYST(
        label = "Royal Amethyst",
        subtitle = "Velvet plum & imperial lavender gold",
        isDark = true,
        previewPrimaryHex = 0xFFC084FC,
        previewBgHex = 0xFF120B1D
    ),
    MIDNIGHT_SAPPHIRE(
        label = "Midnight Sapphire",
        subtitle = "Deep navy vault & ice sapphire accents",
        isDark = true,
        previewPrimaryHex = 0xFF60A5FA,
        previewBgHex = 0xFF071124
    ),
    CRIMSON_SOVEREIGN(
        label = "Crimson Sovereign",
        subtitle = "Burgundy treasury & rose champagne",
        isDark = true,
        previewPrimaryHex = 0xFFFB7185,
        previewBgHex = 0xFF1A080D
    ),
    IVORY_BOND_PAPER(
        label = "Ivory Bond Paper",
        subtitle = "Warm notary parchment, seal crimson & ink",
        isDark = false,
        previewPrimaryHex = 0xFF8C5E14,
        previewBgHex = 0xFFFBF8F1
    ),
    ALABASTER_PLATINUM(
        label = "Alabaster Light",
        subtitle = "Crisp architectural alabaster & navy",
        isDark = false,
        previewPrimaryHex = 0xFF102A56,
        previewBgHex = 0xFFF4F6FA
    ),
    SYSTEM(
        label = "System Auto",
        subtitle = "Follows your Android device dark/light setting",
        isDark = true,
        previewPrimaryHex = 0xFFD9B45A,
        previewBgHex = 0xFF1E293B
    );

    companion object {
        fun fromStored(value: String?): ThemeMode = when (value) {
            "DARK" -> OBSIDIAN_GOLD
            "LIGHT" -> IVORY_BOND_PAPER
            else -> entries.firstOrNull { it.name == value } ?: OBSIDIAN_GOLD
        }
    }
}

enum class AuthPreference(
    val title: String,
    val subtitle: String
) {
    FACE_OR_PIN(
        title = "Face Lock + PIN",
        subtitle = "Unlock with Face Lock or fallback to Device/Vault PIN"
    ),
    FINGERPRINT(
        title = "Fingerprint Lock",
        subtitle = "Authenticate specifically with your Fingerprint sensor"
    ),
    FACE_LOCK(
        title = "Face Lock Only",
        subtitle = "Authenticate specifically with your Face Unlock sensor"
    ),
    BIOMETRIC_OR_PIN(
        title = "Fingerprint / Face + PIN",
        subtitle = "Biometric sensor with automatic Device PIN fallback"
    ),
    DEVICE_PIN_ONLY(
        title = "Device PIN / Pattern / Password",
        subtitle = "Unlock using your phone's screen lock credential"
    ),
    VAULT_PIN(
        title = "Vault 6-Digit PIN",
        subtitle = "Unlock using your app-only hardware-encrypted 6-digit PIN"
    );

    companion object {
        fun fromStored(value: String?): AuthPreference =
            entries.firstOrNull { it.name == value } ?: FACE_OR_PIN
    }
}
