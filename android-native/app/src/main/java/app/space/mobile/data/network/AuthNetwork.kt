package app.space.mobile.data.network

import app.space.mobile.data.auth.TokenManager
import com.google.gson.Gson
import okhttp3.Authenticator
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

/**
 * Attaches only HTTP access JWT tokens (never E2EE key material) to authenticated calls
 * and rewrites base host dynamically when the user changes Wi-Fi / LAN server URLs.
 */
class AuthInterceptor(private val tokenManager: TokenManager) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        var request = chain.request()

        // Dynamically point to currently selected server URL
        val configuredBase = tokenManager.getServerUrl().toHttpUrlOrNull()
        if (configuredBase != null && !request.url.host.endsWith("itunes.apple.com") && !request.url.host.endsWith("klipy.com")) {
            val newUrl = request.url.newBuilder()
                .scheme(configuredBase.scheme)
                .host(configuredBase.host)
                .port(configuredBase.port)
                .build()
            request = request.newBuilder().url(newUrl).build()
        }

        val path = request.url.encodedPath
        val isPublicAuth = path.endsWith("/api/auth/login") ||
            path.endsWith("/api/auth/signup") ||
            path.endsWith("/api/auth/refresh") ||
            path.endsWith("/api/auth/check-email") ||
            path.endsWith("/api/auth/check-username") ||
            path.endsWith("/api/auth/check-password") ||
            path.contains("/api/auth/forgot-password/")

        val token = tokenManager.getAccessToken()
        if (!isPublicAuth && !token.isNullOrBlank()) {
            request = request.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        }

        return chain.proceed(request)
    }
}

/**
 * Transparently refreshes expired JWT access tokens via POST /api/auth/refresh on HTTP 401
 * without forcing users out unless the refresh token itself is rejected.
 */
