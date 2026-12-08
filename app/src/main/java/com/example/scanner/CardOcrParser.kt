package com.example.scanner

import com.example.domain.CardFontSignature
import com.example.domain.CardNetwork
import com.example.domain.CardType
import com.example.domain.LuhnValidator
import com.example.domain.ScannedCardDraft
import kotlin.math.abs

/**
 * OCR line metadata captured from ML Kit's [com.google.mlkit.vision.text.Text.Line].
 * Preserves bounding-box font height, character pitch (width per character), character aspect ratio,
 * vertical position on the card, and original uppercase/lowercase casing so the parser can detect
 * the exact personalization font of the Card Number and enforce that the Cardholder Name uses
 * the same font.
 */
data class OcrLineMeta(
    val text: String,
    val top: Int = 0,
    val bottom: Int = 0,
    val left: Int = 0,
    val right: Int = 0,
    val elementHeightAvg: Float = 0f
) {
    val hasGeometry: Boolean get() = bottom > top && right > left
    val height: Float
        get() = when {
            elementHeightAvg > 0f -> elementHeightAvg
            bottom > top -> (bottom - top).toFloat()
            else -> 0f
        }
    val width: Float get() = if (right > left) (right - left).toFloat() else 0f
    val centerY: Int get() = (top + bottom) / 2
    val nonSpaceChars: Int get() = text.count { !it.isWhitespace() }.coerceAtLeast(1)
    val charPitch: Float get() = if (width > 0f) width / nonSpaceChars else 0f
    val charAspectRatio: Float get() = if (height > 0f) charPitch / height else 0f

    val uppercaseLetterRatio: Float
        get() {
            val letters = text.filter { it.isLetter() }
            if (letters.isEmpty()) return 0f
            return letters.count { it.isUpperCase() }.toFloat() / letters.length
        }
}

/**
 * High-precision on-device OCR parser for ML Kit text lines across both Front and Back scans.
 *
 * Key accuracy rules:
 * 1. **Card Number Font Detection & Same-Font Cardholder Name Rule**:
 *    - Measures the font signature ([CardFontSignature]: glyph height, character pitch, aspect ratio,
 *      ALL-CAPS style, and Y-baseline) of the detected Card Number line.
 *    - Requires the Cardholder Name line to match the Card Number's personalization font
 *      (ALL-CAPS embossed/laser font, matching glyph height ratio 0.50x..1.15x, matching monospaced
 *      character aspect ratio, and positioned in the lower personalization zone below the card number).
 * 2. **Strict Noise & Unnecessary Information Rejection**:
 *    - Rejects 270+ card marketing tiers, bank tokens, slogans, legal fine print, English prepositions/verbs,
 *      and non-name suffixes (-TION, -MENT, -NESS, -LESS, -ABLE) so unnecessary text on the card is never recorded.
 */
object CardOcrParser {

    // Canonical bank mappings ordered from most specific phrase to shorter alias
    private val knownBankMap: List<Pair<String, String>> = listOf(
        "STATE BANK OF INDIA" to "State Bank of India",
        "PUNJAB NATIONAL BANK" to "Punjab National Bank",
        "KOTAK MAHINDRA BANK" to "Kotak Mahindra Bank",
        "AU SMALL FINANCE" to "AU Small Finance Bank",
        "IDFC FIRST BANK" to "IDFC FIRST Bank",
        "STANDARD CHARTERED" to "Standard Chartered",
        "AMERICAN EXPRESS" to "American Express",
        "SOUTH INDIAN BANK" to "South Indian Bank",
        "KARUR VYSYA BANK" to "Karur Vysya Bank",
        "CENTRAL BANK OF INDIA" to "Central Bank of India",
        "UNION BANK OF INDIA" to "Union Bank of India",
        "BANK OF BARODA" to "Bank of Baroda",
        "BANK OF INDIA" to "Bank of India",
        "BANK OF MAHARASHTRA" to "Bank of Maharashtra",
        "PUNJAB & SIND" to "Punjab & Sind Bank",
        "INDIAN OVERSEAS" to "Indian Overseas Bank",
        "INDIAN BANK" to "Indian Bank",
        "CANARA BANK" to "Canara Bank",
        "FEDERAL BANK" to "Federal Bank",
        "INDUSIND BANK" to "IndusInd Bank",
        "BANDHAN BANK" to "Bandhan Bank",
        "CSB BANK" to "CSB Bank",
        "DCB BANK" to "DCB Bank",
        "DHANLAXMI BANK" to "Dhanlaxmi Bank",
        "KARNATAKA BANK" to "Karnataka Bank",
        "TAMILNAD MERCANTILE" to "Tamilnad Mercantile Bank",
        "CITY UNION BANK" to "City Union Bank",
        "JAMMU & KASHMIR" to "J&K Bank",
        "J&K BANK" to "J&K Bank",
        "SARASWAT BANK" to "Saraswat Bank",
        "EQUITAS SMALL" to "Equitas Small Finance Bank",
        "UJJIVAN SMALL" to "Ujjivan Small Finance Bank",
        "JANA SMALL" to "Jana Small Finance Bank",
        "SURYODAY SMALL" to "Suryoday Small Finance Bank",
        "FINCARE SMALL" to "Fincare Small Finance Bank",
        "ESAF SMALL" to "ESAF Small Finance Bank",
        "AIRTEL PAYMENTS" to "Airtel Payments Bank",
        "PAYTM PAYMENTS" to "Paytm Payments Bank",
        "FINO PAYMENTS" to "Fino Payments Bank",
        "INDIA POST" to "India Post Payments Bank",
        "HDFC BANK" to "HDFC Bank",
        "HDFCBANK" to "HDFC Bank",
        "HDFC" to "HDFC Bank",
        "ICICI BANK" to "ICICI Bank",
        "ICICIBANK" to "ICICI Bank",
        "ICICI" to "ICICI Bank",
        "AXIS BANK" to "Axis Bank",
        "AXISBANK" to "Axis Bank",
        "AXIS" to "Axis Bank",
        "SBI CARD" to "SBI Card",
        "SBICARD" to "SBI Card",
        "SBI" to "SBI",
        "KOTAK" to "Kotak Mahindra Bank",
        "INDUSIND" to "IndusInd Bank",
        "YES BANK" to "YES Bank",
        "YESBANK" to "YES Bank",
        "IDFC FIRST" to "IDFC FIRST Bank",
        "IDFC" to "IDFC FIRST Bank",
        "RBL BANK" to "RBL Bank",
        "RBL" to "RBL Bank",
        "AU BANK" to "AU Small Finance Bank",
        "BOBCARD" to "BOBCARD",
        "BOB FINANCIAL" to "BOBCARD",
        "PNB" to "Punjab National Bank",
        "IDBI BANK" to "IDBI Bank",
        "IDBI" to "IDBI Bank",
        "UCO BANK" to "UCO Bank",
        "KARUR VYSYA" to "Karur Vysya Bank",
        "ONECARD" to "OneCard",
        "ONE CARD" to "OneCard",
        "SLICE" to "Slice",
        "JUPITER" to "Jupiter",
        "FI MONEY" to "Fi Money",
        "NIYO" to "Niyo",
        "UNI CARD" to "Uni Card",
        "HSBC" to "HSBC",
        "CITIBANK" to "Citibank",
        "CITI" to "Citibank",
        "AMEX" to "American Express",
        "JPMORGAN CHASE" to "Chase",
        "CHASE" to "Chase",
        "CAPITAL ONE" to "Capital One",
        "BANK OF AMERICA" to "Bank of America",
        "WELLS FARGO" to "Wells Fargo",
        "BARCLAYS" to "Barclays",
        "DISCOVER" to "Discover",
        "DBS BANK" to "DBS Bank",
        "DBS" to "DBS Bank",
        "UOB" to "UOB",
        "OCBC" to "OCBC Bank",
        "REVOLUT" to "Revolut",
        "MONZO" to "Monzo",
        "STARLING BANK" to "Starling Bank",
        "SANTANDER" to "Santander",
        "LLOYDS" to "Lloyds Bank",
        "NATWEST" to "NatWest",
        "NATIONWIDE" to "Nationwide",
        "SCOTIABANK" to "Scotiabank",
        "TD BANK" to "TD Bank",
        "RBC" to "RBC",
        "BMO" to "BMO",
        "CIBC" to "CIBC",
        "COMMONWEALTH" to "CommBank",
        "WESTPAC" to "Westpac",
        "ANZ" to "ANZ",
        "NAB" to "NAB",
        "ING" to "ING",
        "BBVA" to "BBVA",
        "DEUTSCHE BANK" to "Deutsche Bank",
        "UBS" to "UBS"
    )

