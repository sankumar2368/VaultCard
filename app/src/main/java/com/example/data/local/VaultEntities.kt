package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room entity storing all sensitive card details encrypted at the field level
 * with Android Keystore AES-256-GCM. Zero plaintext PAN, CVV, expiry, or holder name
 * is ever written to SQLite.
 */
@Entity(tableName = "encrypted_cards")
data class EncryptedCardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val encryptedNickname: String,
    val encryptedBankName: String,
    val encryptedCardholderName: String,
    val encryptedCardNumber: String,
    val encryptedExpiryMonth: String,
    val encryptedExpiryYear: String,
    val encryptedCvv: String,
    val encryptedNotes: String,
    val cardType: String,
    val network: String,
    val gradientId: String,
    val isFavorite: Boolean = false,
    val accessCount: Int = 0,
    val lastAccessedAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long
)

/**
 * Room entity storing every vault access audit event encrypted at the field level
 * with Android Keystore AES-256-GCM.
 */
@Entity(tableName = "encrypted_audit_logs")
data class EncryptedAuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val encryptedCardLabel: String,
    val encryptedActionType: String,
    val encryptedAuthMethod: String,
    val timestampMillis: Long
)