class TokenAuthenticator(
    private val tokenManager: TokenManager,
    private val gson: Gson
) : Authenticator {
    private val lock = Any()
    private val rawClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    override fun authenticate(route: Route?, response: Response): Request? {
        if (responseCount(response) >= 2) return null
        val path = response.request.url.encodedPath
        if (path.endsWith("/api/auth/login") || path.endsWith("/api/auth/signup") || path.endsWith("/api/auth/refresh")) {
            return null
        }

        synchronized(lock) {
            val requestToken = response.request.header("Authorization")?.removePrefix("Bearer ")?.trim()
            val latestToken = tokenManager.getAccessToken()
            if (!latestToken.isNullOrBlank() && latestToken != requestToken) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $latestToken")
                    .build()
            }

            val refreshToken = tokenManager.getRefreshToken() ?: return null
            val refreshUrl = "${tokenManager.getServerUrl()}/api/auth/refresh"
            val body = gson.toJson(mapOf("refreshToken" to refreshToken))
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val refreshReq = Request.Builder().url(refreshUrl).post(body).build()

            return try {
                rawClient.newCall(refreshReq).execute().use { refreshRes ->
                    if (!refreshRes.isSuccessful) {
                        if (refreshRes.code == 401 || refreshRes.code == 403) {
                            tokenManager.clearAuthTokens()
                        }
                        return null
                    }
                    val parsed = gson.fromJson(refreshRes.body?.string() ?: "{}", RefreshResponse::class.java)
                    val newAccess = parsed.token
                    if (parsed.ok && !newAccess.isNullOrBlank()) {
                        tokenManager.saveTokens(newAccess, parsed.refreshToken ?: refreshToken)
                        response.request.newBuilder()
                            .header("Authorization", "Bearer $newAccess")
                            .build()
                    } else {
                        null
                    }
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}

interface SpaceApiService {
    @GET("/api/health")
    suspend fun health(): ApiBasicResponse

    @POST("/api/auth/login")
    suspend fun login(@Body body: Map<String, @JvmSuppressWildcards Any>): AuthResponse

    @POST("/api/auth/signup")
    suspend fun signup(@Body body: Map<String, @JvmSuppressWildcards Any>): AuthResponse

    @POST("/api/auth/verify-token")
    suspend fun verifyToken(@Body body: Map<String, String>): AuthResponse

    @POST("/api/auth/check-email")
    suspend fun checkEmail(@Body body: Map<String, String>): CheckFieldResponse

    @POST("/api/auth/check-username")
    suspend fun checkUsername(@Body body: Map<String, String>): CheckFieldResponse

    @POST("/api/auth/check-password")
    suspend fun checkPassword(@Body body: Map<String, String>): CheckFieldResponse

    @POST("/api/auth/forgot-password/verify-recovery")
    suspend fun verifyRecovery(@Body body: Map<String, String>): ApiBasicResponse

    @POST("/api/auth/forgot-password/reset")
    suspend fun resetWithRecovery(@Body body: Map<String, String>): ApiBasicResponse

    @DELETE("/api/auth/account")
    suspend fun deleteAccount(): ApiBasicResponse

    @POST("/api/auth/onboarding/complete")
    suspend fun completeOnboarding(@Body body: Map<String, @JvmSuppressWildcards Any?>): AuthResponse

    @GET("/api/auth/bootstrap")
    suspend fun bootstrap(): BootstrapResponse

    @GET("/api/auth/keys/backup")
    suspend fun getKeyBackup(): KeyBackupResponse

    @POST("/api/auth/keys/backup")
    suspend fun saveKeyBackup(@Body body: Map<String, @JvmSuppressWildcards Any?>): ApiBasicResponse

    @POST("/api/auth/user/public-key")
    suspend fun savePublicKey(@Body body: Map<String, @JvmSuppressWildcards Any?>): ApiBasicResponse

    @POST("/api/auth/recovery-key")
    suspend fun saveRecoveryKey(@Body body: Map<String, String>): ApiBasicResponse

    @PATCH("/api/auth/status")
    suspend fun updateStatus(@Body body: Map<String, String>): ApiBasicResponse

    @PATCH("/api/auth/activity")
    suspend fun updateActivity(@Body body: Map<String, String>): ApiBasicResponse

    @PATCH("/api/auth/user/profile")
    suspend fun updateProfile(@Body body: Map<String, @JvmSuppressWildcards Any?>): AuthResponse

    @PATCH("/api/auth/password")
    suspend fun changePassword(@Body body: Map<String, @JvmSuppressWildcards Any?>): ApiBasicResponse

    @POST("/api/auth/user/note")
    suspend fun saveNote(@Body body: Map<String, @JvmSuppressWildcards Any?>): Map<String, Any?>

    @DELETE("/api/auth/user/note")
    suspend fun deleteNote(): ApiBasicResponse

    @POST("/api/auth/user/{userId}/note/react")
    suspend fun reactToNote(@Path("userId") userId: String, @Body body: Map<String, @JvmSuppressWildcards Any?>): ApiBasicResponse

    @GET("/api/auth/user/{userId}/public-key")
    suspend fun getUserPublicKey(@Path("userId") userId: String): PublicKeyResponse

    @GET("/api/auth/search")
    suspend fun searchUsers(@Query("q") q: String): SearchUsersResponse

    @POST("/api/auth/friends/request")
    suspend fun sendFriendRequest(@Body body: Map<String, String>): ApiBasicResponse

    @POST("/api/auth/friends/accept")
    suspend fun acceptFriendRequest(@Body body: Map<String, String>): ApiBasicResponse

    @POST("/api/auth/friends/reject")
    suspend fun rejectFriendRequest(@Body body: Map<String, String>): ApiBasicResponse

    @POST("/api/auth/friends/remove")
    suspend fun removeFriend(@Body body: Map<String, String>): ApiBasicResponse

    @POST("/api/auth/friends/block")
    suspend fun blockUser(@Body body: Map<String, String>): ApiBasicResponse

    @POST("/api/auth/friends/unblock")
    suspend fun unblockUser(@Body body: Map<String, String>): ApiBasicResponse

    @POST("/api/auth/friends/nickname")
    suspend fun setNickname(@Body body: Map<String, String>): ApiBasicResponse

    @POST("/api/auth/messages/request")
    suspend fun sendOneTimeMessage(@Body body: Map<String, String>): ApiBasicResponse

    @POST("/api/auth/messages/request/action")
    suspend fun actOnMessageRequest(@Body body: Map<String, String>): ApiBasicResponse

    @GET("/api/messages/{roomId}")
    suspend fun getMessages(@Path("roomId") roomId: String): MessagesResponse

    @POST("/api/messages")
    suspend fun sendMessage(@Body body: Map<String, @JvmSuppressWildcards Any?>): SendMessageResponse

    @PUT("/api/messages/{id}")
    suspend fun editMessage(@Path("id") id: String, @Body body: Map<String, String>): ApiBasicResponse

    @DELETE("/api/messages/{id}")
    suspend fun deleteMessage(@Path("id") id: String): ApiBasicResponse

    @POST("/api/messages/{id}/react")
    suspend fun reactMessage(@Path("id") id: String, @Body body: Map<String, String>): ApiBasicResponse

    @GET("/api/groups/{id}")
    suspend fun getGroup(@Path("id") id: String): Map<String, Any?>

    @POST("/api/groups/create")
    suspend fun createGroup(@Body body: Map<String, @JvmSuppressWildcards Any?>): Map<String, Any?>

    @POST("/api/groups/{id}/leave")
    suspend fun leaveGroup(@Path("id") id: String): ApiBasicResponse

    @GET("/api/spaces/{id}")
    suspend fun getSpace(@Path("id") id: String): SpaceDetailResponse

    @POST("/api/spaces")
    suspend fun createSpace(@Body body: Map<String, @JvmSuppressWildcards Any?>): SpaceDetailResponse

    @GET("/api/spaces/explore")
    suspend fun exploreSpaces(@Query("q") q: String? = null, @Query("category") category: String? = null): ExploreSpacesResponse

    @GET("/api/spaces/explore/{id}")
    suspend fun previewPublicSpace(@Path("id") id: String): SpaceDetailResponse

    @POST("/api/spaces/{id}/join-public")
    suspend fun joinPublicSpace(@Path("id") id: String): SpaceDetailResponse

    @POST("/api/spaces/join/{code}")
    suspend fun joinSpaceByInvite(@Path("code") code: String): SpaceDetailResponse

    @POST("/api/spaces/{id}/channels")
    suspend fun createChannel(@Path("id") id: String, @Body body: Map<String, @JvmSuppressWildcards Any?>): Map<String, Any?>

    @POST("/api/spaces/{id}/invites")
    suspend fun createSpaceInvite(@Path("id") id: String): Map<String, Any?>

    @POST("/api/spaces/{id}/leave")
    suspend fun leaveSpace(@Path("id") id: String): ApiBasicResponse

    @PATCH("/api/notifications/{id}/read")
    suspend fun markNotificationRead(@Path("id") id: String): ApiBasicResponse

    @PATCH("/api/notifications/read-all")
    suspend fun markAllNotificationsRead(): ApiBasicResponse

    @GET("/api/pins/channel")
    suspend fun getChannelPins(@Query("roomId") roomId: String): ChannelPinsResponse

    @POST("/api/pins/channel")
    suspend fun pinChannelMessage(@Body body: Map<String, @JvmSuppressWildcards Any?>): ApiBasicResponse

    @DELETE("/api/pins/channel/{messageId}")
    suspend fun deleteChannelPin(@Path("messageId") messageId: String): ApiBasicResponse

    @GET("/api/pins/private")
    suspend fun getSavedMessages(@Query("kind") kind: String? = null): SavedMessagesResponse

    @POST("/api/pins/private")
    suspend fun savePrivatePinOrStar(@Body body: Map<String, @JvmSuppressWildcards Any?>): ApiBasicResponse

    @DELETE("/api/pins/private/{messageId}")
    suspend fun deleteSavedMessage(@Path("messageId") messageId: String, @Query("kind") kind: String): ApiBasicResponse

    @POST("/api/get-token")
    suspend fun getLiveKitToken(@Body body: Map<String, String>): LiveKitTokenResponse

    @Multipart
    @POST("/api/upload")
    suspend fun uploadFile(@Part file: MultipartBody.Part): UploadResponse

    @Multipart
    @POST("/api/tickets")
    suspend fun submitTicket(
        @Part("category") category: RequestBody,
        @Part("subject") subject: RequestBody,
        @Part("description") description: RequestBody,
        @Part("email") email: RequestBody?,
        @Part("userId") userId: RequestBody?,
        @Part("username") username: RequestBody?,
        @Part media: List<MultipartBody.Part>
    ): TicketsResponse

    @GET("/api/tickets/user/{userId}")
    suspend fun getMyTickets(@Path("userId") userId: String): TicketsResponse

    @POST("/api/tickets/track")
    suspend fun trackTicket(@Body body: Map<String, String>): TicketsResponse

    @POST("/api/reports")
    suspend fun submitReport(@Body body: Map<String, @JvmSuppressWildcards Any?>): ApiBasicResponse
}

object NetworkModule {
    fun createApiService(tokenManager: TokenManager): Pair<SpaceApiService, OkHttpClient> {
        val gson = Gson()
        val client = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(tokenManager))
            .authenticator(TokenAuthenticator(tokenManager, gson))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl("${tokenManager.getServerUrl()}/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()

        return retrofit.create(SpaceApiService::class.java) to client
    }
}