    private val creditIndicators = listOf(
        "CREDIT CARD", "CREDIT", "MILLENNIA", "REGALIA", "INFINIA", "DINERS", "SAPPHIRE",
        "VENTURE", "MAGNUS", "RUBYX", "CORAL", "EMERALDE", "SIMPLYCLICK", "SIMPLYSAVE",
        "AMAZON PAY", "FLIPKART", "CASHBACK", "AMERICAN EXPRESS", "AMEX",
        "ONECARD", "QUICKSILVER", "FREEDOM UNLIMITED", "ACE CREDIT", "NEO CREDIT",
        "TATA NEU", "SWIGGY", "IRCTC", "VISTARA", "INDIGO", "OCTANE", "PULSE", "PRIME",
        "SOLITAIRE", "ZENITH", "AURUM", "ELITE CREDIT", "MONEYBACK", "BHARAT"
    )

    private val debitIndicators = listOf(
        "DEBIT CARD", "DEBIT", "ATM CUM DEBIT", "GLOBAL DEBIT", "INTERNATIONAL DEBIT",
        "PLATINUM DEBIT", "CLASSIC DEBIT", "RUPAY DEBIT", "VISA DEBIT", "MASTERCARD DEBIT",
        "MAESTRO", "ELECTRON", "SAVINGS ACCOUNT", "EASYSHOP", "MILLENNIA DEBIT",
        "TIMES POINTS DEBIT", "PRESTIGE DEBIT", "SELECT DEBIT"
    )

