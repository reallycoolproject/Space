package app.space.mobile.data.network

import android.util.Base64
import app.space.mobile.BuildConfig
import app.space.mobile.data.security.AndroidCredentialStore
import app.space.mobile.ui.ChannelPermissionOverwriteSummary
import app.space.mobile.ui.ChannelSummary
import app.space.mobile.ui.CustomSpaceEmojiSummary
import app.space.mobile.ui.SpaceCategorySummary
import app.space.mobile.ui.SpaceSettingsUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Authenticator
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import okio.BufferedSink
import okio.source
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class SpaceApiClient(
    private val credentials: AndroidCredentialStore,
    baseUrl: String = BuildConfig.DEFAULT_SERVER_URL,
    private val onTokenRefreshed: (() -> Unit)? = null,
) {
    private val root = baseUrl.trimEnd('/')
    private val refreshLock = Any()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val refreshClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .authenticator(TokenAuthenticator())
        .addInterceptor { chain ->
            val builder = chain.request().newBuilder()
            val request = chain.request()
            val isPublicRequest = request.tag(PublicRequest::class.java) != null
            if (!isPublicRequest) {
                credentials.accessToken()?.let { builder.header("Authorization", "Bearer $it") }
            } else {
                builder.removeHeader("Authorization")
            }
            chain.proceed(builder.build())
        }
        .build()

    suspend fun login(identifier: String, password: String): AuthenticationResult =
        authenticate("/api/auth/login", JSONObject().put("identifier", identifier).put("password", password))

    suspend fun register(email: String, username: String, password: String): AuthenticationResult =
        authenticate(
            "/api/auth/signup",
            JSONObject().put("email", email).put("username", username).put("password", password)
        )

    suspend fun currentUser(): UserProfile = request("GET", "/api/auth/me") { root ->
        userProfile(root.getJSONObject("user"))
    }

    suspend fun completeOnboarding(displayName: String, avatarUrl: String?) {
        request(
            "POST",
            "/api/auth/onboarding/complete",
            JSONObject().put("displayName", displayName).putNullable("avatar", avatarUrl)
        ) { Unit }
    }

    suspend fun reorderSpaceChannels(spaceId: String, channels: List<ChannelSummary>) {
        val values = JSONArray()
        channels.forEachIndexed { index, channel ->
            values.put(JSONObject().put("id", channel.id).put("position", index).put("categoryId", channel.categoryId))
        }
        request(
            "PUT",
            "/api/spaces/${pathSegment(spaceId)}/channels-reorder",
            JSONObject().put("channels", values),
        ) { Unit }
    }

    suspend fun reorderSpaceCategories(spaceId: String, categories: List<SpaceCategorySummary>) {
        val values = JSONArray()
        categories.forEachIndexed { index, category ->
            values.put(JSONObject().put("id", category.id).put("position", index))
        }
        request(
            "PUT",
            "/api/spaces/${pathSegment(spaceId)}/channels-reorder",
            JSONObject().put("categories", values),
        ) { Unit }
    }

    suspend fun updateProfile(
        displayName: String,
        bio: String?,
        pronouns: String?,
        gradientColor1: String,
        gradientColor2: String,
        gradientAngle: Int,
        avatarUrl: String?,
        bannerUrl: String?,
    ) {
        request(
            "PATCH",
            "/api/auth/profile",
            JSONObject().put("displayName", displayName)
                .putNullable("bio", bio)
                .putNullable("pronouns", pronouns)
                .put(
                    "themeGradient",
                    JSONObject()
                        .put("color1", gradientColor1)
                        .put("color2", gradientColor2)
                        .put("angle", gradientAngle),
                )
                .putNullable("avatar", avatarUrl)
                .putNullable("banner", bannerUrl)
        ) { Unit }
    }

    suspend fun updatePresenceStatus(status: String) {
        require(status in setOf("active", "inactive", "dnd", "offline"))
        request("PATCH", "/api/auth/status", JSONObject().put("status", status)) { Unit }
    }

    suspend fun updateCustomActivity(activity: String) {
        require(activity.length <= 100)
        request(
            "PATCH",
            "/api/auth/activity",
            JSONObject().put("customActivity", activity),
        ) { Unit }
    }

    suspend fun updateMyNote(
        text: String,
        emoji: String,
        gif: String,
        duration: String,
        customDurationMinutes: Int?,
        customEmojiJson: String?,
    ) {
        require(duration in setOf("1hour", "4hours", "1day", "manual", "custom"))
        request(
            "POST",
            "/api/auth/user/note",
            JSONObject()
                .put("text", text)
                .put("emoji", emoji)
                .put("gif", gif)
                .put("duration", duration)
                .apply {
                    if (customDurationMinutes != null) put("customDurationMinutes", customDurationMinutes)
                    customEmojiJson?.let { put("customEmoji", JSONObject(it)) }
                },
        ) { Unit }
    }

    suspend fun deleteMyNote() {
        request("DELETE", "/api/auth/user/note") { Unit }
    }

    suspend fun deleteAccount() {
        request("DELETE", "/api/auth/account") { Unit }
    }

    suspend fun supportTickets(userId: String): List<SupportTicket> =
        request("GET", "/api/tickets/user/${pathSegment(userId)}") { root ->
            val tickets = root.getJSONArray("tickets")
            (0 until tickets.length()).map { index -> supportTicket(tickets.getJSONObject(index)) }
        }

    suspend fun createSupportTicket(
        type: String,
        subject: String,
        description: String,
        category: String,
        attachments: List<TicketUploadPart>,
    ): SupportTicket {
        require(type in setOf("bug", "suggestion", "infrastructure", "csam", "other"))
        require(category in setOf("major", "minor"))
        require(subject.length <= 200 && description.length <= 10_000 && attachments.size <= 5)
        val body = ticketMultipart(
            mapOf(
                "type" to type,
                "subject" to subject,
                "description" to description,
                "category" to category,
            ),
            attachments,
        )
        return multipartRequest("/api/tickets", body) { root ->
            supportTicket(root.getJSONObject("ticket"))
        }
    }

    suspend fun replyToSupportTicket(
        ticketId: String,
        content: String,
        attachments: List<TicketUploadPart>,
    ): SupportTicket {
        require(content.length <= 5_000 && attachments.size <= 5)
        val body = ticketMultipart(mapOf("content" to content), attachments)
        return multipartRequest("/api/tickets/${pathSegment(ticketId)}/replies", body) { root ->
            supportTicket(root.getJSONObject("ticket"))
        }
    }

    suspend fun reopenSupportTicket(ticketId: String): SupportTicket =
        request("POST", "/api/tickets/${pathSegment(ticketId)}/reopen", JSONObject()) { root ->
            supportTicket(root.getJSONObject("ticket"))
        }

    suspend fun removeFriend(friendUserId: String) {
        request(
            "POST",
            "/api/auth/friends/remove",
            JSONObject().put("friendUserId", friendUserId),
        ) { Unit }
    }

    suspend fun setFriendNickname(friendUserId: String, nickname: String) {
        require(nickname.length <= 64)
        request(
            "POST",
            "/api/auth/friends/nickname",
            JSONObject().put("friendUserId", friendUserId).put("nickname", nickname),
        ) { Unit }
    }

    suspend fun setOneTimeMessagesAllowed(allowed: Boolean) {
        request("POST", "/api/auth/privacy/one-time-messages", JSONObject().put("allow", allowed)) { Unit }
    }

    suspend fun groupAddPrivacy(): ApiObject =
        request("GET", "/api/auth/privacy/group-adds") { ApiObject(it.toString()) }

    suspend fun setGroupAddPrivacy(allowed: Boolean, exceptions: List<String>) {
        request(
            "POST",
            "/api/auth/privacy/group-adds",
            JSONObject().put("allow", allowed).put("exceptions", JSONArray(exceptions.distinct())),
        ) { Unit }
    }

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
        encryptedPrivateKey: String,
        keySalt: String,
    ) {
        request(
            "PATCH",
            "/api/auth/password",
            JSONObject()
                .put("currentPassword", currentPassword)
                .put("newPassword", newPassword)
                .put("encryptedPrivateKey", encryptedPrivateKey)
                .put("keySalt", keySalt),
        ) { Unit }
    }

    suspend fun saveRecoveryKey(recoveryKey: String, encryptedPrivateKey: String, keySalt: String) {
        request(
            "POST",
            "/api/auth/recovery-key",
            JSONObject()
                .put("recoveryKey", recoveryKey)
                .put("recoveryEncryptedPrivateKey", encryptedPrivateKey)
                .put("recoveryKeySalt", keySalt),
        ) { Unit }
    }

    suspend fun verifyRecoveryKey(identifier: String, recoveryKey: String): RecoveryResetChallenge =
        request(
            "POST",
            "/api/auth/forgot-password/verify-recovery",
            JSONObject().put("identifier", identifier).put("recoveryKey", recoveryKey),
            authenticated = false,
        ) { root ->
            RecoveryResetChallenge(
                resetToken = root.getString("resetToken"),
                encryptedPrivateKey = root.getString("recoveryEncryptedPrivateKey"),
                keySalt = root.getString("recoveryKeySalt"),
                publicKey = root.getString("publicKey"),
            )
        }

    suspend fun resetPassword(
        resetToken: String,
        newPassword: String,
        encryptedPrivateKey: String,
        keySalt: String,
    ) {
        request(
            "POST",
            "/api/auth/forgot-password/reset",
            JSONObject()
                .put("resetToken", resetToken)
                .put("newPassword", newPassword)
                .put("newEncryptedPrivateKey", encryptedPrivateKey)
                .put("newKeySalt", keySalt),
            authenticated = false,
        ) { Unit }
    }

    suspend fun publicKey(userId: String): String =
        request("GET", "/api/auth/user/${pathSegment(userId)}/public-key") { root ->
            root.getString("publicKey")
        }

    suspend fun unblockUser(userId: String) {
        request(
            "POST",
            "/api/auth/friends/unblock",
            JSONObject().put("targetUserId", userId),
        ) { Unit }
    }

    suspend fun blockUser(userId: String) {
        request(
            "POST",
            "/api/auth/friends/block",
            JSONObject().put("targetUserId", userId),
        ) { Unit }
    }

    suspend fun searchUsers(query: String): List<ApiObject> =
        request("GET", "/api/auth/search?q=${pathSegment(query)}") { objects(it, "users") }

    suspend fun searchGifs(query: String): List<ApiObject> =
        request("GET", "/api/gifs?q=${pathSegment(query)}") { objects(it, "gifs") }

    suspend fun favoriteGifs(): Set<String> =
        request("GET", "/api/auth/favorite-gifs") { root ->
            val values = root.optJSONArray("favoriteGifs") ?: JSONArray()
            (0 until values.length()).mapNotNull { values.optString(it).takeIf(String::isNotBlank) }.toSet()
        }

    suspend fun setFavoriteGif(url: String, favorite: Boolean): Set<String> {
        require(url.isNotBlank())
        val response = request(
            if (favorite) "POST" else "DELETE",
            "/api/auth/favorite-gifs",
            JSONObject().put("url", url),
        ) { root ->
            val values = root.optJSONArray("favoriteGifs") ?: JSONArray()
            (0 until values.length()).mapNotNull { values.optString(it).takeIf(String::isNotBlank) }.toSet()
        }
        return response
    }

    suspend fun createGroup(name: String, memberIds: List<String>): ApiObject =
        request(
            "POST",
            "/api/groups/create",
            JSONObject().put("name", name).put("memberIds", JSONArray(memberIds)),
        ) { root -> ApiObject(root.getJSONObject("group").toString()) }

    suspend fun inviteGroupMembers(groupId: String, memberIds: List<String>) {
        request(
            "POST",
            "/api/groups/${pathSegment(groupId)}/invite",
            JSONObject().put("memberIds", JSONArray(memberIds)),
        ) { Unit }
    }

    suspend fun updateGroupSettings(
        groupId: String,
        name: String,
        description: String,
        allowMemberAdds: Boolean?,
        allowMemberEditInfo: Boolean?,
    ) {
        val body = JSONObject().put("name", name).put("description", description)
        allowMemberAdds?.let { body.put("allowMemberAdds", it) }
        allowMemberEditInfo?.let { body.put("allowMemberEditInfo", it) }
        request(
            "PATCH",
            "/api/groups/${pathSegment(groupId)}/settings",
            body,
        ) { Unit }
    }

    suspend fun kickGroupMember(groupId: String, userId: String) {
        request(
            "POST",
            "/api/groups/${pathSegment(groupId)}/kick",
            JSONObject().put("targetUserId", userId),
        ) { Unit }
    }

    suspend fun updateGroupRole(groupId: String, userId: String, role: String) {
        require(role in setOf("Owner", "Admin", "Member"))
        request(
            "PATCH",
            "/api/groups/${pathSegment(groupId)}/roles",
            JSONObject().put("targetUserId", userId).put("newRole", role),
        ) { Unit }
    }

    suspend fun setGroupNickname(groupId: String, userId: String, nickname: String) {
        request(
            "PATCH",
            "/api/groups/${pathSegment(groupId)}/nickname",
            JSONObject().put("targetUserId", userId).put("nickname", nickname),
        ) { Unit }
    }

    suspend fun leaveGroup(groupId: String) {
        request("POST", "/api/groups/${pathSegment(groupId)}/leave", JSONObject()) { Unit }
    }

    suspend fun sendFriendRequest(userId: String) {
        request("POST", "/api/auth/friends/request", JSONObject().put("userId", userId)) { Unit }
    }

    suspend fun respondToFriendRequest(userId: String, accept: Boolean) {
        val action = if (accept) "accept" else "decline"
        request("POST", "/api/auth/friends/$action", JSONObject().put("userId", userId)) { Unit }
    }

    suspend fun respondToMessageRequest(requestId: String, accept: Boolean) {
        request(
            "POST",
            "/api/auth/messages/request/action",
            JSONObject()
                .put("requestId", requestId)
                .put("action", if (accept) "accept" else "reject"),
        ) { Unit }
    }

    suspend fun sendMessageRequest(recipientUserId: String, encryptedContent: String) {
        request(
            "POST",
            "/api/auth/messages/request",
            JSONObject().put("recipientUserId", recipientUserId).put("content", encryptedContent),
        ) { Unit }
    }

    suspend fun bootstrap(): BootstrapSnapshot = request("GET", "/api/auth/bootstrap") { root ->
        BootstrapSnapshot(
            me = userProfile(root.getJSONObject("me")),
            onlineUsers = objects(root, "onlineUsers"),
            friends = objects(root, "friends"),
            conversations = objects(root, "conversations"),
            notifications = objects(root, "notifications"),
            groups = objects(root, "groups"),
            spaces = objects(root, "spaces"),
            pendingRequests = objects(root, "pendingRequests"),
            blockedUsers = objects(root, "blockedUsers"),
            messageRequests = objects(root, "messageRequests"),
            starredMessages = objects(root, "starredMessages"),
            activityUsers = objects(root, "activityUsers"),
            availableAssets = ApiObject(root.getJSONObject("availableAssets").toString())
        )
    }

    suspend fun noteActivity(): List<ApiObject> =
        request("GET", "/api/auth/notes/activity") { root ->
            val users = root.getJSONArray("users")
            (0 until users.length()).map { index -> ApiObject(users.getJSONObject(index).toString()) }
        }

    suspend fun reactToNote(userId: String, emoji: String, customEmoji: CustomSpaceEmojiSummary?) {
        require(emoji.isNotBlank() || customEmoji != null)
        val payload = JSONObject()
        if (emoji.isNotBlank()) payload.put("emoji", emoji)
        customEmoji?.let {
            payload.put(
                "customEmoji",
                JSONObject()
                    .put("name", it.name)
                    .put("url", it.url)
                    .put("animated", it.animated),
            )
        }
        request("POST", "/api/auth/user/${pathSegment(userId)}/note/react", payload) { Unit }
    }

    suspend fun spaces(): List<SpaceSummary> = request("GET", "/api/spaces/me") { root ->
        val spaces = root.getJSONArray("spaces")
        (0 until spaces.length()).map { index ->
            val item = spaces.getJSONObject(index)
            SpaceSummary(
                id = item.optString("_id").ifBlank { item.optString("id") },
                name = item.getString("name"),
                description = item.optNullableString("description"),
                icon = item.optNullableString("icon"),
                ownerId = item.optNullableString("ownerId"),
                raw = ApiObject(item.toString())
            )
        }
    }

    suspend fun exploreSpaces(query: String, category: String?): List<ApiObject> {
        val url = "$root/api/spaces/explore".toHttpUrl().newBuilder()
        if (query.isNotBlank()) url.addQueryParameter("q", query)
        if (!category.isNullOrBlank()) url.addQueryParameter("category", category)
        return request("GET", url.build().toString().removePrefix(root)) { objects(it, "spaces") }
    }

    suspend fun joinPublicSpace(spaceId: String) {
        request("POST", "/api/spaces/${pathSegment(spaceId)}/join-public", JSONObject()) { Unit }
    }

    suspend fun leaveSpace(spaceId: String) {
        request("POST", "/api/spaces/${pathSegment(spaceId)}/leave", JSONObject()) { Unit }
    }

    suspend fun createSpace(
        name: String,
        description: String? = null,
        isPublic: Boolean = false,
        scope: String? = null,
        category: String? = null,
        tags: List<String> = emptyList()
    ): SpaceSummary = request(
        "POST",
        "/api/spaces",
        JSONObject().put("name", name).putNullable("description", description)
            .put("isPublic", isPublic).putNullable("scope", scope)
            .putNullable("category", category).put("tags", JSONArray(tags))
    ) { root ->
        val item = root.getJSONObject("space")
        SpaceSummary(
            id = item.optString("_id").ifBlank { item.optString("id") },
            name = item.getString("name"),
            description = item.optNullableString("description"),
            icon = item.optNullableString("icon"),
            ownerId = item.optNullableString("ownerId"),
            raw = ApiObject(item.toString())
        )
    }

    suspend fun spaceDetails(spaceId: String): ApiObject =
        request("GET", "/api/spaces/${pathSegment(spaceId)}") { root ->
            ApiObject(root.getJSONObject("space").toString())
        }

    suspend fun updateSpaceSettings(spaceId: String, updates: SpaceSettingsUpdate): ApiObject {
        val payload = JSONObject()
        updates.name?.let { payload.put("name", it) }
        updates.description?.let { payload.put("description", it) }
        updates.isPublic?.let { payload.put("isPublic", it) }
        updates.verificationLevel?.let { payload.put("verificationLevel", it) }
        updates.defaultNotifications?.let { payload.put("defaultNotifications", it) }
        updates.explicitContentFilter?.let { payload.put("explicitContentFilter", it) }
        updates.widgetEnabled?.let { payload.put("widgetEnabled", it) }
        updates.widgetChannelId?.let { payload.put("widgetChannelId", it) }
        updates.shareHistoryWithNewMembers?.let { payload.put("shareHistoryWithNewMembers", it) }
        updates.welcomeChannelId?.let { payload.put("welcomeChannelId", it) }
        updates.welcomeMessageTemplate?.let { payload.put("welcomeMessageTemplate", it) }
        updates.autoRoleId?.let { payload.put("autoRoleId", it) }
        updates.systemChannelId?.let { payload.put("systemChannelId", it) }
        updates.rulesChannelId?.let { payload.put("rulesChannelId", it) }
        require(payload.length() > 0) { "Choose at least one Space setting to change." }
        return request("PATCH", "/api/spaces/${pathSegment(spaceId)}", payload) { root ->
            ApiObject(root.getJSONObject("space").toString())
        }
    }

    suspend fun deleteSpace(spaceId: String) {
        request("DELETE", "/api/spaces/${pathSegment(spaceId)}") { Unit }
    }

    suspend fun uploadSpaceAsset(
        spaceId: String,
        kind: String,
        name: String,
        associatedEmoji: String,
        file: TicketUploadPart,
    ): ApiObject {
        require(kind in setOf("emojis", "stickers", "icon", "banner"))
        val stream = file.openStream()
            ?: throw IOException("Could not read the selected asset file.")
        val fileBody = object : RequestBody() {
            override fun contentType(): MediaType? = file.contentType.toMediaTypeOrNull()
            override fun writeTo(sink: BufferedSink) {
                stream.use { input -> sink.writeAll(input.source()) }
            }
        }
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("kind", kind)
            .apply {
                if (kind == "emojis" || kind == "stickers") addFormDataPart("name", name)
                if (kind == "stickers") addFormDataPart("associatedEmoji", associatedEmoji)
            }
            .addFormDataPart("file", file.fileName, fileBody)
            .build()
        return multipartRequest("/api/spaces/${pathSegment(spaceId)}/assets/upload", body) {
            ApiObject(it.toString())
        }
    }

    suspend fun deleteSpaceAsset(spaceId: String, kind: String, assetId: String) {
        require(kind == "emojis" || kind == "stickers")
        request(
            "DELETE",
            "/api/spaces/${pathSegment(spaceId)}/assets/${pathSegment(kind)}/${pathSegment(assetId)}",
        ) { Unit }
    }

    suspend fun setSpaceMemberNickname(spaceId: String, userId: String, nickname: String) {
        require(nickname.length <= 32)
        request(
            "PATCH",
            "/api/spaces/${pathSegment(spaceId)}/members/${pathSegment(userId)}/nickname",
            JSONObject().put("nickname", nickname),
        ) { Unit }
    }

    suspend fun shareSpaceHistoryKeys(spaceId: String, targetUserId: String, packets: List<MessageKeyPacket>) {
        require(packets.size in 1..100)
        val values = JSONArray()
        packets.forEach { packet ->
            values.put(JSONObject().put("messageId", packet.messageId).put("wrappedKey", packet.wrappedKey))
        }
        request(
            "POST",
            "/api/spaces/${pathSegment(spaceId)}/history/share-keys",
            JSONObject().put("targetUserId", targetUserId).put("packets", values),
        ) { Unit }
    }

    suspend fun createSpaceChannel(spaceId: String, name: String, type: String, categoryId: String) {
        require(type in setOf("text", "voice", "announcement", "forum"))
        request(
            "POST",
            "/api/spaces/${pathSegment(spaceId)}/channels",
            JSONObject().put("name", name).put("type", type).put("categoryId", categoryId),
        ) { Unit }
    }

    suspend fun deleteSpaceChannel(spaceId: String, channelId: String) {
        request(
            "DELETE",
            "/api/spaces/${pathSegment(spaceId)}/channels/${pathSegment(channelId)}",
        ) { Unit }
    }

    suspend fun updateSpaceChannel(
        spaceId: String,
        channelId: String,
        name: String,
        topic: String,
        categoryId: String,
        forumTags: List<String>?,
        overwrites: List<ChannelPermissionOverwriteSummary>?,
    ) {
        val body = JSONObject()
            .put("name", name)
            .put("topic", topic)
            .put("categoryId", categoryId)
        forumTags?.let { body.put("forumTags", JSONArray(it.distinct().take(20))) }
        overwrites?.let { permissions ->
            val values = JSONArray()
            permissions.forEach { overwrite ->
                values.put(
                    JSONObject()
                        .put("roleId", overwrite.roleId)
                        .put("allow", overwrite.allow)
                        .put("deny", overwrite.deny),
                )
            }
            body.put("permissionOverwrites", values)
        }
        request(
            "PATCH",
            "/api/spaces/${pathSegment(spaceId)}/channels/${pathSegment(channelId)}",
            body,
        ) { Unit }
    }

    suspend fun createSpaceCategory(spaceId: String, name: String) {
        request(
            "POST",
            "/api/spaces/${pathSegment(spaceId)}/categories",
            JSONObject().put("name", name),
        ) { Unit }
    }

    suspend fun deleteSpaceCategory(spaceId: String, categoryId: String) {
        request(
            "DELETE",
            "/api/spaces/${pathSegment(spaceId)}/categories/${pathSegment(categoryId)}",
        ) { Unit }
    }

    suspend fun updateSpaceCategory(
        spaceId: String,
        categoryId: String,
        name: String,
        overwrites: List<ChannelPermissionOverwriteSummary>,
    ) {
        val permissions = JSONArray()
        overwrites.forEach { overwrite ->
            permissions.put(
                JSONObject()
                    .put("roleId", overwrite.roleId)
                    .put("allow", overwrite.allow)
                    .put("deny", overwrite.deny),
            )
        }
        request(
            "PATCH",
            "/api/spaces/${pathSegment(spaceId)}/categories/${pathSegment(categoryId)}",
            JSONObject().put("name", name).put("permissionOverwrites", permissions),
        ) { Unit }
    }

    suspend fun syncSpaceCategoryChannels(spaceId: String, categoryId: String) {
        request(
            "POST",
            "/api/spaces/${pathSegment(spaceId)}/categories/${pathSegment(categoryId)}/sync-channels",
            JSONObject(),
        ) { Unit }
    }

    suspend fun transferSpaceOwnership(spaceId: String, userId: String) {
        require(userId.isNotBlank())
        request(
            "POST",
            "/api/spaces/${pathSegment(spaceId)}/transfer-ownership",
            JSONObject().put("userId", userId),
        ) { Unit }
    }

    suspend fun createSpaceRole(spaceId: String, name: String, permissions: Int) {
        request(
            "POST",
            "/api/spaces/${pathSegment(spaceId)}/roles",
            JSONObject().put("name", name).put("permissions", permissions),
        ) { Unit }
    }

    suspend fun deleteSpaceRole(spaceId: String, roleId: String) {
        request(
            "DELETE",
            "/api/spaces/${pathSegment(spaceId)}/roles/${pathSegment(roleId)}",
        ) { Unit }
    }

    suspend fun updateSpaceRole(spaceId: String, roleId: String, name: String, permissions: Int) {
        request(
            "PATCH",
            "/api/spaces/${pathSegment(spaceId)}/roles/${pathSegment(roleId)}",
            JSONObject().put("name", name).put("permissions", permissions),
        ) { Unit }
    }

    suspend fun spaceBans(spaceId: String): List<ApiObject> =
        request("GET", "/api/spaces/${pathSegment(spaceId)}/bans") { objects(it, "bans") }

    suspend fun spaceAuditLogs(spaceId: String): List<ApiObject> =
        request("GET", "/api/spaces/${pathSegment(spaceId)}/audit-logs?limit=100") { objects(it, "logs") }

    suspend fun spaceInvites(spaceId: String): ApiObject =
        request("GET", "/api/spaces/${pathSegment(spaceId)}/invites") { ApiObject(it.toString()) }

    suspend fun deleteSpaceInvite(spaceId: String, code: String) {
        request(
            "DELETE",
            "/api/spaces/${pathSegment(spaceId)}/invites/${pathSegment(code)}",
        ) { Unit }
    }

    suspend fun createChannelInvite(spaceId: String, channelId: String): ApiObject =
        request(
            "POST",
            "/api/spaces/${pathSegment(spaceId)}/channels/${pathSegment(channelId)}/invites",
            JSONObject(),
        ) { ApiObject(it.getJSONObject("invite").toString()) }

    suspend fun deleteChannelInvite(spaceId: String, channelId: String, code: String) {
        request(
            "DELETE",
            "/api/spaces/${pathSegment(spaceId)}/channels/${pathSegment(channelId)}/invites/${pathSegment(code)}",
        ) { Unit }
    }

    suspend fun setInvitesPaused(spaceId: String, paused: Boolean) {
        request(
            "PATCH",
            "/api/spaces/${pathSegment(spaceId)}/invites/pause",
            JSONObject().put("paused", paused),
        ) { Unit }
    }

    suspend fun channelInvites(spaceId: String, channelId: String): List<ApiObject> =
        request(
            "GET",
            "/api/spaces/${pathSegment(spaceId)}/channels/${pathSegment(channelId)}/invites",
        ) { objects(it, "invites") }

    suspend fun channelWebhooks(spaceId: String, channelId: String): List<ApiObject> =
        request(
            "GET",
            "/api/spaces/${pathSegment(spaceId)}/channels/${pathSegment(channelId)}/webhooks",
        ) { objects(it, "webhooks") }

    suspend fun createSpaceWebhook(spaceId: String, channelId: String, name: String): ApiObject =
        request(
            "POST",
            "/api/spaces/${pathSegment(spaceId)}/channels/${pathSegment(channelId)}/webhooks",
            JSONObject().put("name", name),
        ) { ApiObject(it.getJSONObject("webhook").toString()) }

    suspend fun deleteSpaceWebhook(spaceId: String, webhookId: String) {
        request("DELETE", "/api/spaces/${pathSegment(spaceId)}/webhooks/${pathSegment(webhookId)}") { Unit }
    }

    suspend fun unbanSpaceMember(spaceId: String, userId: String) {
        request(
            "DELETE",
            "/api/spaces/${pathSegment(spaceId)}/bans/${pathSegment(userId)}",
        ) { Unit }
    }

    suspend fun channelThreads(spaceId: String, channelId: String, includeArchived: Boolean = false): List<ApiObject> =
        request(
            "GET",
            "/api/spaces/${pathSegment(spaceId)}/channels/${pathSegment(channelId)}/threads" +
                if (includeArchived) "?includeArchived=true" else "",
        ) { objects(it, "threads") }

    suspend fun updateThread(spaceId: String, threadId: String, archived: Boolean? = null, locked: Boolean? = null) {
        require(archived != null || locked != null)
        val body = JSONObject()
        archived?.let { body.put("archived", it) }
        locked?.let { body.put("locked", it) }
        request(
            "PATCH",
            "/api/spaces/${pathSegment(spaceId)}/threads/${pathSegment(threadId)}",
            body,
        ) { Unit }
    }

    suspend fun deleteThread(spaceId: String, threadId: String) {
        request(
            "DELETE",
            "/api/spaces/${pathSegment(spaceId)}/threads/${pathSegment(threadId)}",
        ) { Unit }
    }

    suspend fun createThread(spaceId: String, channelId: String, title: String, starterMessageId: String): ApiObject =
        request(
            "POST",
            "/api/spaces/${pathSegment(spaceId)}/channels/${pathSegment(channelId)}/threads",
            JSONObject().put("title", title).put("starterMessageId", starterMessageId),
        ) { root -> ApiObject(root.getJSONObject("thread").toString()) }

    suspend fun createForumPost(spaceId: String, channelId: String, title: String, tags: List<String>): ApiObject =
        request(
            "POST",
            "/api/spaces/${pathSegment(spaceId)}/channels/${pathSegment(channelId)}/threads",
            JSONObject().put("title", title).put("tags", JSONArray(tags.distinct().take(5))),
        ) { root -> ApiObject(root.getJSONObject("thread").toString()) }

    suspend fun spaceEvents(spaceId: String): List<ApiObject> =
        request("GET", "/api/spaces/${pathSegment(spaceId)}/events") { objects(it, "events") }

    suspend fun createSpaceEvent(
        spaceId: String,
        name: String,
        description: String,
        location: String,
        startsAt: String,
        endsAt: String?,
    ): ApiObject = request(
        "POST",
        "/api/spaces/${pathSegment(spaceId)}/events",
        JSONObject()
            .put("name", name)
            .put("description", description)
            .put("location", location)
            .put("scheduledStartAt", startsAt)
            .apply { if (endsAt != null) put("scheduledEndAt", endsAt) },
    ) { root -> ApiObject(root.getJSONObject("event").toString()) }

    suspend fun updateSpaceEvent(
        spaceId: String,
        eventId: String,
        name: String,
        description: String,
        location: String,
        startsAt: String,
        endsAt: String?,
    ) {
        request(
            "PATCH",
            "/api/spaces/${pathSegment(spaceId)}/events/${pathSegment(eventId)}",
            JSONObject()
                .put("name", name)
                .put("description", description)
                .put("location", location)
                .put("scheduledStartAt", startsAt)
                .put("scheduledEndAt", endsAt ?: JSONObject.NULL),
        ) { Unit }
    }

    suspend fun respondToSpaceEvent(spaceId: String, eventId: String, interested: Boolean): Set<String> =
        request(
            "POST",
            "/api/spaces/${pathSegment(spaceId)}/events/${pathSegment(eventId)}/rsvp",
            JSONObject().put("interested", interested),
        ) { root ->
            val ids = root.getJSONArray("interestedUserIds")
            (0 until ids.length()).mapNotNull { ids.optString(it).takeIf(String::isNotBlank) }.toSet()
        }

    suspend fun deleteSpaceEvent(spaceId: String, eventId: String) {
        request("DELETE", "/api/spaces/${pathSegment(spaceId)}/events/${pathSegment(eventId)}") { Unit }
    }

    suspend fun kickSpaceMember(spaceId: String, userId: String) {
        request("POST", "/api/spaces/${pathSegment(spaceId)}/members/${pathSegment(userId)}/kick", JSONObject()) { Unit }
    }

    suspend fun banSpaceMember(spaceId: String, userId: String, reason: String) {
        request(
            "POST",
            "/api/spaces/${pathSegment(spaceId)}/members/${pathSegment(userId)}/ban",
            JSONObject().put("reason", reason.take(500)),
        ) { Unit }
    }

    suspend fun setSpaceMemberTimeout(spaceId: String, userId: String, durationMinutes: Int) {
        require(durationMinutes in 0..40320)
        request(
            "PATCH",
            "/api/spaces/${pathSegment(spaceId)}/members/${pathSegment(userId)}/timeout",
            JSONObject().put("durationMinutes", durationMinutes),
        ) { Unit }
    }

    suspend fun setSpaceMemberRoles(spaceId: String, userId: String, roleIds: List<String>) {
        request(
            "PUT",
            "/api/spaces/${pathSegment(spaceId)}/members/${pathSegment(userId)}/roles",
            JSONObject().put("roleIds", JSONArray(roleIds.distinct().filter { it != "everyone" })),
        ) { Unit }
    }

    suspend fun saveMessage(messageId: String, kind: String, roomLabel: String) {
        require(kind == "pin" || kind == "star")
        request(
            "POST",
            "/api/pins/private",
            JSONObject()
                .put("messageId", messageId)
                .put("kind", kind)
                .put("preview", "Encrypted message")
                .put("roomLabel", roomLabel.take(160)),
        ) { Unit }
    }

    suspend fun savedMessages(): List<ApiObject> =
        request("GET", "/api/pins/private") { objects(it, "items") }

    suspend fun channelPins(roomId: String): Set<String> {
        val url = "$root/api/pins/channel".toHttpUrl().newBuilder()
            .addQueryParameter("roomId", roomId)
            .build()
        return request("GET", url.toString().removePrefix(root)) { response ->
            objects(response, "pins").mapNotNull { item ->
                item.toJsonObject().optString("messageId").takeIf(String::isNotBlank)
            }.toSet()
        }
    }

    suspend fun pinChannelMessage(messageId: String, roomLabel: String) {
        request(
            "POST",
            "/api/pins/channel",
            JSONObject().put("messageId", messageId).put("roomLabel", roomLabel.take(160)),
        ) { Unit }
    }

    suspend fun unpinChannelMessage(messageId: String) {
        request("DELETE", "/api/pins/channel/${pathSegment(messageId)}") { Unit }
    }

    suspend fun removeSavedMessage(messageId: String, kind: String) {
        require(kind == "pin" || kind == "star")
        request(
            "DELETE",
            "/api/pins/private/${pathSegment(messageId)}?kind=$kind",
        ) { Unit }
    }

    suspend fun voiceRooms(spaceId: String): List<ApiObject> =
        request("GET", "/api/calls/spaces/${pathSegment(spaceId)}/voice") { root ->
            val rooms = root.getJSONArray("rooms")
            (0 until rooms.length()).map { index ->
                ApiObject(rooms.getJSONObject(index).toString())
            }
        }

    suspend fun joinSpace(inviteCode: String): ApiObject =
        request("POST", "/api/spaces/join/${pathSegment(inviteCode)}", JSONObject()) { root ->
            ApiObject(root.getJSONObject("space").toString())
        }

    suspend fun createSpaceInvite(spaceId: String): String =
        request("POST", "/api/spaces/${pathSegment(spaceId)}/invites", JSONObject()) { root ->
            root.optString("code").ifBlank {
                root.optJSONObject("invite")?.optString("code")
                    ?: throw SpaceApiException.InvalidResponse("invite code was missing")
            }
        }

    suspend fun messages(roomId: String, before: String? = null, limit: Int = 100, around: String? = null): List<ChatMessage> {
        require(limit in 1..100)
        val url = "$root/api/messages/${pathSegment(roomId)}".toHttpUrl().newBuilder()
            .addQueryParameter("limit", limit.toString())
        before?.let { url.addQueryParameter("before", it) }
        around?.let { url.addQueryParameter("around", it) }
        return request("GET", url.build().toString().removePrefix(root)) { response ->
            val messages = response.getJSONArray("messages")
            (0 until messages.length()).map { index -> chatMessage(messages.getJSONObject(index), roomId) }
        }
    }

    suspend fun translateMessage(text: String, targetLang: String): MessageTranslation =
        request(
            "POST",
            "/api/messages/translate",
            JSONObject().put("text", text).put("targetLang", targetLang),
        ) { response ->
            MessageTranslation(
                translatedText = response.getString("translatedText"),
                detectedSourceLanguage = response.optString("detectedSourceLanguage").takeIf(String::isNotBlank),
            )
        }

    suspend fun sendMessage(
        roomId: String,
        encryptedContent: String,
        clientMessageId: String? = null,
        replyTo: String? = null
    ): ChatMessage = request(
        "POST",
        "/api/messages",
        JSONObject().put("roomId", roomId).put("content", encryptedContent)
            .putNullable("clientMsgId", clientMessageId).putNullable("replyTo", replyTo)
    ) { response ->
        val message = response.optJSONObject("message") ?: response
        chatMessage(message, roomId)
    }

    suspend fun toggleReaction(messageId: String, emoji: String): List<ApiObject> =
        request("POST", "/api/messages/${pathSegment(messageId)}/react", JSONObject().put("emoji", emoji)) { root ->
            val reactions = root.getJSONArray("reactions")
            (0 until reactions.length()).map { ApiObject(reactions.getJSONObject(it).toString()) }
        }

    suspend fun editMessage(messageId: String, encryptedContent: String) {
        request(
            "PUT",
            "/api/messages/${pathSegment(messageId)}",
            JSONObject().put("content", encryptedContent)
        ) { Unit }
    }

    suspend fun deleteMessage(messageId: String) {
        request("DELETE", "/api/messages/${pathSegment(messageId)}") { Unit }
    }

    /** Backend contract: JSON POST with Base64 `file` and optional validated `ext`, maximum 100 MiB. */
    suspend fun upload(bytes: ByteArray, extension: String): UploadedFile {
        require(bytes.size <= MAX_UPLOAD_BYTES) { "Upload exceeds the server's 100 MiB limit" }
        val safeExtension = extension.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }
            .take(8).ifBlank { "bin" }
        val body = JSONObject()
            .put("file", Base64.encodeToString(bytes, Base64.NO_WRAP))
            .put("ext", safeExtension)
        return request("POST", "/api/upload", body) { root -> UploadedFile(root.getString("url")) }
    }

    suspend fun keyBackup(): EncryptedKeyBackup = request("GET", "/api/auth/keys/backup") { root ->
        EncryptedKeyBackup(
            publicKey = root.optNullableString("publicKey"),
            encryptedPrivateKey = root.optNullableString("encryptedPrivateKey"),
            keySalt = root.optNullableString("keySalt"),
            recoveryEncryptedPrivateKey = root.optNullableString("recoveryEncryptedPrivateKey"),
            recoveryKeySalt = root.optNullableString("recoveryKeySalt")
        )
    }

    suspend fun saveKeyBackup(publicKey: String?, encryptedPrivateKey: String, keySalt: String) {
        request("POST", "/api/auth/keys/backup",
            JSONObject().putNullable("publicKey", publicKey)
                .put("encryptedPrivateKey", encryptedPrivateKey).put("keySalt", keySalt)
        ) { Unit }
    }

    suspend fun iceServers(): List<ApiObject> =
        request("GET", "/api/calls/ice") { root ->
            val servers = root.getJSONArray("iceServers")
            (0 until servers.length()).map { index ->
                ApiObject(servers.getJSONObject(index).toString())
            }
        }

    suspend fun notifications(): List<ApiObject> =
        request("GET", "/api/notifications") { root ->
            val notifications = root.getJSONArray("notifications")
            (0 until notifications.length()).map { index ->
                ApiObject(notifications.getJSONObject(index).toString())
            }
        }

    suspend fun registerPushToken(token: String) {
        request(
            "POST",
            "/api/notifications/devices",
            JSONObject().put("token", token),
        ) { Unit }
    }

    suspend fun unregisterPushToken(token: String) {
        request(
            "DELETE",
            "/api/notifications/devices",
            JSONObject().put("token", token),
        ) { Unit }
    }

    suspend fun markNotificationRead(notificationId: String?) {
        val path = if (notificationId.isNullOrBlank()) {
            "/api/notifications/read-all"
        } else {
            "/api/notifications/${pathSegment(notificationId)}/read"
        }
        request("PATCH", path, JSONObject()) { Unit }
    }

    private suspend fun authenticate(path: String, payload: JSONObject): AuthenticationResult =
        request("POST", path, payload, authenticated = false) { root ->
            val user = userProfile(root.getJSONObject("user"))
            val accessToken = root.getString("token")
            val refreshToken = root.getString("refreshToken")
            credentials.saveSession(user.userId, accessToken, refreshToken)
            AuthenticationResult(user)
        }

    private suspend fun <T> request(
        method: String,
        path: String,
        body: JSONObject? = null,
        authenticated: Boolean = true,
        decode: (JSONObject) -> T
    ): T = withContext(Dispatchers.IO) {
        val requestBody = body?.toString()?.toRequestBody(jsonMediaType)
        val builder = Request.Builder().url("$root$path")
        when (method) {
            "GET" -> builder.get()
            "POST" -> builder.post(requestBody ?: "{}".toRequestBody(jsonMediaType))
            "PUT" -> builder.put(requestBody ?: "{}".toRequestBody(jsonMediaType))
            "PATCH" -> builder.patch(requestBody ?: "{}".toRequestBody(jsonMediaType))
            "DELETE" -> if (requestBody == null) builder.delete() else builder.delete(requestBody)
            else -> throw IllegalArgumentException("Unsupported HTTP method")
        }
        if (!authenticated) builder.tag(PublicRequest::class.java, PublicRequest())
        try {
            client.newCall(builder.build()).execute().use { response -> decodeResponse(response, decode) }
        } catch (error: SpaceApiException) {
            throw error
        } catch (error: IOException) {
            throw SpaceApiException.Transport(error.message ?: "connection unavailable", error)
        } catch (error: Exception) {
            throw SpaceApiException.InvalidResponse(error.message ?: "response could not be decoded", error)
        }
    }

    private suspend fun <T> multipartRequest(
        path: String,
        body: MultipartBody,
        decode: (JSONObject) -> T,
    ): T = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$root$path").post(body).build()
        try {
            client.newCall(request).execute().use { response -> decodeResponse(response, decode) }
        } catch (error: SpaceApiException) {
            throw error
        } catch (error: IOException) {
            throw SpaceApiException.Transport(error.message ?: "connection unavailable", error)
        } catch (error: Exception) {
            throw SpaceApiException.InvalidResponse(error.message ?: "response could not be decoded", error)
        }
    }

    private fun ticketMultipart(fields: Map<String, String>, attachments: List<TicketUploadPart>): MultipartBody {
        val builder = MultipartBody.Builder().setType(MultipartBody.FORM)
        fields.forEach { (name, value) -> builder.addFormDataPart(name, value) }
        attachments.forEach { part ->
            val safeName = part.fileName
                .replace(Regex("[\\\\/\\r\\n\"]"), "_")
                .take(150)
                .ifBlank { "attachment" }
            val mediaType = part.contentType.toMediaTypeOrNull() ?: "application/octet-stream".toMediaType()
            val body = object : RequestBody() {
                override fun contentType(): MediaType? = mediaType
                override fun contentLength(): Long = -1
                override fun writeTo(sink: BufferedSink) {
                    val stream = part.openStream() ?: throw IOException("Could not read $safeName")
                    stream.source().use { source -> sink.writeAll(source) }
                }
            }
            builder.addFormDataPart("media", safeName, body)
        }
        return builder.build()
    }

    private fun supportTicket(ticket: JSONObject): SupportTicket {
        val noteArray = ticket.optJSONArray("notes") ?: JSONArray()
        val mediaArray = ticket.optJSONArray("mediaUrls") ?: JSONArray()
        return SupportTicket(
            id = ticket.optString("_id").ifBlank { ticket.optString("id") },
            subject = ticket.optString("subject"),
            description = ticket.optString("description"),
            type = ticket.optString("type"),
            category = ticket.optString("category"),
            priority = ticket.optString("priority"),
            status = ticket.optString("status"),
            claimedBy = ticket.optString("claimedBy").takeIf(String::isNotBlank),
            mediaUrls = (0 until mediaArray.length()).mapNotNull { mediaArray.optString(it).takeIf(String::isNotBlank) },
            notes = (0 until noteArray.length()).mapNotNull { index ->
                noteArray.optJSONObject(index)?.let { note ->
                    val noteMedia = note.optJSONArray("mediaUrls") ?: JSONArray()
                    SupportTicketNote(
                        type = note.optString("type"),
                        content = note.optString("content"),
                        author = note.optString("author"),
                        timestamp = note.optString("timestamp"),
                        mediaUrls = (0 until noteMedia.length()).mapNotNull { noteMedia.optString(it).takeIf(String::isNotBlank) },
                    )
                }
            },
            createdAt = ticket.optString("createdAt"),
            updatedAt = ticket.optString("updatedAt"),
            inTrash = ticket.optBoolean("inTrash"),
        )
    }

    private fun <T> decodeResponse(response: Response, decode: (JSONObject) -> T): T {
        val raw = response.body?.string().orEmpty()
        val parsed = try {
            JSONObject(raw)
        } catch (error: Exception) {
            if (!response.isSuccessful) {
                throw SpaceApiException.Http(response.code, "Request failed", raw)
            }
            throw SpaceApiException.InvalidResponse("expected a JSON object", error)
        }
        if (!response.isSuccessful) {
            throw SpaceApiException.Http(
                response.code,
                parsed.optString("message").ifBlank { "Request failed" },
                raw
            )
        }
        if (parsed.has("ok") && !parsed.optBoolean("ok")) {
            throw SpaceApiException.Rejected(parsed.optString("message").ifBlank { "Request was rejected" })
        }
        return try {
            decode(parsed)
        } catch (error: SpaceApiException) {
            throw error
        } catch (error: Exception) {
            throw SpaceApiException.InvalidResponse(error.message ?: "required fields are missing", error)
        }
    }

    private fun userProfile(user: JSONObject) = UserProfile(
        userId = user.getString("userId"),
        username = user.getString("username"),
        email = user.optNullableString("email"),
        displayName = user.optNullableString("displayName"),
        avatar = user.optNullableString("avatar"),
        publicKey = user.optNullableString("publicKey"),
        encryptedPrivateKey = user.optNullableString("encryptedPrivateKey"),
        keySalt = user.optNullableString("keySalt"),
        hasCompletedOnboarding = if (user.has("hasCompletedOnboarding")) user.optBoolean("hasCompletedOnboarding") else null,
        bio = user.optNullableString("bio"),
        banner = user.optNullableString("banner"),
        status = user.optString("status").ifBlank { "active" },
        customActivity = user.optNullableString("customActivity"),
        pronouns = user.optNullableString("pronouns"),
        themeGradientColor1 = user.optJSONObject("themeGradient")?.optNullableString("color1"),
        themeGradientColor2 = user.optJSONObject("themeGradient")?.optNullableString("color2"),
        themeGradientAngle = user.optJSONObject("themeGradient")?.optInt("angle", 135) ?: 135,
        noteText = user.optJSONObject("note")?.optNullableString("text"),
        noteEmoji = user.optJSONObject("note")?.optNullableString("emoji"),
        noteGif = user.optJSONObject("note")?.optNullableString("gif"),
        noteExpiresAt = user.optJSONObject("note")?.optNullableString("expiresAt"),
        noteDuration = user.optJSONObject("note")?.optNullableString("duration"),
        noteCustomDurationMinutes = user.optJSONObject("note")
            ?.takeIf { it.has("customDurationMinutes") && !it.isNull("customDurationMinutes") }
            ?.optInt("customDurationMinutes"),
        noteCustomEmojiName = user.optJSONObject("note")?.optJSONObject("customEmoji")?.optNullableString("name"),
        noteCustomEmojiUrl = user.optJSONObject("note")?.optJSONObject("customEmoji")?.optNullableString("url"),
        noteCustomEmojiJson = user.optJSONObject("note")?.optJSONObject("customEmoji")?.toString(),
        noteSongName = user.optJSONObject("note")?.optJSONObject("song")?.optNullableString("name"),
        noteSongArtists = user.optJSONObject("note")?.optJSONObject("song")?.optJSONArray("artists")?.let { artists ->
            (0 until artists.length()).mapNotNull { artists.optJSONObject(it)?.optNullableString("name") }
                .filter(String::isNotBlank)
                .joinToString(", ")
                .takeIf(String::isNotBlank)
        },
        friendNicknames = user.optJSONArray("nicknames")?.let { values ->
            (0 until values.length()).mapNotNull { index ->
                val nickname = values.optJSONObject(index) ?: return@mapNotNull null
                val userId = nickname.optString("userId")
                val name = nickname.optString("nickname")
                if (userId.isBlank() || name.isBlank()) null else userId to name
            }.toMap()
        }.orEmpty(),
    )

    private fun chatMessage(message: JSONObject, fallbackRoomId: String) = ChatMessage(
        id = message.optNullableString("id") ?: message.optNullableString("_id"),
        roomId = message.optString("roomId", fallbackRoomId),
        senderId = message.optNullableString("senderId"),
        senderName = message.optNullableString("senderName"),
        content = message.getString("content"),
        timestamp = message.optNullableString("timestamp") ?: message.optNullableString("createdAt"),
        replyTo = message.optNullableString("replyTo"),
        reactions = message.optJSONArray("reactions")?.let { reactions ->
            (0 until reactions.length()).map { index ->
                ApiObject(reactions.getJSONObject(index).toString())
            }
        },
        raw = ApiObject(message.toString())
    )

    private fun objects(root: JSONObject, key: String): List<ApiObject> {
        val values = root.getJSONArray(key)
        return (0 until values.length()).map { index ->
            val value = values.getJSONObject(index)
            ApiObject(value.toString())
        }
    }

    private fun pathSegment(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun JSONObject.putNullable(name: String, value: String?): JSONObject =
        apply { if (value != null) put(name, value) }

    private fun JSONObject.optNullableString(name: String): String? =
        if (!has(name) || isNull(name)) null else optString(name)

    private inner class TokenAuthenticator : Authenticator {
        override fun authenticate(route: Route?, response: Response): Request? {
            if (response.request.tag(PublicRequest::class.java) != null) return null
            if (responseCount(response) >= 2) return null
            synchronized(refreshLock) {
                val accountId = credentials.activeAccountId() ?: return null
                val refreshToken = credentials.refreshToken(accountId) ?: run {
                    credentials.logout(accountId)
                    return null
                }
                val tokenUsed = response.request.header("Authorization")
                    ?.removePrefix("Bearer ")
                val currentAccess = credentials.accessToken()
                if (!currentAccess.isNullOrBlank() && tokenUsed != currentAccess) {
                    return response.request.newBuilder()
                        .header("Authorization", "Bearer $currentAccess")
                        .build()
                }
                val refreshBody = JSONObject().put("refreshToken", refreshToken)
                    .toString().toRequestBody(jsonMediaType)
                val refreshRequest = Request.Builder()
                    .url("$root/api/auth/refresh")
                    .post(refreshBody)
                    .build()
                val refreshed = try {
                    refreshClient.newCall(refreshRequest).execute().use { result ->
                        val raw = result.body?.string().orEmpty()
                        val json = try {
                            JSONObject(raw)
                        } catch (error: Exception) {
                            if (result.isSuccessful) throw IOException("Refresh response was not JSON", error)
                            JSONObject()
                        }
                        if (!result.isSuccessful || !json.optBoolean("ok")) {
                            if (result.code == 401 || result.code == 403) {
                                credentials.logout(accountId)
                                return null
                            }
                            throw IOException("Refresh endpoint returned HTTP ${result.code}")
                        }
                        if (!json.has("token") || !json.has("refreshToken")) {
                            throw IOException("Refresh response is missing token fields")
                        }
                        val newAccess = json.getString("token")
                        val newRefresh = json.getString("refreshToken")
                        try {
                            credentials.saveSession(accountId, newAccess, newRefresh)
                            onTokenRefreshed?.invoke()
                        } catch (error: Exception) {
                            throw IOException("Refreshed credentials could not be stored", error)
                        }
                        newAccess
                    }
                } catch (error: IOException) {
                    throw IOException("Token refresh request failed", error)
                } catch (error: Exception) {
                    throw IOException("Token refresh response could not be processed", error)
                }
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $refreshed")
                    .build()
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

    private companion object {
        const val MAX_UPLOAD_BYTES = 100L * 1024L * 1024L
    }

    private class PublicRequest
}
