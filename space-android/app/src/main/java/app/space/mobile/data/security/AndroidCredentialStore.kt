package app.space.mobile.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class StoredKeyPair(val publicKeyB64: String, val privateKeyB64: String) {
    override fun toString(): String = "StoredKeyPair(publicKeyB64=<redacted>, privateKeyB64=<redacted>)"
}

data class StoredSession(val accountId: String, val accessToken: String, val refreshToken: String) {
    override fun toString(): String = "StoredSession(accountId=$accountId, tokens=<redacted>)"
}

class CredentialStoreException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Stores only ciphertext in preferences. Each account has an independent Android Keystore AES key,
 * and access token, refresh token, and private key use separate authenticated-encryption records.
 */
class AndroidCredentialStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "space_secure_credentials",
        Context.MODE_PRIVATE
    )
    private val lock = Any()

    fun activeAccountId(): String? = preferences.getString(ACTIVE_ACCOUNT, null)

    fun activeSession(): StoredSession? {
        val accountId = activeAccountId() ?: return null
        val access = read(accountId, ACCESS_TOKEN) ?: return null
        val refresh = read(accountId, REFRESH_TOKEN) ?: return null
        return StoredSession(accountId, access, refresh)
    }

    fun accessToken(): String? {
        val accountId = activeAccountId() ?: return null
        return read(accountId, ACCESS_TOKEN)
    }

    fun refreshToken(accountId: String): String? = read(accountId, REFRESH_TOKEN)

    fun saveSession(accountId: String, accessToken: String, refreshToken: String) {
        require(accountId.isNotBlank() && accessToken.isNotBlank() && refreshToken.isNotBlank())
        synchronized(lock) {
            write(accountId, ACCESS_TOKEN, accessToken)
            write(accountId, REFRESH_TOKEN, refreshToken)
            if (!preferences.edit().putString(ACTIVE_ACCOUNT, accountId).commit()) {
                throw CredentialStoreException("Could not activate account credentials")
            }
        }
    }

    fun savePrivateKey(accountId: String, publicKeyB64: String, privateKeyB64: String) {
        require(accountId.isNotBlank() && publicKeyB64.isNotBlank() && privateKeyB64.isNotBlank())
        synchronized(lock) {
            write(accountId, PUBLIC_KEY, publicKeyB64)
            write(accountId, PRIVATE_KEY, privateKeyB64)
        }
    }

    fun privateKeyPair(accountId: String): StoredKeyPair? {
        val publicKey = read(accountId, PUBLIC_KEY) ?: return null
        val privateKey = read(accountId, PRIVATE_KEY) ?: return null
        return StoredKeyPair(publicKey, privateKey)
    }

    /** Local logout removes both tokens, the private key, and the per-account Keystore key. */
    fun logout(accountId: String? = activeAccountId()) {
        if (accountId.isNullOrBlank()) return
        synchronized(lock) {
            val editor = preferences.edit()
                .remove(storageKey(accountId, ACCESS_TOKEN))
                .remove(storageKey(accountId, REFRESH_TOKEN))
                .remove(storageKey(accountId, PUBLIC_KEY))
                .remove(storageKey(accountId, PRIVATE_KEY))
            if (preferences.getString(ACTIVE_ACCOUNT, null) == accountId) {
                editor.remove(ACTIVE_ACCOUNT)
            }
            if (!editor.commit()) throw CredentialStoreException("Could not clear account credentials")
            try {
                keyStore().deleteEntry(keyAlias(accountId))
            } catch (error: Exception) {
                throw CredentialStoreException("Could not remove the account Keystore key", error)
            }
        }
    }

    private fun read(accountId: String, field: String): String? = synchronized(lock) {
        val encoded = preferences.getString(storageKey(accountId, field), null) ?: return@synchronized null
        try {
            val bytes = Base64.decode(encoded, Base64.NO_WRAP)
            if (bytes.size <= IV_LENGTH) throw IllegalArgumentException("Invalid encrypted record")
            val iv = bytes.copyOfRange(0, IV_LENGTH)
            val ciphertext = bytes.copyOfRange(IV_LENGTH, bytes.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(accountId), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(aad(accountId, field))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (error: Exception) {
            throw CredentialStoreException("Could not decrypt stored account credentials", error)
        }
    }

    private fun write(accountId: String, field: String, value: String) {
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey(accountId))
            cipher.updateAAD(aad(accountId, field))
            val ciphertext = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val encoded = Base64.encodeToString(
                ByteBuffer.allocate(cipher.iv.size + ciphertext.size).put(cipher.iv).put(ciphertext).array(),
                Base64.NO_WRAP
            )
            if (!preferences.edit().putString(storageKey(accountId, field), encoded).commit()) {
                throw CredentialStoreException("Could not persist encrypted account credentials")
            }
        } catch (error: CredentialStoreException) {
            throw error
        } catch (error: Exception) {
            throw CredentialStoreException("Could not encrypt account credentials", error)
        }
    }

    private fun secretKey(accountId: String): SecretKey {
        val store = keyStore()
        val alias = keyAlias(accountId)
        val existing = store.getKey(alias, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }

    private fun keyAlias(accountId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(accountId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "space.account.$digest"
    }

    private fun storageKey(accountId: String, field: String): String =
        "${keyAlias(accountId)}.$field"

    private fun aad(accountId: String, field: String): ByteArray =
        "space-credential\u0000$accountId\u0000$field".toByteArray(Charsets.UTF_8)

    private companion object {
        const val ACTIVE_ACCOUNT = "active_account"
        const val ACCESS_TOKEN = "access_token"
        const val REFRESH_TOKEN = "refresh_token"
        const val PUBLIC_KEY = "public_key"
        const val PRIVATE_KEY = "private_key"
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
        const val TAG_BITS = 128
    }
}
