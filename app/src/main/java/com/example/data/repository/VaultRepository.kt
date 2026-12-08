package com.example.data.repository

import com.example.data.local.AuditLogDao
import com.example.data.local.CardDao
import com.example.data.local.EncryptedAuditLogEntity
import com.example.data.local.EncryptedCardEntity
import com.example.domain.AuditActionType
import com.example.domain.AuditLogEntry
import com.example.domain.CardNetwork
import com.example.domain.CardType
import com.example.domain.LuhnValidator
import com.example.domain.PaymentCard
import com.example.security.KeystoreCryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Encrypts all card and audit fields with Android Keystore AES-256-GCM prior to Room storage
 * and decrypts them only on demand in memory.
 */
class VaultRepository(
    private val cardDao: CardDao,
    private val auditLogDao: AuditLogDao,
    private val cryptoManager: KeystoreCryptoManager
) {
    val cards: Flow<List<PaymentCard>> = cardDao.observeAllCards()
        .map { entities -> entities.mapNotNull { decryptCardSafely(it) } }
        .flowOn(Dispatchers.Default)

    val auditLogs: Flow<List<AuditLogEntry>> = auditLogDao.observeAllLogs()
        .map { entities -> entities.mapNotNull { decryptAuditSafely(it) } }
        .flowOn(Dispatchers.Default)

    suspend fun getAllDecryptedCardsSnapshot(): List<PaymentCard> = withContext(Dispatchers.IO) {
        cardDao.getAllCardsSnapshot().mapNotNull { decryptCardSafely(it) }
    }

    suspend fun getAllDecryptedLogsSnapshot(): List<AuditLogEntry> = withContext(Dispatchers.IO) {
        auditLogDao.getAllLogsSnapshot().mapNotNull { decryptAuditSafely(it) }
    }

    suspend fun saveCard(card: PaymentCard, isEdit: Boolean, authMethod: String): Long =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val normalized = card.copy(
                createdAt = if (isEdit) card.createdAt else now,
                updatedAt = now
            )
            val entity = encryptCard(normalized)
            val id = if (isEdit && card.id != 0L) {
                cardDao.updateCard(entity)
                card.id
            } else {
                cardDao.insertCard(entity)
            }
            recordAuditEventInternal(
                cardLabel = normalized.auditLabel,
                actionType = if (isEdit) AuditActionType.CARD_EDITED else AuditActionType.CARD_ADDED,
                authMethod = authMethod
            )
            id
        }

    suspend fun toggleFavorite(card: PaymentCard) = withContext(Dispatchers.IO) {
        cardDao.updateFavorite(
            id = card.id,
            isFavorite = !card.isFavorite,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun recordCardAccessed(
        card: PaymentCard,
        actionType: AuditActionType,
        authMethod: String
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        cardDao.recordCardAccess(id = card.id, accessedAt = now)
        recordAuditEventInternal(
            cardLabel = card.auditLabel,
            actionType = actionType,
            authMethod = authMethod
        )
    }

    suspend fun deleteCard(card: PaymentCard, authMethod: String) = withContext(Dispatchers.IO) {
        cardDao.deleteCardById(card.id)
        recordAuditEventInternal(
            cardLabel = card.auditLabel,
            actionType = AuditActionType.CARD_DELETED,
            authMethod = authMethod
        )
    }

    /**
     * Clears the encrypted audit log after biometric/PIN authentication and immediately
     * writes an immutable "Activity History Cleared" entry so the clear action is itself audited.
     */
    suspend fun clearAuditHistory(authMethod: String) = withContext(Dispatchers.IO) {
        auditLogDao.deleteAllLogs()
        recordAuditEventInternal(
            cardLabel = "Vault Security Audit Log",
            actionType = AuditActionType.LOGS_CLEARED,
            authMethod = authMethod
        )
    }

    /**
     * Imports cards from a decrypted backup archive, automatically skipping exact PAN duplicates.
     * Returns pair of (importedCount, skippedDuplicatesCount).
     */
    suspend fun importRestoredCards(
        incomingCards: List<PaymentCard>,
        authMethod: String
    ): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val existingNumbers = getAllDecryptedCardsSnapshot()
            .map { LuhnValidator.digitsOnly(it.cardNumber) }
            .toMutableSet()

        var imported = 0
        var skipped = 0
        val now = System.currentTimeMillis()

        for (candidate in incomingCards) {
            val cleanPan = LuhnValidator.digitsOnly(candidate.cardNumber)
            if (cleanPan.isEmpty() || cleanPan in existingNumbers) {
                skipped++
                continue
            }
            existingNumbers.add(cleanPan)
            val entity = encryptCard(
                candidate.copy(
                    id = 0L,
                    createdAt = candidate.createdAt.takeIf { it > 0L } ?: now,
                    updatedAt = now
                )
            )
            cardDao.insertCard(entity)
            imported++
        }

        recordAuditEventInternal(
            cardLabel = "Restored $imported card(s) ($skipped duplicate(s) skipped)",
            actionType = AuditActionType.VAULT_RESTORED,
            authMethod = authMethod
        )
        imported to skipped
    }

    suspend fun recordAuditEvent(
        cardLabel: String,
        actionType: AuditActionType,
        authMethod: String
    ) = withContext(Dispatchers.IO) {
        recordAuditEventInternal(cardLabel, actionType, authMethod)
    }

    private suspend fun recordAuditEventInternal(
        cardLabel: String,
        actionType: AuditActionType,
        authMethod: String
    ) {
        val logEntity = EncryptedAuditLogEntity(
            encryptedCardLabel = cryptoManager.encrypt(cardLabel, AAD_AUDIT_LABEL),
            encryptedActionType = cryptoManager.encrypt(actionType.name, AAD_AUDIT_ACTION),
            encryptedAuthMethod = cryptoManager.encrypt(authMethod, AAD_AUDIT_AUTH),
            timestampMillis = System.currentTimeMillis()
        )
        auditLogDao.insertLog(logEntity)
    }

    private fun encryptCard(card: PaymentCard): EncryptedCardEntity {
        return EncryptedCardEntity(
            id = card.id,
            encryptedNickname = cryptoManager.encrypt(card.nickname, AAD_NICKNAME),
            encryptedBankName = cryptoManager.encrypt(card.bankName, AAD_BANK),
            encryptedCardholderName = cryptoManager.encrypt(card.cardholderName, AAD_HOLDER),
            encryptedCardNumber = cryptoManager.encrypt(card.digits, AAD_NUMBER),
            encryptedExpiryMonth = cryptoManager.encrypt(card.expiryMonth, AAD_EXP_MONTH),
            encryptedExpiryYear = cryptoManager.encrypt(card.expiryYear, AAD_EXP_YEAR),
            encryptedCvv = cryptoManager.encrypt(card.cvv, AAD_CVV),
            encryptedNotes = cryptoManager.encrypt(card.notes, AAD_NOTES),
            cardType = card.cardType.name,
            network = card.network.name,
            gradientId = card.gradientId,
            isFavorite = card.isFavorite,
            accessCount = card.accessCount,
            lastAccessedAt = card.lastAccessedAt,
            createdAt = card.createdAt,
            updatedAt = card.updatedAt
        )
    }

    private fun decryptCardSafely(entity: EncryptedCardEntity): PaymentCard? {
        return try {
            PaymentCard(
                id = entity.id,
                nickname = cryptoManager.decrypt(entity.encryptedNickname, AAD_NICKNAME),
                bankName = cryptoManager.decrypt(entity.encryptedBankName, AAD_BANK),
                cardholderName = cryptoManager.decrypt(entity.encryptedCardholderName, AAD_HOLDER),
                cardNumber = cryptoManager.decrypt(entity.encryptedCardNumber, AAD_NUMBER),
                expiryMonth = cryptoManager.decrypt(entity.encryptedExpiryMonth, AAD_EXP_MONTH),
                expiryYear = cryptoManager.decrypt(entity.encryptedExpiryYear, AAD_EXP_YEAR),
                cvv = cryptoManager.decrypt(entity.encryptedCvv, AAD_CVV),
                cardType = CardType.fromStored(entity.cardType),
                network = CardNetwork.fromStored(entity.network),
                gradientId = entity.gradientId,
                notes = cryptoManager.decrypt(entity.encryptedNotes, AAD_NOTES),
                isFavorite = entity.isFavorite,
                accessCount = entity.accessCount,
                lastAccessedAt = entity.lastAccessedAt,
                createdAt = entity.createdAt,
                updatedAt = entity.updatedAt
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun decryptAuditSafely(entity: EncryptedAuditLogEntity): AuditLogEntry? {
        return try {
            AuditLogEntry(
                id = entity.id,
                cardLabel = cryptoManager.decrypt(entity.encryptedCardLabel, AAD_AUDIT_LABEL),
                actionType = AuditActionType.fromStored(
                    cryptoManager.decrypt(entity.encryptedActionType, AAD_AUDIT_ACTION)
                ),
                authMethod = cryptoManager.decrypt(entity.encryptedAuthMethod, AAD_AUDIT_AUTH),
                timestampMillis = entity.timestampMillis
            )
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val AAD_NICKNAME = "vaultcard:v1:nickname"
        private const val AAD_BANK = "vaultcard:v1:bank"
        private const val AAD_HOLDER = "vaultcard:v1:holder"
        private const val AAD_NUMBER = "vaultcard:v1:number"
        private const val AAD_EXP_MONTH = "vaultcard:v1:exp_month"
        private const val AAD_EXP_YEAR = "vaultcard:v1:exp_year"
        private const val AAD_CVV = "vaultcard:v1:cvv"
        private const val AAD_NOTES = "vaultcard:v1:notes"
        private const val AAD_AUDIT_LABEL = "vaultcard:v1:audit_label"
        private const val AAD_AUDIT_ACTION = "vaultcard:v1:audit_action"
        private const val AAD_AUDIT_AUTH = "vaultcard:v1:audit_auth"
    }
}