    // Exhaustive stop-word set of card marketing tiers, labels, legal copy, prepositions/verbs,
    // and issuer tokens that must NEVER be accepted as a Cardholder Name
    private val nonNameWords = setOf(
        "VISA", "MASTERCARD", "MASTER", "RUPAY", "AMEX", "AMERICAN", "EXPRESS", "DISCOVER",
        "DINERS", "CLUB", "MAESTRO", "CIRRUS", "PLUS", "UNIONPAY", "JCB", "NETWORK",
        "DEBIT", "CREDIT", "CARD", "CARDS", "PLATINUM", "SIGNATURE", "INFINITE", "WORLD",
        "ELITE", "REWARDS", "REWARD", "MILLENNIA", "REGALIA", "INFINIA", "TITANIUM",
        "CLASSIC", "GOLD", "SILVER", "SELECT", "BUSINESS", "CORPORATE", "COMMERCIAL",
        "PREPAID", "GIFT", "FOREX", "MULTICURRENCY", "INTERNATIONAL", "DOMESTIC", "GLOBAL",
        "VALID", "THRU", "FROM", "GOOD", "UNTIL", "EXPIRES", "EXPIRY", "EXP", "MONTH",
        "YEAR", "DATE", "ISSUE", "ISSUED", "MEMBER", "SINCE", "ELECTRONIC", "USE", "ONLY",
        "AUTHORIZED", "AUTHORISED", "SIGNATORY", "SIGNATURE", "NOT", "UNLESS", "SIGNED",
        "BANK", "BANKING", "FINANCE", "FINANCIAL", "SMALL", "PAYMENTS", "PAYMENT",
        "CONTACTLESS", "WAVE", "PAYWAVE", "PAYPASS", "TAP", "WIFI", "NFC", "CHIP", "PIN",
        "PRIORITY", "PRIVILEGE", "PREMIER", "WEALTH", "PRIVATE", "PRIME", "BLACK", "METAL",
        "SAPPHIRE", "RESERVE", "PREFERRED", "FREEDOM", "UNLIMITED", "VENTURE", "QUICKSILVER",
        "CASHBACK", "MONEYBACK", "TRAVEL", "MILES", "POINTS", "PRO", "MAX", "ONE", "FIRST",
        "SECURITY", "CODE", "CVV", "CVV2", "CVC", "CVC2", "CID", "CSC", "VERIFICATION",
        "CUSTOMER", "SERVICE", "CARE", "HELPLINE", "TOLL", "FREE", "CALL", "PHONE", "TEL",
        "EMAIL", "WWW", "HTTP", "HTTPS", "COM", "ORG", "NET", "GOV", "CO",
        "INDIA", "INDIAN", "BHARAT", "USA", "UK", "LIMITED", "LTD", "INC", "CORP", "PVT",
        "PROPERTY", "FOUND", "RETURN", "PLEASE", "NEAREST", "BRANCH", "BOX", "POST",
        "TERMS", "CONDITIONS", "APPLY", "SUBJECT", "GOVERNED", "RBI", "GUIDELINES",
        "MAGNETIC", "STRIPE", "HOLOGRAM", "DOVE", "SAVINGS", "CHECKING", "CURRENT", "ACCOUNT",
        "ATM", "CUM", "SHOPPING", "EASYSHOP", "CORAL", "RUBYX", "SAPPHIRO", "EMERALDE",
        "MAGNUS", "BURGUNDY", "ATLAS", "ACE", "NEO", "MYZONE", "FLIPKART", "AMAZON", "PAY",
        "SWIGGY", "ZOMATO", "TATA", "NEU", "IRCTC", "VISTARA", "INDIGO", "AIRTEL", "PAYTM",
        "SIMPLYCLICK", "SIMPLYSAVE", "OCTANE", "PULSE", "AURUM", "ELITE", "SOLITAIRE",
        "ZENITH", "LEGEND", "PINNACLE", "EAZYDINER", "PVR", "SUPERIA", "ULTIMA",
        "ONECARD", "SLICE", "JUPITER", "NIYO", "REVOLUT", "MONZO", "STARLING",
        "HDFC", "HDFCBANK", "ICICI", "ICICIBANK", "SBI", "SBICARD", "STATE", "AXIS",
        "AXISBANK", "KOTAK", "MAHINDRA", "INDUSIND", "YES", "YESBANK", "IDFC", "FEDERAL",
        "RBL", "CANARA", "BARODA", "BOB", "BOBCARD", "PNB", "PUNJAB", "NATIONAL", "UNION",
        "BANDHAN", "IDBI", "UCO", "KARUR", "VYSYA", "SOUTH", "STANDARD", "CHARTERED",
        "HSBC", "CITI", "CITIBANK", "CHASE", "WELLS", "FARGO", "CAPITAL", "BARCLAYS",
        "SANTANDER", "LLOYDS", "NATWEST", "DBS", "UOB", "OCBC", "SCOTIABANK", "RBC",
        "WESTPAC", "COMMONWEALTH", "ANZ", "NAB", "BBVA", "CARDHOLDER", "HOLDER", "NAME",
        "NUMBER", "NO", "ID", "GOVERNMENT", "TAX", "DEPARTMENT", "PAN", "AADHAAR",
        "PRESTIGE", "SMART", "EDGE", "LOUNGE", "ACCESS", "MERCHANT", "POS",
        // Common English prepositions, articles, pronouns, and verbs that appear in card slogans/instructions
        "THE", "AND", "FOR", "WITH", "YOUR", "OUR", "THIS", "THAT", "THESE", "THOSE",
        "YOU", "ARE", "CAN", "WILL", "MAY", "MUST", "HAVE", "HAS", "HAD", "BEEN",
        "INTO", "ONTO", "OVER", "UNDER", "ABOVE", "BELOW", "BETWEEN", "THROUGH", "DURING",
        "BEFORE", "AFTER", "ABOVE", "WITHOUT", "WITHIN", "ALONG", "ACROSS", "BEHIND",
        "BEYOND", "PLUS", "EXCEPT", "BUT", "NOR", "YET", "SO", "OR", "IF", "WHEN", "WHILE",
        "WHERE", "WHY", "HOW", "ALL", "ANY", "BOTH", "EACH", "FEW", "MORE", "MOST", "OTHER",
        "SOME", "SUCH", "THAN", "TOO", "VERY", "JUST", "NOW", "ALSO", "HERE", "THERE",
        "WELCOME", "ENJOY", "EXPERIENCE", "POWER", "POWERED", "UNLOCK", "DISCOVER",
        "DESIGNED", "CRAFTED", "EDITION", "SERIES", "COLLECTION", "PROGRAM", "PROGRAMME",
        "MEMBERSHIP", "PARTNER", "OFFICIAL", "EXCLUSIVE", "SPECIAL", "SUPER", "ULTRA",
        "MEGA", "MINI", "INSTANT", "ZERO", "FEE", "ANNUAL", "LIFETIME", "LIMIT", "BALANCE",
        "STATEMENT", "BILL", "BILLING", "DUE", "MINIMUM", "MAXIMUM", "PROTECT", "PROTECTED",
        "SAFE", "SECURE", "SECURED", "VERIFIED", "TRUE", "FALSE", "NULL", "VOID", "SAMPLE",
        "SPECIMEN", "DEMO", "TEST", "VALUED", "ESTEEMED", "PRIVILEGED", "HOLDER", "USER"
    )

