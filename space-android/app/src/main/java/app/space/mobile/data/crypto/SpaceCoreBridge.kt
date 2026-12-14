package app.space.mobile.data.crypto

import app.space.mobile.data.security.StoredKeyPair
import uniffi.space_core.*
import uniffi.space_core.cacheMessages as coreCacheMessages
import uniffi.space_core.canonicalDmRoomId as coreCanonicalDmRoomId
import uniffi.space_core.clearLocalCache as coreClearLocalCache
import uniffi.space_core.decryptEscrowedPrivateKey as coreDecryptEscrowedPrivateKey
import uniffi.space_core.decryptMessage as coreDecryptMessage
import uniffi.space_core.deleteCachedMessage as coreDeleteCachedMessage
import uniffi.space_core.encryptGroupMessage as coreEncryptGroupMessage
import uniffi.space_core.encryptMessage as coreEncryptMessage
import uniffi.space_core.encryptPrivateKeyForBackup as coreEncryptPrivateKeyForBackup
import uniffi.space_core.exportEncryptedKeyBundle as coreExportEncryptedKeyBundle
import uniffi.space_core.generateIdentityKeypair as coreGenerateIdentityKeypair
import uniffi.space_core.getCachedMessages as coreGetCachedMessages
import uniffi.space_core.importEncryptedKeyBundle as coreImportEncryptedKeyBundle
import uniffi.space_core.initLocalCache as coreInitLocalCache
import uniffi.space_core.verifyKeypairMatch as coreVerifyKeypairMatch
import uniffi.space_core.rewrapGroupMessageKeyForRecipient as coreRewrapGroupMessageKeyForRecipient

data class EscrowBackup(
    val publicKeyB64: String,
    val encryptedPrivateKeyB64: String,
    val keySalt: String
)

data class CachedMessage(
    val id: String,
    val roomId: String,
    val senderId: String,
    val senderName: String,
    val plaintext: String,
    val rawContent: String,
    val timestampMs: Long,
    val edited: Boolean = false,
    val replyTo: String? = null,
    val reactionsJson: String? = null
) {
    override fun toString(): String = "CachedMessage(id=$id, roomId=$roomId, plaintext=<redacted>)"
}

/**
 * Thin typed adapter over the UniFFI-generated bindings from the existing space_core crate.
 * The crate owns the web-compatible v2/v3 protocol; this layer does not define another cipher.
 */
class SpaceCoreBridge {
    fun generateIdentityKeyPair(): StoredKeyPair {
        val pair = coreGenerateIdentityKeypair()
        return StoredKeyPair(pair.publicKeyB64, pair.privateKeyB64)
    }

    fun verifyKeyPair(privateKeyB64: String, publicKeyB64: String): Boolean =
        coreVerifyKeypairMatch(privateKeyB64, publicKeyB64)

    fun canonicalDirectRoomId(userA: String, userB: String): String =
        coreCanonicalDmRoomId(userA, userB)

    fun encryptDirectMessage(
        plaintextJson: String,
        senderPublicKeyB64: String,
        recipientPublicKeyB64: String? = null
    ): String = coreEncryptMessage(plaintextJson, senderPublicKeyB64, recipientPublicKeyB64)

    fun encryptGroupMessage(plaintextJson: String, recipientPublicKeys: Map<String, String>): String =
        coreEncryptGroupMessage(plaintextJson, recipientPublicKeys)

    fun decryptMessage(
        envelope: String,
        privateKeyB64: String,
        currentUserId: String? = null
    ): String = coreDecryptMessage(envelope, privateKeyB64, currentUserId)

    fun rewrapGroupMessageKeyForRecipient(
        envelope: String,
        sourcePrivateKeyB64: String,
        sourceUserId: String,
        targetPublicKeyB64: String,
    ): String? = coreRewrapGroupMessageKeyForRecipient(
        envelope,
        sourcePrivateKeyB64,
        sourceUserId,
        targetPublicKeyB64,
    )

    fun encryptPrivateKeyBackup(
        privateKeyB64: String,
        publicKeyB64: String,
        password: String
    ): EscrowBackup {
        val backup = coreEncryptPrivateKeyForBackup(privateKeyB64, publicKeyB64, password)
        return EscrowBackup(
            backup.publicKeyB64,
            backup.encryptedPrivateKeyB64,
            backup.keySalt
        )
    }

    fun restorePrivateKeyBackup(
        backup: EscrowBackup,
        password: String,
        expectedPublicKeyB64: String? = backup.publicKeyB64
    ): String = coreDecryptEscrowedPrivateKey(
        backup.encryptedPrivateKeyB64,
        backup.keySalt,
        password,
        expectedPublicKeyB64
    )

    fun exportKeyBundle(privateKeyB64: String, recoveryPin: String? = null): String =
        coreExportEncryptedKeyBundle(privateKeyB64, recoveryPin)

    fun importKeyBundle(
        bundle: String,
        recoveryPin: String? = null,
        expectedPublicKeyB64: String? = null
    ): String = coreImportEncryptedKeyBundle(bundle, recoveryPin, expectedPublicKeyB64)

    fun initializeLocalCache(databasePath: String) = coreInitLocalCache(databasePath)

    fun cacheMessages(messages: List<CachedMessage>) {
        coreCacheMessages(
            messages.map { message ->
                CachedMessageRow(
                    id = message.id,
                    roomId = message.roomId,
                    senderId = message.senderId,
                    senderName = message.senderName,
                    plaintext = message.plaintext,
                    rawContent = message.rawContent,
                    timestampMs = message.timestampMs,
                    edited = message.edited,
                    replyTo = message.replyTo,
                    reactionsJson = message.reactionsJson
                )
            }
        )
    }

    fun cachedMessages(roomId: String, limit: UInt = 100u): List<CachedMessage> =
        coreGetCachedMessages(roomId, limit).map { row ->
            CachedMessage(
                id = row.id,
                roomId = row.roomId,
                senderId = row.senderId,
                senderName = row.senderName,
                plaintext = row.plaintext,
                rawContent = row.rawContent,
                timestampMs = row.timestampMs,
                edited = row.edited,
                replyTo = row.replyTo,
                reactionsJson = row.reactionsJson
            )
        }

    fun deleteCachedMessage(messageId: String) = coreDeleteCachedMessage(messageId)

    fun clearLocalCache() = coreClearLocalCache()
}
