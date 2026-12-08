package com.example.security

import com.example.domain.CardNetwork
import com.example.domain.CardType
import com.example.domain.PaymentCard
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Portable 100% offline encrypted backup & restore manager.
 * Derives a 256-bit AES key from the user's backup password using PBKDF2-HMAC-SHA256
 * (120,000 iterations + 16-byte random salt) and encrypts the entire card vault with AES-256-GCM
 * (12-byte random IV + 128-bit authentication tag + domain AAD).
 */
object EncryptedBackupManager {

    private const val BACKUP_MAGIC = "VAULTCARD_ENC_BACKUP_V1"
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128

    fun createEncryptedBackupPayload(cards: List<PaymentCard>, password: String): String {
        require(password.length >= 6) { "Backup password must be at least 6 characters." }

        val plaintextBytes = serializeCards(cards)

        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val secretKey = deriveAesKey(password.toCharArray(), salt)

        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(BACKUP_MAGIC.toByteArray(StandardCharsets.UTF_8))
        val ciphertext = cipher.doFinal(plaintextBytes)

        val saltB64 = encodeBase64(salt)
        val ivB64 = encodeBase64(iv)
        val cipherB64 = encodeBase64(ciphertext)

        return buildString {
            append("{\n")
            append("  \"magic\": \"").append(BACKUP_MAGIC).append("\",\n")
            append("  \"iterations\": ").append(PBKDF2_ITERATIONS).append(",\n")
            append("  \"salt\": \"").append(saltB64).append("\",\n")
            append("  \"iv\": \"").append(ivB64).append("\",\n")
            append("  \"ciphertext\": \"").append(cipherB64).append("\"\n")
            append("}")
        }
    }

    fun decryptBackupPayload(encryptedEnvelopeJson: String, password: String): List<PaymentCard> {
        require(password.isNotEmpty()) { "Enter your backup password." }
        val trimmed = encryptedEnvelopeJson.trim()
        val magic = extractJsonString(trimmed, "magic")
        require(magic == BACKUP_MAGIC) { "Invalid VaultCard backup file format." }

        val iterations = extractJsonInt(trimmed, "iterations") ?: PBKDF2_ITERATIONS
        val saltB64 = extractJsonString(trimmed, "salt")
            ?: throw IllegalArgumentException("Corrupted backup file (missing salt).")
        val ivB64 = extractJsonString(trimmed, "iv")
            ?: throw IllegalArgumentException("Corrupted backup file (missing iv).")
        val cipherB64 = extractJsonString(trimmed, "ciphertext")
            ?: throw IllegalArgumentException("Corrupted backup file (missing ciphertext).")

        val salt = decodeBase64(saltB64)
        val iv = decodeBase64(ivB64)
        val ciphertext = decodeBase64(cipherB64)

        val secretKey = deriveAesKey(password.toCharArray(), salt, iterations)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(BACKUP_MAGIC.toByteArray(StandardCharsets.UTF_8))

        val decryptedBytes = try {
            cipher.doFinal(ciphertext)
        } catch (e: Exception) {
            throw IllegalArgumentException("Incorrect backup password or corrupted backup file.", e)
        }

        return deserializeCards(decryptedBytes)
    }

    private fun serializeCards(cards: List<PaymentCard>): ByteArray {
        val baos = ByteArrayOutputStream()
        DataOutputStream(baos).use { out ->
            out.writeInt(1) // schema version
            out.writeLong(System.currentTimeMillis())
            out.writeInt(cards.size)
            cards.forEach { card ->
                out.writeUTF(card.nickname)
                out.writeUTF(card.bankName)
                out.writeUTF(card.cardholderName)
                out.writeUTF(card.digits)
                out.writeUTF(card.expiryMonth)
                out.writeUTF(card.expiryYear)
                out.writeUTF(card.cvv)
                out.writeUTF(card.cardType.name)
                out.writeUTF(card.network.name)
                out.writeUTF(card.gradientId)
                out.writeUTF(card.notes)
                out.writeBoolean(card.isFavorite)
                out.writeInt(card.accessCount)
                out.writeLong(card.lastAccessedAt ?: 0L)
                out.writeLong(card.createdAt)
            }
        }
        return baos.toByteArray()
    }

    private fun deserializeCards(bytes: ByteArray): List<PaymentCard> {
        val bais = ByteArrayInputStream(bytes)
        return DataInputStream(bais).use { input ->
            val version = input.readInt()
            require(version == 1) { "Unsupported backup version: $version" }
            input.readLong() // exportedAt
            val count = input.readInt()
            val list = ArrayList<PaymentCard>(count.coerceAtLeast(0))
            for (i in 0 until count) {
                val nickname = input.readUTF()
                val bankName = input.readUTF()
                val cardholderName = input.readUTF()
                val cardNumber = input.readUTF()
                val expiryMonth = input.readUTF()
                val expiryYear = input.readUTF()
                val cvv = input.readUTF()
                val cardType = CardType.fromStored(input.readUTF())
                val network = CardNetwork.fromStored(input.readUTF())
                val gradientId = input.readUTF().ifBlank { "obsidian_carbon" }
                val notes = input.readUTF()
                val isFavorite = input.readBoolean()
                val accessCount = input.readInt()
                val lastAccRaw = input.readLong()
                val createdAt = input.readLong()

                list.add(
                    PaymentCard(
                        nickname = nickname,
                        bankName = bankName,
                        cardholderName = cardholderName,
                        cardNumber = cardNumber,
                        expiryMonth = expiryMonth,
                        expiryYear = expiryYear,
                        cvv = cvv,
                        cardType = cardType,
                        network = network,
                        gradientId = gradientId,
                        notes = notes,
                        isFavorite = isFavorite,
                        accessCount = accessCount,
                        lastAccessedAt = lastAccRaw.takeIf { it > 0L },
                        createdAt = createdAt
                    )
                )
            }
            list
        }
    }

    private fun extractJsonString(json: String, key: String): String? {
        val regex = Regex("\"$key\"\\s*:\\s*\"([^\"]*)\"")
        return regex.find(json)?.groupValues?.getOrNull(1)
    }

    private fun extractJsonInt(json: String, key: String): Int? {
        val regex = Regex("\"$key\"\\s*:\\s*(\\d+)")
        return regex.find(json)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun encodeBase64(bytes: ByteArray): String {
        return try {
            java.util.Base64.getEncoder().encodeToString(bytes)
        } catch (_: Throwable) {
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        }
    }

    private fun decodeBase64(encoded: String): ByteArray {
        return try {
            java.util.Base64.getDecoder().decode(encoded)
        } catch (_: Throwable) {
            android.util.Base64.decode(encoded, android.util.Base64.NO_WRAP)
        }
    }

    private fun deriveAesKey(
        passwordChars: CharArray,
        salt: ByteArray,
        iterations: Int = PBKDF2_ITERATIONS
    ): SecretKeySpec {
        val spec = PBEKeySpec(passwordChars, salt, iterations, KEY_BITS)
        return try {
            val raw = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
            SecretKeySpec(raw, "AES")
        } finally {
            spec.clearPassword()
            passwordChars.fill('\u0000')
        }
    }
}