    // Non-name English word suffixes typical of slogans/instructions ("INTERNATIONAL", "TRANSACTION", "PRIVILEGES", "MANAGEMENT")
    private val nonNameSuffixes = listOf(
        "TION", "SION", "MENT", "NESS", "ABLE", "IBLE", "LESS", "SHIP", "WARDS", "ING", "ICAL", "OLOGY"
    )

    // Phrases that appear on the back or fine print of cards and must be completely ignored for Bank / Holder extraction
    private val backBoilerplatePhrases = listOf(
        "AUTHORIZED SIGNATURE", "AUTHORISED SIGNATURE", "NOT VALID UNLESS SIGNED",
        "THIS CARD IS THE PROPERTY", "IF FOUND PLEASE RETURN", "ELECTRONIC USE ONLY",
        "FOR CUSTOMER SERVICE", "CALL TOLL FREE", "24 HOUR HELPLINE", "LOST OR STOLEN",
        "TERMS AND CONDITIONS", "VALID IN INDIA", "VALID ONLY IN", "INTERNATIONAL USAGE",
        "DO NOT FOLD", "KEEP AWAY FROM MAGNET", "WWW.", "HTTP", "GMAIL.COM", "HELPLINE",
        "ISSUED BY", "GOVERNED BY", "SUBJECT TO", "NOT TRANSFERABLE", "NON TRANSFERABLE"
    )

    private val titlePrefixes = setOf("MR", "MS", "MRS", "DR", "SH", "SMT", "SRI", "PROF", "SHRI", "KUM")
    private val vowels = setOf('A', 'E', 'I', 'O', 'U', 'Y')

    private val expiryRegex = Regex("""(?<!\d)(0[1-9]|1[0-2])\s*[/\-]\s*(\d{2}|\d{4})(?!\d)""")
    private val cvvLabeledRegex = Regex(
        """(?i)(?:CVV2?|CVC2?|CID|CSC|SECURITY\s*CODE|VERIFICATION)\s*[:#\-]?\s*([0-9OoIlSBZG]{3,4})"""
    )

    /**
     * Geometry-aware front-side OCR merge from ML Kit [OcrLineMeta] lines.
     */
    fun mergeFrontLines(current: ScannedCardDraft, metaLines: List<OcrLineMeta>): ScannedCardDraft {
        return mergeSideLines(current = current, rawMetaLines = metaLines, isBackSide = false)
    }

    /**
     * Geometry-aware back-side OCR merge from ML Kit [OcrLineMeta] lines.
     */
    fun mergeBackLines(current: ScannedCardDraft, metaLines: List<OcrLineMeta>): ScannedCardDraft {
        return mergeSideLines(current = current, rawMetaLines = metaLines, isBackSide = true)
    }

    /**
     * Convenience wrapper for plain text lines (used in unit tests or when bounding boxes are omitted).
     */
    fun mergeFrontText(current: ScannedCardDraft, rawLines: List<String>): ScannedCardDraft {
        return mergeSideLines(
            current = current,
            rawMetaLines = rawLines.mapIndexed { idx, text ->
                OcrLineMeta(
                    text = text,
                    top = idx * 40,
                    bottom = idx * 40 + 28,
                    left = 20,
                    right = 20 + (text.length * 18)
                )
            },
            isBackSide = false
        )
    }

    /**
     * Convenience wrapper for plain text lines on the back of a card.
     */
    fun mergeBackText(current: ScannedCardDraft, rawLines: List<String>): ScannedCardDraft {
        return mergeSideLines(
            current = current,
            rawMetaLines = rawLines.mapIndexed { idx, text ->
                OcrLineMeta(
                    text = text,
                    top = idx * 40,
                    bottom = idx * 40 + 28,
                    left = 20,
                    right = 20 + (text.length * 18)
                )
            },
            isBackSide = true
        )
    }

    /**
     * Core parser that detects the Card Number's font signature first, then enforces that
     * the Cardholder Name matches the Card Number's font style, height scale, character pitch,
     * and personalization zone while rejecting all unnecessary information.
     */
    private fun mergeSideLines(
        current: ScannedCardDraft,
        rawMetaLines: List<OcrLineMeta>,
        isBackSide: Boolean
    ): ScannedCardDraft {
        val metaLines = rawMetaLines
            .map { it.copy(text = it.text.trim()) }
            .filter { it.text.isNotEmpty() && !isBoilerplateNoiseLine(it.text) }
        if (metaLines.isEmpty()) return current

        val lines = metaLines.map { it.text }
        var updated = current
        val joinedUpper = lines.joinToString(" ").uppercase()

        // 1. Detect Debit vs Credit accurately
        detectCardType(joinedUpper)?.let { detectedType ->
            updated = updated.copy(cardType = detectedType)
        }

        // 2. Extract Bank Name strictly from canonical dictionary or explicit "... BANK" line
        extractBankName(lines)?.let { candidateBank ->
            val currentIsCanonical = isKnownCanonicalBank(updated.bankName)
            val candidateIsCanonical = isKnownCanonicalBank(candidateBank)
            if (updated.bankName.isBlank() || (candidateIsCanonical && !currentIsCanonical)) {
                updated = updated.copy(bankName = candidateBank)
            }
        }

        // 3. Extract Luhn-valid Card Number AND measure its Font Signature (height, character pitch, aspect ratio, Y-baseline)
        val panMatch = extractValidCardNumberWithFont(metaLines, isBackSide)
        if (panMatch != null) {
            val (validPan, panFontSig) = panMatch
            val detectedNetwork = CardNetwork.detectFromNumber(validPan)
            updated = updated.copy(
                cardNumber = if (!updated.luhnValid) validPan else updated.cardNumber,
                network = if (!updated.luhnValid && detectedNetwork != CardNetwork.OTHER) {
                    detectedNetwork
                } else {
                    updated.network
                },
                luhnValid = true,
                numberFontSignature = panFontSig ?: updated.numberFontSignature
            )
        }

        // 4. Detect Network from explicit brand text if still OTHER
        if (updated.network == CardNetwork.OTHER) {
            detectNetworkFromText(joinedUpper)?.let { net ->
                updated = updated.copy(network = net)
            }
        }

        // 5. Extract Expiry Date (front or back)
        if (updated.expiryMonth.isBlank() || updated.expiryYear.isBlank()) {
            extractExpiry(lines)?.let { (mm, yy) ->
                updated = updated.copy(expiryMonth = mm, expiryYear = yy)
            }
        }

        // 6. Extract Cardholder Name using the Card Number Font Rule + strict human-name validation
        extractCardholderNameWithFontRule(
            metaLines = metaLines,
            detectedBank = updated.bankName,
            cardNumberFont = updated.numberFontSignature,
            isBackSide = isBackSide
        )?.let { (candidateHolder, isFontMatched) ->
            val currentScore = scoreCardholderNameCandidate(
                name = updated.cardholderName,
                isFontMatched = updated.fontMatchedHolder
            )
            val candidateScore = scoreCardholderNameCandidate(
                name = candidateHolder,
                isFontMatched = isFontMatched
            )
            // Never overwrite an already font-matched cardholder name with a non-font-matched guess
            val canUpdate = updated.cardholderName.isBlank() ||
                (isFontMatched && !updated.fontMatchedHolder) ||
                (isFontMatched == updated.fontMatchedHolder && candidateScore > currentScore)
            if (canUpdate) {
                updated = updated.copy(
                    cardholderName = candidateHolder,
                    fontMatchedHolder = isFontMatched || updated.fontMatchedHolder
                )
            }
        }

        // 7. Extract CVV
        val expectedLen = updated.network.expectedCvvLength
        if (updated.cvv.length != expectedLen) {
            extractCvv(
                lines = lines,
                existingPan = updated.cardNumber,
                network = updated.network,
                allowUnlabeledFallback = isBackSide
            )?.let { cvv ->
                updated = updated.copy(cvv = cvv)
            }
        }

        return updated
    }

