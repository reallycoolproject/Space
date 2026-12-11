package app.space.mobile.data

import app.space.mobile.data.crypto.SpaceCoreBridge
import app.space.mobile.data.security.AndroidCredentialStore
import app.space.mobile.data.socket.SpaceRealtimeClient

/** Performs a local logout across realtime, decrypted cache, tokens, and account keys. */
class SpaceSessionManager(
    private val credentials: AndroidCredentialStore,
    private val crypto: SpaceCoreBridge
) {
    private var realtime: SpaceRealtimeClient? = null

    @Synchronized
    fun attachRealtime(client: SpaceRealtimeClient?) {
        realtime = client
    }

    @Synchronized
    fun logout() {
        var failure: Exception? = null
        try {
            realtime?.close()
        } catch (error: Exception) {
            failure = error
        } finally {
            realtime = null
        }
        try {
            crypto.clearLocalCache()
        } catch (error: Exception) {
            if (failure == null) failure = error else failure.addSuppressed(error)
        }
        try {
            credentials.logout()
        } catch (error: Exception) {
            if (failure == null) failure = error else failure.addSuppressed(error)
        }
        if (failure != null) {
            throw IllegalStateException("Logout cleanup was incomplete", failure)
        }
    }
}
