package com.example

import com.example.domain.CardGradientStyle
import com.example.domain.CardNetwork
import com.example.domain.CardType
import com.example.domain.ExpiryStatus
import com.example.domain.LuhnValidator
import com.example.domain.PaymentCard
import com.example.domain.ScannedCardDraft
import com.example.scanner.CardOcrParser
import com.example.scanner.OcrLineMeta
import com.example.security.EncryptedBackupManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultSecurityAndOcrTest {

    @Test
    fun ocrParser_matchesCardholderNameToCardNumberFont_andRejectsDifferentFontsAndNoise() {
        // Simulate ML Kit bounding-box lines on a card front:
        // - Top bank header (y=40..72)
        // - Tall decorative product banner above the card number (y=90..145, height=55px)
        // - Mixed-case marketing slogan (y=155..178)
        // - Embossed Card Number at y=220..256 (font height = 36px, char pitch ~ 22px, aspect ~ 0.61)
        // - Tiny fine print below card number (y=270..282, height = 12px -> only 0.33x of PAN font height!)
        // - Embossed Cardholder Name at y=330..360 (font height = 30px -> 0.83x of PAN font height, matching pitch & ALL-CAPS!)
        // - Tiny footer slogan at y=375..387 (height = 12px)
        val frontMetaLines = listOf(
            OcrLineMeta(text = "HDFC BANK", top = 40, bottom = 72, left = 40, right = 240),
            OcrLineMeta(text = "REGALIA FIRST", top = 90, bottom = 145, left = 40, right = 340),
            OcrLineMeta(text = "Enjoy International Lounge Access", top = 155, bottom = 178, left = 40, right = 420),
            OcrLineMeta(
                text = "4111 1111 1111 1111",
                top = 220,
                bottom = 256, // height = 36px
                left = 40,
                right = 40 + (16 * 22) // charPitch = 22px, aspect = 0.61
            ),
            // Fine print with human-looking tokens but tiny font (12px vs 36px PAN font) -> MUST BE REJECTED by font rule
            OcrLineMeta(
                text = "ROHAN MEHTA",
                top = 270,
                bottom = 282, // height = 12px (0.33x of PAN font -> rejected!)
                left = 40,
                right = 140
            ),
            OcrLineMeta(
                text = "VALID THRU 08/29",
                top = 290,
                bottom = 316,
                left = 180,
                right = 380
            ),
            // Real Cardholder Name in the SAME embossed personalization font as Card Number (height = 30px, pitch = 19px)
            OcrLineMeta(
                text = "SANDEEP KUMAR",
                top = 330,
                bottom = 360, // height = 30px (0.83x of 36px PAN font -> font match!)
                left = 40,
                right = 40 + (12 * 19)
            ),
            // Unnecessary card text in same zone -> MUST BE REJECTED by stop-word / suffix rules
            OcrLineMeta(
                text = "VALUED PRIVILEGED MEMBER",
                top = 365,
                bottom = 395,
                left = 40,
                right = 420
            )
        )

        val draft = CardOcrParser.mergeFrontLines(ScannedCardDraft(), frontMetaLines)

        assertTrue(draft.luhnValid)
        assertNotNull(draft.numberFontSignature)
        assertEquals(36f, draft.numberFontSignature?.fontHeightPx ?: 0f, 0.1f)
        assertTrue(draft.fontMatchedHolder)
        assertEquals("HDFC Bank", draft.bankName)
        assertEquals("4111111111111111", draft.cardNumber)
        assertEquals("08", draft.expiryMonth)
        assertEquals("29", draft.expiryYear)
        assertEquals("SANDEEP KUMAR", draft.cardholderName)
    }

    @Test
    fun luhnValidator_acceptsValidVisaMastercardAmexRupay() {
        assertTrue(LuhnValidator.isValid("4111 1111 1111 1111"))
        assertTrue(LuhnValidator.isValid("5500000000000004"))
        assertTrue(LuhnValidator.isValid("3782 822463 10005"))
        assertTrue(LuhnValidator.isValid("6074 8400 0000 0007"))
    }

    @Test
    fun luhnValidator_rejectsCorruptedOrShortNumbers() {
        assertFalse(LuhnValidator.isValid("4111 1111 1111 1112"))
        assertFalse(LuhnValidator.isValid("1234567890"))
        assertFalse(LuhnValidator.isValid("0000000000000000"))
    }

    @Test
    fun cardNetwork_detectsExpectedNetworksFromBin() {
        assertEquals(CardNetwork.VISA, CardNetwork.detectFromNumber("4111111111111111"))
        assertEquals(CardNetwork.MASTERCARD, CardNetwork.detectFromNumber("5500000000000004"))
        assertEquals(CardNetwork.AMEX, CardNetwork.detectFromNumber("378282246310005"))
        assertEquals(CardNetwork.RUPAY, CardNetwork.detectFromNumber("6074840000000007"))
    }

    @Test
    fun ocrParser_extractsTraditionalFrontAndBackCvv_andIgnoresNoisySlogans() {
        val frontLines = listOf(
            "WELCOME TO PRIVATE WEALTH",
            "HDFC BANK",
            "INFINIA METAL EDITION",
            "MILLENNIA CREDIT",
            "INTERNATIONAL VALID ONLY IN INDIA",
            "4111 1111 1111 1111",
            "VALID FROM 04/23  VALID THRU 04/29",
            "MR SANDEEP KUMAR",
            "VISA SIGNATURE"
        )
        val backLines = listOf(
            "AUTHORIZED SIGNATURE NOT VALID UNLESS SIGNED",
            "FOR CUSTOMER SERVICE CALL 1800 202 6161",
            "CVV 842",
            "24 HOUR HELPLINE"
        )

        val afterFront = CardOcrParser.mergeFrontText(ScannedCardDraft(), frontLines)
        val afterBack = CardOcrParser.mergeBackText(afterFront, backLines)

        assertTrue(afterBack.luhnValid)
        assertEquals("HDFC Bank", afterBack.bankName)
        assertEquals("4111111111111111", afterBack.cardNumber)
        assertEquals("04", afterBack.expiryMonth)
        assertEquals("29", afterBack.expiryYear)
        assertEquals("842", afterBack.cvv)
        assertEquals("SANDEEP KUMAR", afterBack.cardholderName)
        assertEquals(CardNetwork.VISA, afterBack.network)
        assertEquals(CardType.CREDIT, afterBack.cardType)
    }

    @Test
    fun ocrParser_extractsModernBackPrintedNumberExpiryAndCvv() {
        val frontLines = listOf(
            "AXIS BANK",
            "PLATINUM REWARDS DEBIT CARD",
            "WORLD ELITE PRIVILEGE",
            "PRIYA SHARMA"
        )
        val backLines = listOf(
            "6074 8400 0000 0007",
            "EXP 11/30",
            "CVC 519",
            "RuPay"
        )

        val afterFront = CardOcrParser.mergeFrontText(ScannedCardDraft(), frontLines)
        val afterBack = CardOcrParser.mergeBackText(afterFront, backLines)

        assertTrue(afterBack.luhnValid)
        assertEquals("Axis Bank", afterBack.bankName)
        assertEquals("6074840000000007", afterBack.cardNumber)
        assertEquals("11", afterBack.expiryMonth)
        assertEquals("30", afterBack.expiryYear)
        assertEquals("519", afterBack.cvv)
        assertEquals("PRIYA SHARMA", afterBack.cardholderName)
        assertEquals(CardNetwork.RUPAY, afterBack.network)
        assertEquals(CardType.DEBIT, afterBack.cardType)
    }

    @Test
    fun ocrParser_extractsSingleSidedBackOnlyCard() {
        val frontLines = listOf("ICICI BANK", "SAPPHIRO")
        val backLines = listOf(
            "ICICI BANK",
            "CORAL CREDIT CARD",
            "5500 0000 0000 0004",
            "VALID THRU 08/31",
            "CVV 317",
            "ANANYA VERMA"
        )

        val afterFront = CardOcrParser.mergeFrontText(ScannedCardDraft(), frontLines)
        val afterBack = CardOcrParser.mergeBackText(afterFront, backLines)

        assertTrue(afterBack.luhnValid)
        assertEquals("ICICI Bank", afterBack.bankName)
        assertEquals("5500000000000004", afterBack.cardNumber)
        assertEquals("08", afterBack.expiryMonth)
        assertEquals("31", afterBack.expiryYear)
        assertEquals("317", afterBack.cvv)
        assertEquals("ANANYA VERMA", afterBack.cardholderName)
        assertEquals(CardNetwork.MASTERCARD, afterBack.network)
        assertEquals(CardType.CREDIT, afterBack.cardType)
    }

    @Test
    fun encryptedBackupManager_encryptsAndRestoresVaultCardsRoundTrip() {
        val originalCards = listOf(
            PaymentCard(
                id = 1L,
                nickname = "HDFC Infinia",
                bankName = "HDFC Bank",
                cardholderName = "SANDEEP KUMAR",
                cardNumber = "4111111111111111",
                expiryMonth = "08",
                expiryYear = "29",
                cvv = "842",
                cardType = CardType.CREDIT,
                network = CardNetwork.VISA,
                gradientId = CardGradientStyle.OBSIDIAN_CARBON.id,
                notes = "Primary travel & lounge card",
                isFavorite = true,
                accessCount = 14,
                lastAccessedAt = 1710000000000L,
                createdAt = 1700000000000L,
                updatedAt = 1710000000000L
            )
        )

        val encryptedPayload = EncryptedBackupManager.createEncryptedBackupPayload(
            cards = originalCards,
            password = "StrongVaultPassword#2027"
        )
        val restoredCards = EncryptedBackupManager.decryptBackupPayload(
            encryptedEnvelopeJson = encryptedPayload,
            password = "StrongVaultPassword#2027"
        )

        assertEquals(1, restoredCards.size)
        val restored = restoredCards.first()
        assertEquals("HDFC Bank", restored.bankName)
        assertEquals("SANDEEP KUMAR", restored.cardholderName)
        assertEquals("4111111111111111", restored.cardNumber)
        assertEquals("842", restored.cvv)
        assertEquals("Primary travel & lounge card", restored.notes)
        assertTrue(restored.isFavorite)
        assertEquals(CardGradientStyle.OBSIDIAN_CARBON, restored.gradientStyle)
    }

    @Test
    fun paymentCard_detectsExpiryStatusCorrectly() {
        val expiredCard = PaymentCard(
            nickname = "Old Card",
            bankName = "SBI",
            cardholderName = "SANDEEP KUMAR",
            cardNumber = "4111111111111111",
            expiryMonth = "01",
            expiryYear = "21",
            cvv = "123",
            cardType = CardType.DEBIT,
            network = CardNetwork.VISA,
            gradientId = CardGradientStyle.OBSIDIAN_CARBON.id
        )
        assertEquals(ExpiryStatus.EXPIRED, expiredCard.expiryStatus)

        val healthyCard = expiredCard.copy(expiryMonth = "11", expiryYear = "35")
        assertEquals(ExpiryStatus.VALID, healthyCard.expiryStatus)
    }

    @Test
    fun cardMasking_masksAllDigitsExceptLast4() {
        assertEquals(
            "•••• •••• •••• 1111",
            LuhnValidator.formatMasked("4111111111111111", CardNetwork.VISA)
        )
        assertEquals(
            "•••• •••••• •0005",
            LuhnValidator.formatMasked("378282246310005", CardNetwork.AMEX)
        )
    }
}