    private fun isBoilerplateNoiseLine(line: String): Boolean {
        val upper = line.uppercase()
        return backBoilerplatePhrases.any { upper.contains(it) }
    }

    internal fun detectCardType(joinedUpper: String): CardType? {
        if (debitIndicators.any { joinedUpper.contains(it) }) {
            return CardType.DEBIT
        }
        if (creditIndicators.any { joinedUpper.contains(it) }) {
            return CardType.CREDIT
        }
        return null
    }

    /**
     * Finds a Luhn-valid 15..19 digit Card Number AND extracts the exact [CardFontSignature]
     * (font height, character width/pitch, aspect ratio, and vertical position) of the Card Number line.
     */
    internal fun extractValidCardNumberWithFont(
        metaLines: List<OcrLineMeta>,
        isBackSide: Boolean
    ): Pair<String, CardFontSignature?>? {
        data class PanCandidate(
            val digits: String,
            val signature: CardFontSignature?
        )

        val candidates = mutableListOf<PanCandidate>()

        // Pass A: Single line containing full 15..19 digit card number
        for (meta in metaLines) {
            val cleaned = fixOcrDigits(meta.text)
            val onlyDigits = cleaned.filter { it.isDigit() }
            val sig = if (meta.hasGeometry && meta.height > 0f) {
                CardFontSignature(
                    fontHeightPx = meta.height,
                    charPitchPx = meta.charPitch,
                    charAspectRatio = meta.charAspectRatio,
                    panCenterY = meta.centerY,
                    panBottomY = meta.bottom,
                    panLeftX = meta.left,
                    capturedOnBackSide = isBackSide
                )
            } else {
                null
            }

            if (onlyDigits.length in 15..19 && LuhnValidator.isValid(onlyDigits)) {
                candidates.add(PanCandidate(onlyDigits, sig))
            }
            Regex("""(?:\d[\s\-]?){15,19}""").findAll(cleaned).forEach { m ->
                val d = m.value.filter { it.isDigit() }
                if (d.length in 15..19 && LuhnValidator.isValid(d)) {
                    candidates.add(PanCandidate(d, sig))
                }
            }
        }

        // Pass B: Combine consecutive 4-digit or 8-digit lines (stacked vertical cards)
        val digitMetaLines = metaLines.mapNotNull { meta ->
            val d = fixOcrDigits(meta.text).filter { it.isDigit() }
            if (d.length in 4..8) meta to d else null
        }
        for (i in digitMetaLines.indices) {
            val sb = StringBuilder()
            val groupMetas = mutableListOf<OcrLineMeta>()
            for (j in i until minOf(i + 4, digitMetaLines.size)) {
                sb.append(digitMetaLines[j].second)
                groupMetas.add(digitMetaLines[j].first)
                if (sb.length in 15..16 && LuhnValidator.isValid(sb.toString())) {
                    val validMetas = groupMetas.filter { it.hasGeometry && it.height > 0f }
                    val sig = if (validMetas.isNotEmpty()) {
                        val avgHeight = validMetas.map { it.height }.average().toFloat()
                        val avgPitch = validMetas.map { it.charPitch }.average().toFloat()
                        val lastMeta = validMetas.last()
                        CardFontSignature(
                            fontHeightPx = avgHeight,
                            charPitchPx = avgPitch,
                            charAspectRatio = if (avgHeight > 0f) avgPitch / avgHeight else 0f,
                            panCenterY = lastMeta.centerY,
                            panBottomY = lastMeta.bottom,
                            panLeftX = validMetas.minOf { it.left },
                            capturedOnBackSide = isBackSide
                        )
                    } else {
                        null
                    }
                    candidates.add(PanCandidate(sb.toString(), sig))
                }
            }
        }

        return candidates
            .sortedByDescending { if (it.digits.length == 16 || it.digits.length == 15) 1 else 0 }
            .firstOrNull()
            ?.let { it.digits to it.signature }
    }

