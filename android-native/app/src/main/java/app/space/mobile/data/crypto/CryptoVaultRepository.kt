package app.space.mobile.data.crypto

import android.content.Context
import app.space.mobile.data.auth.TokenManager
import app.space.mobile.data.network.SpaceApiService
import app.space.mobile.data.network.UserDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.space_core.CachedMessageRow
import uniffi.space_core.EscrowedKeyBundle
import uniffi.space_core.ProbeServerResult
import uniffi.space_core.cacheMessages
import uniffi.space_core.canonicalDmRoomId
import uniffi.space_core.clearLocalCache
import uniffi.space_core.decryptEscrowedPrivateKey
import uniffi.space_core.decryptMessage
import uniffi.space_core.discoverLanSpaceServers
import uniffi.space_core.encryptGroupMessage
import uniffi.space_core.encryptMessage
import uniffi.space_core.encryptPrivateKeyForBackup
import uniffi.space_core.exportEncryptedKeyBundle
import uniffi.space_core.generateIdentityKeypair
import uniffi.space_core.getCachedMessages
import uniffi.space_core.importEncryptedKeyBundle
import uniffi.space_core.initLocalCache
import uniffi.space_core.probeBackendHealth
import uniffi.space_core.verifyKeypairMatch
import java.io.File

sealed class VaultSyncResult {
    data class Unlocked(val publicKey: String, val privateKey: String) : VaultSyncResult()
    data class NeedsUnlock(val message: String) : VaultSyncResult()
}

/**
 * Coordinates Rust `space-core` UniFFI cryptography, Android Keystore key storage,
 * cloud vault backup (`/api/auth/keys/backup`), and local SQLite decrypted cache.
 */