    internal fun extractValidCardNumber(lines: List<String>): String? {
        val metas = lines.map { OcrLineMeta(text = it) }
        return extractValidCardNumberWithFont(metas, isBackSide = false)?.first
    }

    internal fun extractExpiry(lines: List<String>): Pair<String, String>? {
        val matches = mutableListOf<Triple<String, String, Int>>() // month, year2, score
        for (line in lines) {
            val fixed = fixOcrDigitsInDateContext(line)
            val upper = line.uppercase()
            val isThruHint = upper.contains("THRU") || upper.contains("EXP") ||
                upper.contains("UNTIL") || upper.contains("END") || upper.contains("GOOD")
            val isFromHint = upper.contains("FROM") || upper.contains("SINCE") || upper.contains("ISSUE")

            expiryRegex.findAll(fixed).forEach { match ->
                val mm = match.groupValues[1]
                val rawYy = match.groupValues[2]
                val yy = rawYy.takeLast(2)
                val yyInt = yy.toIntOrNull() ?: return@forEach
                if (yyInt in 24..45) {
                    var score = yyInt
                    if (isThruHint) score += 100
                    if (isFromHint) score -= 50
                    matches.add(Triple(mm, yy, score))
                }
            }
        }
        return matches.maxByOrNull { it.third }?.let { it.first to it.second }
    }

    internal fun extractCvv(
        lines: List<String>,
        existingPan: String,
        network: CardNetwork,
        allowUnlabeledFallback: Boolean = true
    ): String? {
        val expectedLength = if (network == CardNetwork.AMEX) 4 else 3
        val panDigits = LuhnValidator.digitsOnly(existingPan)

        // Priority 1: Explicitly labeled CVV/CVC/CID/CSC/Security Code
        val fullText = lines.joinToString(" ")
        cvvLabeledRegex.find(fullText)?.let { match ->
            val digits = fixOcrDigits(match.groupValues[1]).filter { it.isDigit() }
            if (digits.length == 3 || digits.length == 4) {
                return digits
            }
        }

        // Priority 2: Label on one line, 3-4 digits on the next line
        for (i in 0 until lines.size - 1) {
            val upper = lines[i].uppercase()
            if (upper.contains("CVV") || upper.contains("CVC") || upper.contains("CID") ||
                upper.contains("CSC") || upper.contains("SECURITY")
            ) {
                val nextDigits = fixOcrDigits(lines[i + 1]).filter { it.isDigit() }
                if (nextDigits.length == 3 || nextDigits.length == 4) {
                    return nextDigits
                }
            }
        }

        if (!allowUnlabeledFallback) return null

        // Priority 3: Isolated 3-digit (or 4-digit for Amex) token on the back not part of PAN/phone
        val phonePrefixes = setOf("1800", "800", "888", "877", "866", "855", "844", "911", "000")
        for (line in lines) {
            val upper = line.uppercase()
            if (upper.contains("CALL") || upper.contains("TOLL") || upper.contains("HTTP") ||
                upper.contains("WWW") || upper.contains("BOX") || upper.contains("TEL") ||
                upper.contains("1800") || upper.contains("1-800") || upper.contains("HELPLINE")
            ) continue

            val tokens = line.split(Regex("""[\s,;:|]+"""))
            for (token in tokens) {
                if (token.contains("/") || token.contains("-")) continue
                val cleaned = fixOcrDigits(token)
                if (cleaned.all { it.isDigit() } && cleaned.length == expectedLength) {
                    if (cleaned in phonePrefixes) continue
                    if (panDigits.isNotEmpty() && panDigits.contains(cleaned)) continue
                    return cleaned
                }
            }
        }
        return null
    }

    /**
     * Extracts the issuing Bank Name ONLY from:
     * 1) Whole-word match against [knownBankMap] (80+ banks & card issuers), or
     * 2) A clean line explicitly containing the word "BANK" (excluding boilerplate legal text).
     * Never guesses random top lines like "PLATINUM REWARDS" or "WORLD ELITE".
     */
    internal fun extractBankName(lines: List<String>): String? {
        for (line in lines) {
            val normalizedUpper = line.uppercase()
                .replace(Regex("""[^A-Z0-9 &]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (normalizedUpper.isEmpty()) continue

            for ((keyword, canonicalName) in knownBankMap) {
                val boundaryRegex = Regex("""(?<![A-Z0-9])${Regex.escape(keyword)}(?![A-Z0-9])""")
                if (boundaryRegex.containsMatchIn(normalizedUpper)) {
                    return canonicalName
                }
            }
        }

        // Fallback: Any clean line explicitly containing the word "BANK"
        for (line in lines) {
            val upper = line.uppercase()
            val hasBankWord = Regex("""(?<![A-Z])BANK(?![A-Z])""").containsMatchIn(upper)
            if (!hasBankWord) continue
            if (upper.contains("PROPERTY") || upper.contains("RETURN") ||
                upper.contains("FOUND") || upper.contains("WWW") ||
                upper.contains("CALL") || upper.contains("HELPLINE") ||
                upper.contains("ISSUED BY") || upper.contains("GOVERNED")
            ) continue

            val strippedWords = line
                .replace(Regex("""[^A-Za-z &.\-]"""), " ")
                .split(Regex("""\s+"""))
                .filter { it.isNotBlank() }
                .takeWhile { word ->
                    val w = word.uppercase()
                    w == "BANK" || w !in nonNameWords
                }

            val clean = strippedWords.joinToString(" ").trim()
            if (clean.length in 5..32 && clean.uppercase().contains("BANK")) {
                return clean.split(Regex("""\s+"""))
                    .joinToString(" ") { w ->
                        if (w.length <= 3 && w.all { it.isUpperCase() }) w
                        else w.lowercase().replaceFirstChar { it.uppercase() }
                    }
            }
        }
        return null
    }

    private fun isKnownCanonicalBank(name: String): Boolean =
        knownBankMap.any { it.second.equals(name, ignoreCase = true) }

    /**
     * Extracts the Cardholder Name by matching the font profile of the detected Card Number
     * ([CardFontSignature]) and rejecting all unnecessary card text:
     *
     * 1. **ALL-CAPS Embossed/Personalization Font Rule**:
     *    Card numbers and cardholder names are embossed or laser-engraved in ALL-CAPS personalization
     *    font. Any line printed in mixed-case or lowercase (slogans, instructions, product names like
     *    "Millennia", "SimplySave", "Valid Thru", "Authorized Signature") is rejected immediately.
     * 2. **Same-Font Scale & Character Pitch Rule**:
     *    When [cardNumberFont] is available:
     *    - The candidate line's glyph height must be between `0.50x` and `1.15x` of the Card Number's
     *      glyph height (rejecting tiny fine-print `< 0.50x` and tall logo banners `> 1.15x`).
     *    - The candidate line's character aspect ratio (pitch / height) must match the Card Number's
     *      monospaced/embossed font aspect ratio (`0.50x..1.60x`).
     *    - If on the same side as the Card Number, the Cardholder Name must lie in the personalization
     *      zone **below** the Card Number line (`meta.centerY >= cardNumberFont.panCenterY - 0.35 * height`),
     *      so top-of-card headers/tiers above the card number are never recorded.
     * 3. **Strict Personal Name Validation**:
     *    - Requires 2 to 4 alphabetic name tokens (never single-word tiers).
     *    - Rejects any token in [nonNameWords], [detectedBank], or ending in [nonNameSuffixes].
     *    - Requires natural human-name vowel/consonant balance.
     */
    internal fun extractCardholderNameWithFontRule(
        metaLines: List<OcrLineMeta>,
        detectedBank: String,
        cardNumberFont: CardFontSignature?,
        isBackSide: Boolean
    ): Pair<String, Boolean>? {
        val bankWords = detectedBank
            .uppercase()
            .replace(Regex("""[^A-Z ]"""), " ")
            .split(Regex("""\s+"""))
            .filter { it.length >= 2 }
            .toSet()

        // Dominant font height on the current frame (to reject fine print even before PAN is scanned)
        val dominantFrameHeight = metaLines
            .filter { it.hasGeometry && it.height > 0f }
            .maxOfOrNull { it.height } ?: 0f

        data class NameCandidate(
            val name: String,
            val isFontMatched: Boolean,
            val score: Int
        )

        val candidates = mutableListOf<NameCandidate>()

        metaLines.asReversed().forEachIndexed { reverseIndex, meta ->
            val rawLine = meta.text

            // Strip any date patterns or "VALID THRU / MEMBER SINCE" that sat on the same horizontal baseline
            val strippedLine = rawLine
                .replace(Regex("""(?i)(?:VALID|THRU|FROM|GOOD|UNTIL|MEMBER|SINCE|EXP|EXPIRES)"""), " ")
                .replace(Regex("""\d{1,2}\s*[/\-]\s*\d{2,4}"""), " ")
                .trim()

            // If line still contains digits (like PAN, phone number, CVV) or non-name punctuation, reject it
            if (strippedLine.any { it.isDigit() }) return@forEachIndexed
            if (strippedLine.any { it in setOf('@', '#', '$', '%', '&', '*', '/', ':', ';', '+', '=', '(', ')') }) {
                return@forEachIndexed
            }

            // RULE 1: Cardholder Name uses the same ALL-CAPS embossed/personalization font as Card Number.
            // Reject mixed-case or lowercase lines ("Platinum Rewards", "Welcome to...", "Customer Care").
            val lettersInStripped = strippedLine.filter { it.isLetter() }
            if (lettersInStripped.length < 4) return@forEachIndexed
            val uppercaseRatio = lettersInStripped.count { it.isUpperCase() }.toFloat() / lettersInStripped.length
            if (uppercaseRatio < 0.88f) return@forEachIndexed

            // RULE 2: Match Card Number Font Geometry (glyph height, monospaced pitch/aspect ratio, and Y-zone)
            var isFontMatched = false
            var fontSimilarityBonus = 0

            if (meta.hasGeometry && meta.height > 0f) {
                if (cardNumberFont != null && cardNumberFont.fontHeightPx > 0f) {
                    val heightRatio = meta.height / cardNumberFont.fontHeightPx
                    // Embossed/laser cardholder name is 0.50x..1.15x of the card number glyph height.
                    // Tiny fine print (< 0.50x) or oversized logos (> 1.15x) are rejected.
                    if (heightRatio !in 0.50f..1.15f) return@forEachIndexed

                    // Check character aspect ratio (monospaced pitch / glyph height) against card number font
                    if (cardNumberFont.charAspectRatio > 0f && meta.charAspectRatio > 0f) {
                        val aspectRatioRel = meta.charAspectRatio / cardNumberFont.charAspectRatio
                        if (aspectRatioRel !in 0.50f..1.65f) return@forEachIndexed
                    }

                    // If Card Number is on the SAME side, Cardholder Name MUST be below the Card Number line!
                    if (cardNumberFont.capturedOnBackSide == isBackSide && cardNumberFont.panCenterY > 0) {
                        val minAllowedY = cardNumberFont.panCenterY - (cardNumberFont.fontHeightPx * 0.35f).toInt()
                        if (meta.centerY < minAllowedY) return@forEachIndexed
                    }

                    isFontMatched = true
                    // Higher bonus the closer the glyph height and aspect ratio are to the card number font
                    val heightCloseness = (1f - abs(0.82f - heightRatio)).coerceIn(0f, 1f)
                    fontSimilarityBonus = 150 + (heightCloseness * 60f).toInt()
                } else if (dominantFrameHeight > 0f) {
                    // Even if Card Number is on the other side, reject tiny fine-print lines (< 52% of dominant text)
                    if (meta.height < dominantFrameHeight * 0.52f) return@forEachIndexed
                }
            }

            // RULE 3: Strict human name token validation (reject all unnecessary card text)
            val clean = strippedLine
                .replace(Regex("""[^A-Za-z .'\-]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (clean.length !in 5..28) return@forEachIndexed

            val rawWords = clean.split(" ").filter { it.isNotBlank() }
            val wordsWithoutTitle = if (rawWords.size >= 2 &&
                rawWords.first().trimEnd('.').uppercase() in titlePrefixes
            ) {
                rawWords.drop(1)
            } else {
                rawWords
            }

            // Cardholder name must have 2 to 4 parts (never a 1-word card product name like "CORAL" or "MILLENNIA")
            if (wordsWithoutTitle.size !in 2..4) return@forEachIndexed

            val upperWords = wordsWithoutTitle.map { it.trim('.', '-', '\'').uppercase() }
            if (upperWords.any { it.isEmpty() }) return@forEachIndexed

            // Reject if ANY token is a card tier, network, bank, preposition, or legal stop-word
            if (upperWords.any { it in nonNameWords }) return@forEachIndexed
            if (bankWords.isNotEmpty() && upperWords.any { it in bankWords }) return@forEachIndexed

            // Reject if any word ends in a non-name English slogan/instruction suffix (-TION, -MENT, -LESS, etc.)
            if (upperWords.any { word -> word.length >= 6 && nonNameSuffixes.any { suf -> word.endsWith(suf) } }) {
                return@forEachIndexed
            }

            // Every word must be either a 1-letter initial OR a natural name token (2..14 letters, balanced vowels)
            val allPlausibleWords = upperWords.all { word ->
                if (!word.all { it.isLetter() }) return@all false
                if (word.length == 1) {
                    true
                } else {
                    val vowelCount = word.count { it in vowels }
                    val vowelRatio = vowelCount.toFloat() / word.length
                    word.length in 2..14 &&
                        vowelCount >= 1 &&
                        vowelRatio in 0.18f..0.78f &&
                        !hasExcessiveConsonantRun(word) &&
                        !hasTripleRepeatedChar(word)
                }
            }
            if (!allPlausibleWords) return@forEachIndexed

            // At least one name word must have 3+ letters, and prevent 3+ single-letter initials ("A B C")
            val fullNameParts = upperWords.count { it.length >= 3 }
            val singleInitialCount = upperWords.count { it.length == 1 }
            if (fullNameParts == 0 || singleInitialCount > 2) return@forEachIndexed

            val candidate = upperWords.joinToString(" ")
            val positionBonus = (10 - reverseIndex).coerceAtLeast(0)
            val totalScore = scoreCardholderNameCandidate(candidate, isFontMatched) +
                fontSimilarityBonus +
                positionBonus
            candidates.add(NameCandidate(candidate, isFontMatched, totalScore))
        }

        // If any candidate matched the Card Number's font signature, strictly prefer font-matched candidates
        val fontMatchedCandidates = candidates.filter { it.isFontMatched }
        val pool = if (fontMatchedCandidates.isNotEmpty()) fontMatchedCandidates else candidates
        return pool.maxByOrNull { it.score }?.let { it.name to it.isFontMatched }
    }

    internal fun extractCardholderName(
        lines: List<String>,
        detectedBank: String,
        cardNumberFont: CardFontSignature? = null
    ): String? {
        val metas = lines.mapIndexed { idx, text ->
            OcrLineMeta(
                text = text,
                top = idx * 40,
                bottom = idx * 40 + 28,
                left = 20,
                right = 20 + (text.length * 18)
            )
        }
        return extractCardholderNameWithFontRule(
            metaLines = metas,
            detectedBank = detectedBank,
            cardNumberFont = cardNumberFont,
            isBackSide = false
        )?.first
    }

    private fun scoreCardholderNameCandidate(name: String, isFontMatched: Boolean = false): Int {
        if (name.isBlank()) return 0
        val words = name.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (words.size !in 2..4) return 0
        val fullWords = words.count { it.length >= 3 }
        var score = fullWords * 25
        if (words.size in 2..3) score += 20
        score += name.length.coerceAtMost(24)
        if (isFontMatched) score += 150
        return score
    }

    private fun hasExcessiveConsonantRun(word: String): Boolean {
        var run = 0
        for (ch in word) {
            if (ch !in vowels) {
                run++
                if (run >= 5) return true
            } else {
                run = 0
            }
        }
        return false
    }

    private fun hasTripleRepeatedChar(word: String): Boolean {
        for (i in 0 until word.length - 2) {
            if (word[i] == word[i + 1] && word[i + 1] == word[i + 2]) return true
        }
        return false
    }

    private fun detectNetworkFromText(joinedUpper: String): CardNetwork? = when {
        joinedUpper.contains("RUPAY") -> CardNetwork.RUPAY
        joinedUpper.contains("AMERICAN EXPRESS") || joinedUpper.contains("AMEX") -> CardNetwork.AMEX
        joinedUpper.contains("MASTERCARD") || joinedUpper.contains("MASTER CARD") -> CardNetwork.MASTERCARD
        joinedUpper.contains("VISA") -> CardNetwork.VISA
        else -> null
    }

    private fun fixOcrDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (c in input) {
            sb.append(
                when (c) {
                    'O', 'o', 'Q', 'D' -> '0'
                    'I', 'l', '|' -> '1'
                    'S', 's' -> '5'
                    'B' -> '8'
                    'Z', 'z' -> '2'
                    'G' -> '6'
                    else -> c
                }
            )
        }
        return sb.toString()
    }

    private fun fixOcrDigitsInDateContext(line: String): String {
        return line.replace(Regex("""[0-9OoIlSBZG]{2}\s*[/\-]\s*[0-9OoIlSBZG]{2,4}""")) { match ->
            fixOcrDigits(match.value)
        }
    }
}