class CryptoVaultRepository(
    context: Context,
    private val tokenManager: TokenManager,
    private val api: SpaceApiService
) {
    init {
        val dbFile = File(context.filesDir, "space_e2ee_cache.db")
        runCatching { initLocalCache(dbFile.absolutePath) }
    }

    suspend fun syncOnSessionStart(user: UserDto, loginPassword: String?): VaultSyncResult =
        withContext(Dispatchers.Default) {
            val userId = user.userId
            if (userId.isBlank()) return@withContext VaultSyncResult.NeedsUnlock("Missing userId")

            val storedPriv = tokenManager.getPrivateKey(userId)
            val storedPub = tokenManager.getPublicKey(userId)

            val serverBackup = runCatching { api.getKeyBackup() }.getOrNull()
            val serverPub = serverBackup?.publicKey ?: user.publicKey
            val serverEncPriv = serverBackup?.encryptedPrivateKey ?: user.encryptedPrivateKey
            val serverSalt = serverBackup?.keySalt ?: user.keySalt

            // 1. Check Keystore-stored private key against server public key
            if (!storedPriv.isNullOrBlank()) {
                val valid = if (!serverPub.isNullOrBlank()) {
                    verifyKeypairMatch(storedPriv, serverPub)
                } else if (!storedPub.isNullOrBlank()) {
                    verifyKeypairMatch(storedPriv, storedPub)
                } else {
                    false
                }
                if (valid) {
                    val pubToUse = serverPub ?: storedPub!!
                    tokenManager.saveE2eeKeyPair(userId, storedPriv, pubToUse)
                    if (!loginPassword.isNullOrBlank() && (serverEncPriv.isNullOrBlank() || serverSalt.isNullOrBlank())) {
                        val escrow = encryptPrivateKeyForBackup(storedPriv, pubToUse, loginPassword)
                        runCatching {
                            api.saveKeyBackup(
                                mapOf(
                                    "publicKey" to pubToUse,
                                    "encryptedPrivateKey" to escrow.encryptedPrivateKeyB64,
                                    "keySalt" to escrow.keySalt
                                )
                            )
                        }
                    }
                    return@withContext VaultSyncResult.Unlocked(pubToUse, storedPriv)
                }
            }

            // 2. Restore from cloud encrypted backup using login password inside Rust
            if (!serverEncPriv.isNullOrBlank() && !serverSalt.isNullOrBlank() && !loginPassword.isNullOrBlank()) {
                val restored = runCatching {
                    decryptEscrowedPrivateKey(serverEncPriv, serverSalt, loginPassword, serverPub)
                }.getOrNull()
                if (!restored.isNullOrBlank() && !serverPub.isNullOrBlank()) {
                    tokenManager.saveE2eeKeyPair(userId, restored, serverPub)
                    return@withContext VaultSyncResult.Unlocked(serverPub, restored)
                }
            }

            // 3. Only generate initial keypair if the server has NO existing publicKey for this account
            if (serverPub.isNullOrBlank()) {
                val generated = generateIdentityKeypair()
                tokenManager.saveE2eeKeyPair(userId, generated.privateKeyB64, generated.publicKeyB64)
                val backupPayload = if (!loginPassword.isNullOrBlank()) {
                    val escrow = encryptPrivateKeyForBackup(
                        generated.privateKeyB64,
                        generated.publicKeyB64,
                        loginPassword
                    )
                    mapOf(
                        "publicKey" to generated.publicKeyB64,
                        "encryptedPrivateKey" to escrow.encryptedPrivateKeyB64,
                        "keySalt" to escrow.keySalt
                    )
                } else {
                    mapOf("publicKey" to generated.publicKeyB64)
                }
                runCatching { api.savePublicKey(backupPayload) }
                return@withContext VaultSyncResult.Unlocked(generated.publicKeyB64, generated.privateKeyB64)
            }

            // Do NOT overwrite an existing account's public key!
            VaultSyncResult.NeedsUnlock(
                "Enter your Recovery PIN, previous password, or paste SPACE-KEY-V1 transfer key to sync laptop chats."
            )
        }

    suspend fun unlockWithPassphraseOrPin(
        user: UserDto,
        passphrase: String
    ): Result<VaultSyncResult.Unlocked> = withContext(Dispatchers.Default) {
        runCatching {
            val backup = api.getKeyBackup()
            val pub = backup.publicKey ?: user.publicKey
                ?: error("Account has no public key registered yet.")
            val enc = backup.encryptedPrivateKey ?: user.encryptedPrivateKey
                ?: error("No cloud key backup stored yet. Sync from your laptop browser first.")
            val salt = backup.keySalt ?: user.keySalt
                ?: error("Missing salt for cloud backup.")
            val restoredPriv = decryptEscrowedPrivateKey(enc, salt, passphrase, pub)
            tokenManager.saveE2eeKeyPair(user.userId, restoredPriv, pub)
            VaultSyncResult.Unlocked(pub, restoredPriv)
        }
    }

    suspend fun importTransferBundle(
        user: UserDto,
        bundle: String,
        pin: String?,
        backupPassword: String?
    ): Result<VaultSyncResult.Unlocked> = withContext(Dispatchers.Default) {
        runCatching {
            val pub = user.publicKey ?: api.getKeyBackup().publicKey
                ?: error("No account public key on server.")
            val priv = importEncryptedKeyBundle(bundle, pin?.takeIf { it.isNotBlank() }, pub)
            tokenManager.saveE2eeKeyPair(user.userId, priv, pub)
            if (!backupPassword.isNullOrBlank()) {
                val escrow = encryptPrivateKeyForBackup(priv, pub, backupPassword)
                runCatching {
                    api.saveKeyBackup(
                        mapOf(
                            "publicKey" to pub,
                            "encryptedPrivateKey" to escrow.encryptedPrivateKeyB64,
                            "keySalt" to escrow.keySalt
                        )
                    )
                }
            }
            VaultSyncResult.Unlocked(pub, priv)
        }
    }

    suspend fun exportTransferBundle(userId: String, recoveryPin: String?): Result<String> =
        withContext(Dispatchers.Default) {
            runCatching {
                val priv = tokenManager.getPrivateKey(userId)
                    ?: error("No unlocked private key on this device.")
                exportEncryptedKeyBundle(priv, recoveryPin?.takeIf { it.isNotBlank() })
            }
        }

    fun encryptPrivateKeyBackup(userId: String, password: String): Result<EscrowedKeyBundle> =
        runCatching {
            val priv = tokenManager.getPrivateKey(userId)
                ?: error("Unlock your E2EE key on this device before changing your password.")
            val pub = tokenManager.getPublicKey(userId)
                ?: error("Account public key is missing on this device.")
            encryptPrivateKeyForBackup(priv, pub, password)
        }

    suspend fun savePasswordEscrowBackup(userId: String, password: String): Result<Unit> =
        withContext(Dispatchers.Default) {
            runCatching {
                val priv = tokenManager.getPrivateKey(userId) ?: error("Private key locked")
                val pub = tokenManager.getPublicKey(userId) ?: error("Public key missing")
                val escrow = encryptPrivateKeyForBackup(priv, pub, password)
                val res = api.saveKeyBackup(
                    mapOf(
                        "publicKey" to pub,
                        "encryptedPrivateKey" to escrow.encryptedPrivateKeyB64,
                        "keySalt" to escrow.keySalt
                    )
                )
                if (!res.ok) error(res.message ?: "Backup upload failed")
            }
        }

    fun encryptDm(plaintextJson: String, senderPub: String, recipientPub: String?): String =
        encryptMessage(plaintextJson, senderPub, recipientPub)

    fun encryptGroup(plaintextJson: String, memberKeys: Map<String, String>): String =
        encryptGroupMessage(plaintextJson, memberKeys)

    fun decrypt(rawContent: String, userId: String): String {
        val priv = tokenManager.getPrivateKey(userId) ?: return "[Locked encrypted message]"
        return runCatching { decryptMessage(rawContent, priv, userId) }.getOrElse {
            if (rawContent.trim().startsWith("{")) {
                rawContent
            } else {
                "[Encrypted message — sync E2EE key in Settings]"
            }
        }
    }

    fun dmRoomId(userA: String, userB: String): String = canonicalDmRoomId(userA, userB)

    fun upsertCache(rows: List<CachedMessageRow>) {
        if (rows.isNotEmpty()) runCatching { cacheMessages(rows) }
    }

    fun loadCache(roomId: String, limit: UInt = 100u): List<CachedMessageRow> =
        runCatching { getCachedMessages(roomId, limit) }.getOrDefault(emptyList())

    fun wipeCache() {
        runCatching { clearLocalCache() }
    }

    suspend fun probeServer(url: String): ProbeServerResult = withContext(Dispatchers.IO) {
        probeBackendHealth(url)
    }

    suspend fun scanWifiServers(candidates: List<String>): List<ProbeServerResult> =
        withContext(Dispatchers.IO) {
            discoverLanSpaceServers(candidates)
        }
}
