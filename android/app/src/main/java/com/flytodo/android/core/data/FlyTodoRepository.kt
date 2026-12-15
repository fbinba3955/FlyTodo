package com.flytodo.android.core.data

import android.content.Context
import com.flytodo.android.core.database.CachedBookEntity
import com.flytodo.android.core.database.CachedEventEntity
import com.flytodo.android.core.database.CachedTodoEntity
import com.flytodo.android.core.database.DraftEventEntity
import com.flytodo.android.core.database.FlyTodoDatabase
import com.flytodo.android.core.database.SecureTokenStore
import com.flytodo.android.core.database.UserPreferencesStore
import com.flytodo.android.core.media.SandboxFileManager
import com.flytodo.android.core.model.ApiErrorResponse
import com.flytodo.android.core.model.AuthTokenResponse
import com.flytodo.android.core.model.DraftAttachment
import com.flytodo.android.core.model.DraftEvent
import com.flytodo.android.core.model.DraftStatus
import com.flytodo.android.core.model.EventAnalyzeRequest
import com.flytodo.android.core.model.EventBookCreateRequest
import com.flytodo.android.core.model.EventBookDetailResponse
import com.flytodo.android.core.model.EventBookItem
import com.flytodo.android.core.model.EventBookUpdateRequest
import com.flytodo.android.core.model.EventItem
import com.flytodo.android.core.model.EventListResponse
import com.flytodo.android.core.model.EventUpdateRequest
import com.flytodo.android.core.model.LlmProviderOption
import com.flytodo.android.core.model.LoginRequest
import com.flytodo.android.core.model.RegisterRequest
import com.flytodo.android.core.model.ReminderSettings
import com.flytodo.android.core.model.ReorderImagesRequest
import com.flytodo.android.core.model.ServerProfile
import com.flytodo.android.core.model.SessionItem
import com.flytodo.android.core.model.SseEvent
import com.flytodo.android.core.model.SystemInfoResponse
import com.flytodo.android.core.model.TagCreateRequest
import com.flytodo.android.core.model.TagItem
import com.flytodo.android.core.model.TagUpdateRequest
import com.flytodo.android.core.model.TodoCreateRequest
import com.flytodo.android.core.model.TodoItem
import com.flytodo.android.core.model.TodoListResponse
import com.flytodo.android.core.model.TodoUpdateRequest
import com.flytodo.android.core.model.UpdateProfileRequest
import com.flytodo.android.core.model.UserProfile
import com.flytodo.android.core.network.ActiveServerProvider
import com.flytodo.android.core.network.FlyTodoApi
import com.flytodo.android.core.network.ServerUrlNormalizer
import com.flytodo.android.core.network.SseEventClient
import com.flytodo.android.core.util.DeviceInfoProvider
import com.flytodo.android.feature.composer.DraftUploadWorker
import com.flytodo.android.feature.todos.reminder.TodoReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import retrofit2.HttpException
import java.io.File
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import javax.net.ssl.SSLException

data class ServerProbeResult(
    val resolvedUrl: String,
    val info: SystemInfoResponse,
    val latencyMs: Long,
)

class FlyTodoRepository(
    private val context: Context,
    private val api: FlyTodoApi,
    private val db: FlyTodoDatabase,
    private val prefs: UserPreferencesStore,
    private val tokenStore: SecureTokenStore,
    private val sandboxFiles: SandboxFileManager,
    private val reminderScheduler: TodoReminderScheduler,
    private val sseClient: SseEventClient,
    private val json: Json,
) : ActiveServerProvider {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _activeProfile = MutableStateFlow<ServerProfile?>(null)
    val activeProfileState: StateFlow<ServerProfile?> = _activeProfile.asStateFlow()

    private val _eventChanges = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val eventChanges: SharedFlow<String> = _eventChanges.asSharedFlow()

    private val _todoChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    val todoChanges: SharedFlow<Unit> = _todoChanges.asSharedFlow()

    private val _bookChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    val bookChanges: SharedFlow<Unit> = _bookChanges.asSharedFlow()

    init {
        scope.launch {
            prefs.activeProfile.collect { profile ->
                _activeProfile.value = profile
            }
        }
        scope.launch {
            sseClient.events.collect { event ->
                handleSseEvent(event)
            }
        }
        sseClient.setOnConnectedCallback {
            scope.launch { reconcilePendingAiEvents() }
        }
    }

    override fun currentBaseUrl(): String? = _activeProfile.value?.baseUrl
    override fun currentProfileId(): String? = _activeProfile.value?.profileId
    override fun currentToken(): String? {
        val profile = _activeProfile.value ?: return null
        return tokenStore.getToken(profile.tokenRefKey)
    }

    fun resolveMediaUrl(relativeOrAbsolute: String?): String {
        val base = currentBaseUrl().orEmpty()
        return ServerUrlNormalizer.resolveMediaUrl(base, relativeOrAbsolute)
    }

    fun resolveBookCoverUrl(book: EventBookItem?): String {
        if (book == null) return ""
        val base = currentBaseUrl().orEmpty()
        return ServerUrlNormalizer.resolveBookCoverUrl(
            baseUrl = base,
            coverThumbUrl = book.coverThumbUrl,
            coverUrl = book.coverUrl,
            updatedAt = book.updatedAt,
        )
    }

    // -------------------- Server Probe & Profile Management --------------------

    suspend fun probeServer(rawInput: String, allowHttpFallback: Boolean = false): Result<ServerProbeResult> {
        val candidates = ServerUrlNormalizer.buildCandidates(rawInput).getOrElse {
            return Result.failure(it)
        }

        val firstAttempt = probeSingleUrl(candidates.primaryUrl)
        if (firstAttempt.isSuccess) return firstAttempt

        val fallback = candidates.fallbackUrl
        if (fallback != null && (!candidates.requiresHttpConfirmation || allowHttpFallback)) {
            val secondAttempt = probeSingleUrl(fallback)
            if (secondAttempt.isSuccess) return secondAttempt
        }

        val err = firstAttempt.exceptionOrNull()
        val hint = if (candidates.requiresHttpConfirmation && !allowHttpFallback && fallback != null) {
            "HTTPS 连接失败（${classifyNetworkError(err)}），可勾选允许 HTTP 后重试"
        } else {
            classifyNetworkError(err)
        }
        return Result.failure(IllegalStateException(hint, err))
    }

    private suspend fun probeSingleUrl(baseUrl: String): Result<ServerProbeResult> {
        val startMs = System.currentTimeMillis()
        return runCatching {
            val info = api.probeSystemInfo("$baseUrl/api/v1/system/info")
            if (!info.appName.equals("FlyTodo", ignoreCase = true)) {
                error("该地址响应的服务不是 FlyTodo（app_name=${info.appName}）")
            }
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            ServerProbeResult(resolvedUrl = baseUrl, info = info, latencyMs = latency)
        }
    }

    suspend fun saveOrSelectServerProfile(
        alias: String,
        probeResult: ServerProbeResult,
    ): ServerProfile {
        val existingList = prefs.profiles.first()
        val matched = existingList.firstOrNull {
            it.baseUrl.equals(probeResult.resolvedUrl, ignoreCase = true)
        }
        val profile = if (matched != null) {
            matched.copy(
                alias = alias.ifBlank { matched.alias },
                serverCapabilities = probeResult.info,
                lastConnectedAtMs = System.currentTimeMillis(),
            )
        } else {
            val newId = UUID.randomUUID().toString()
            ServerProfile(
                profileId = newId,
                alias = alias.ifBlank {
                    ServerUrlNormalizer.buildCandidates(probeResult.resolvedUrl).getOrNull()?.hostDisplay
                        ?: probeResult.resolvedUrl
                },
                baseUrl = probeResult.resolvedUrl,
                allowInsecureHttp = probeResult.resolvedUrl.startsWith("http://"),
                tokenRefKey = "tok_$newId",
                serverCapabilities = probeResult.info,
                lastConnectedAtMs = System.currentTimeMillis(),
            )
        }
        switchActiveProfile(profile)
        return profile
    }

    suspend fun switchActiveProfile(target: ServerProfile) {
        val oldProfileId = _activeProfile.value?.profileId
        if (oldProfileId != null && oldProfileId != target.profileId) {
            sseClient.disconnect()
            reminderScheduler.cancelAllForProfile(oldProfileId)
        }
        _activeProfile.value = target
        prefs.upsertProfile(target, setActive = true)
        if (target.isLoggedIn && !tokenStore.getToken(target.tokenRefKey).isNullOrBlank()) {
            sseClient.reconnectNow()
            scope.launch {
                runCatching { syncTodosIncrementalAndReminders() }
                DraftUploadWorker.enqueue(context)
            }
        }
    }

    suspend fun removeProfile(profileId: String) {
        val profiles = prefs.profiles.first()
        val target = profiles.firstOrNull { it.profileId == profileId }
        if (target != null) {
            tokenStore.removeToken(target.tokenRefKey)
            reminderScheduler.cancelAllForProfile(profileId)
            db.bookDao().clearProfile(profileId)
            db.eventDao().clearProfile(profileId)
            db.todoDao().clearProfile(profileId)
            prefs.setTodoSyncCursor(profileId, null)
        }
        if (_activeProfile.value?.profileId == profileId) {
            sseClient.disconnect()
        }
        prefs.removeProfile(profileId)
    }

    suspend fun refreshSystemInfoForActiveProfile(): Result<SystemInfoResponse> = runCatching {
        val info = api.getSystemInfo()
        val current = _activeProfile.value
        if (current != null) {
            val updated = current.copy(serverCapabilities = info)
            _activeProfile.value = updated
            prefs.upsertProfile(updated, setActive = true)
        }
        info
    }

    // -------------------- Auth & Sessions --------------------

    suspend fun login(username: String, password: String): Result<AuthTokenResponse> = runCatching {
        val resp = api.login(
            LoginRequest(
                username = username.trim(),
                password = password,
                deviceType = DeviceInfoProvider.DEVICE_TYPE,
                deviceName = DeviceInfoProvider.readableDeviceName(),
            )
        )
        applyAuthSuccess(resp)
        resp
    }.mapError()

    suspend fun register(
        username: String,
        displayName: String,
        password: String,
        inviteCode: String,
    ): Result<AuthTokenResponse> = runCatching {
        val resp = api.register(
            RegisterRequest(
                username = username.trim(),
                displayName = displayName.trim(),
                password = password,
                inviteCode = inviteCode.trim(),
                timezone = DeviceInfoProvider.defaultTimezone(),
                deviceType = DeviceInfoProvider.DEVICE_TYPE,
                deviceName = DeviceInfoProvider.readableDeviceName(),
            )
        )
        applyAuthSuccess(resp)
        resp
    }.mapError()

    private suspend fun applyAuthSuccess(resp: AuthTokenResponse) {
        val current = _activeProfile.value ?: error("请先连接服务器")
        tokenStore.saveToken(current.tokenRefKey, resp.token)
        val updated = current.copy(
            userId = resp.user.id,
            username = resp.user.username,
            displayName = resp.user.displayName,
            timezone = resp.user.timezone,
            role = resp.user.role,
            defaultBookId = resp.user.defaultBookId,
            lastActiveBookId = current.lastActiveBookId ?: resp.user.defaultBookId,
            lastConnectedAtMs = System.currentTimeMillis(),
        )
        _activeProfile.value = updated
        prefs.upsertProfile(updated, setActive = true)
        sseClient.reconnectNow()
        scope.launch {
            runCatching { refreshBooks() }
            runCatching { syncTodosIncrementalAndReminders() }
            DraftUploadWorker.enqueue(context)
        }
    }

    suspend fun logout(): Result<Unit> = runCatching {
        runCatching { api.logout() }
        clearCurrentSessionLocally()
    }

    suspend fun clearCurrentSessionLocally() {
        val current = _activeProfile.value ?: return
        sseClient.disconnect()
        tokenStore.removeToken(current.tokenRefKey)
        reminderScheduler.cancelAllForProfile(current.profileId)
        val cleared = current.copy(
            userId = null,
            username = null,
            displayName = null,
            defaultBookId = null,
        )
        _activeProfile.value = cleared
        prefs.upsertProfile(cleared, setActive = true)
    }

    suspend fun fetchMe(): Result<UserProfile> = runCatching {
        val user = api.getMe()
        val current = _activeProfile.value
        if (current != null) {
            val updated = current.copy(
                userId = user.id,
                username = user.username,
                displayName = user.displayName,
                timezone = user.timezone,
                role = user.role,
                defaultBookId = user.defaultBookId,
                lastActiveBookId = current.lastActiveBookId ?: user.defaultBookId,
            )
            _activeProfile.value = updated
            prefs.upsertProfile(updated, setActive = true)
        }
        user
    }.mapError()

    suspend fun updateProfile(request: UpdateProfileRequest): Result<UserProfile> = runCatching {
        val user = api.updateMe(request)
        val current = _activeProfile.value
        if (current != null) {
            val updated = current.copy(
                displayName = user.displayName,
                timezone = user.timezone,
            )
            _activeProfile.value = updated
            prefs.upsertProfile(updated, setActive = true)
        }
        user
    }.mapError()

    suspend fun listSessions(): Result<List<SessionItem>> = runCatching { api.listSessions() }.mapError()

    suspend fun revokeSession(sessionId: String): Result<Unit> = runCatching {
        api.revokeSession(sessionId)
        Unit
    }.mapError()

    suspend fun listLlmOptions(): Result<List<LlmProviderOption>> = runCatching {
        api.listLlmOptions()
    }.mapError()

    // -------------------- Books & Tags --------------------

    fun observeCachedBooks(profileId: String): Flow<List<EventBookItem>> {
        return db.bookDao().observeBooks(profileId).map { list ->
            list.mapNotNull { runCatching { json.decodeFromString<EventBookItem>(it.payloadJson) }.getOrNull() }
        }
    }

    suspend fun getCachedBooks(profileId: String): List<EventBookItem> {
        return db.bookDao().getBooks(profileId).mapNotNull {
            runCatching { json.decodeFromString<EventBookItem>(it.payloadJson) }.getOrNull()
        }
    }

    suspend fun refreshBooks(): Result<List<EventBookItem>> = runCatching {
        val profileId = currentProfileId() ?: error("未选择服务器")
        val books = api.listBooks()
        val now = System.currentTimeMillis()
        db.bookDao().replaceProfileBooks(
            profileId,
            books.map { book ->
                CachedBookEntity(
                    profileId = profileId,
                    bookId = book.id,
                    isDefault = book.isDefault,
                    sortOrder = book.sortOrder,
                    payloadJson = json.encodeToString(book),
                    updatedAtMs = now,
                )
            },
        )
        _bookChanges.tryEmit(Unit)
        books
    }.mapError()

    suspend fun updateLastActiveBook(bookId: String) {
        val current = _activeProfile.value ?: return
        if (current.lastActiveBookId == bookId) return
        val updated = current.copy(lastActiveBookId = bookId)
        _activeProfile.value = updated
        prefs.upsertProfile(updated, setActive = true)
    }

    suspend fun createBookWithInitialTags(
        name: String,
        description: String,
        coverColor: String,
        initialTags: List<Pair<String, String>>,
        coverFile: File? = null,
    ): Result<EventBookItem> = runCatching {
        var created = api.createBook(
            EventBookCreateRequest(
                name = name.trim(),
                description = description.trim(),
                coverColor = coverColor,
            )
        )
        // 批量创建预置初始标签（供 AI 首次分析优先复用）
        initialTags.forEach { (tagName, tagColor) ->
            val cleaned = tagName.trim()
            if (cleaned.isNotEmpty()) {
                runCatching {
                    api.createBookTag(created.id, TagCreateRequest(name = cleaned, color = tagColor))
                }
            }
        }
        if (coverFile != null && coverFile.exists()) {
            val part = MultipartBody.Part.createFormData(
                "file",
                coverFile.name,
                coverFile.asRequestBody("image/jpeg".toMediaTypeOrNull()),
            )
            created = api.uploadBookCover(created.id, part)
        }
        refreshBooks()
        created
    }.mapError()

    suspend fun updateBook(
        bookId: String,
        name: String?,
        description: String?,
        coverColor: String?,
    ): Result<EventBookItem> = runCatching {
        val updated = api.updateBook(
            bookId,
            EventBookUpdateRequest(
                name = name?.trim(),
                description = description?.trim(),
                coverColor = coverColor,
            ),
        )
        refreshBooks()
        updated
    }.mapError()

    suspend fun uploadBookCover(bookId: String, coverFile: File): Result<EventBookItem> = runCatching {
        val part = MultipartBody.Part.createFormData(
            "file",
            coverFile.name,
            coverFile.asRequestBody("image/jpeg".toMediaTypeOrNull()),
        )
        val updated = api.uploadBookCover(bookId, part)
        refreshBooks()
        updated
    }.mapError()

    suspend fun deleteBookCover(bookId: String): Result<EventBookItem> = runCatching {
        val updated = api.deleteBookCover(bookId)
        refreshBooks()
        updated
    }.mapError()

    suspend fun deleteBook(bookId: String, strategy: String): Result<Unit> = runCatching {
        api.deleteBook(bookId, strategy)
        val current = _activeProfile.value
        if (current != null && current.lastActiveBookId == bookId) {
            val next = current.copy(lastActiveBookId = current.defaultBookId)
            _activeProfile.value = next
            prefs.upsertProfile(next, setActive = true)
        }
        refreshBooks()
        _todoChanges.tryEmit(Unit)
        Unit
    }.mapError()

    suspend fun getBookDetail(bookId: String): Result<EventBookDetailResponse> = runCatching {
        api.getBookDetail(bookId)
    }.mapError()

    suspend fun listBookTags(bookId: String): Result<List<TagItem>> = runCatching {
        api.listBookTags(bookId)
    }.mapError()

    suspend fun createBookTag(bookId: String, name: String, color: String): Result<TagItem> = runCatching {
        val tag = api.createBookTag(bookId, TagCreateRequest(name = name.trim(), color = color))
        _bookChanges.tryEmit(Unit)
        tag
    }.mapError()

    suspend fun updateBookTag(
        bookId: String,
        tagId: String,
        name: String?,
        color: String?,
    ): Result<TagItem> = runCatching {
        val tag = api.updateBookTag(bookId, tagId, TagUpdateRequest(name = name?.trim(), color = color))
        _bookChanges.tryEmit(Unit)
        tag
    }.mapError()

    suspend fun deleteBookTag(bookId: String, tagId: String): Result<Unit> = runCatching {
        api.deleteBookTag(bookId, tagId)
        _bookChanges.tryEmit(Unit)
        Unit
    }.mapError()

    // -------------------- Events --------------------

    fun observeCachedBookEvents(profileId: String, bookId: String, isArchived: Boolean): Flow<List<EventItem>> {
        return db.eventDao().observeBookEvents(profileId, bookId, isArchived).map { rows ->
            rows.mapNotNull { runCatching { json.decodeFromString<EventItem>(it.payloadJson) }.getOrNull() }
        }
    }

    fun observeCachedBookNotes(profileId: String, bookId: String): Flow<List<EventItem>> {
        return db.eventDao().observeBookNotes(profileId, bookId).map { rows ->
            rows.mapNotNull { runCatching { json.decodeFromString<EventItem>(it.payloadJson) }.getOrNull() }
        }
    }

    fun observeCachedAllNotes(profileId: String): Flow<List<EventItem>> {
        return db.eventDao().observeAllNotes(profileId).map { rows ->
            rows.mapNotNull { runCatching { json.decodeFromString<EventItem>(it.payloadJson) }.getOrNull() }
        }
    }

    suspend fun fetchEvents(
        bookId: String?,
        tagIds: Set<String> = emptySet(),
        entryType: String = "event",
        archived: String = "active",
        query: String? = null,
        page: Int = 1,
        pageSize: Int = 30,
    ): Result<EventListResponse> = runCatching {
        val profileId = currentProfileId() ?: error("未选择服务器")
        val tagParam = tagIds.takeIf { it.isNotEmpty() }?.joinToString(",")
        val qParam = query?.trim()?.takeIf { it.isNotEmpty() }
        val response = api.listEvents(
            bookId = bookId,
            tagIds = tagParam,
            entryType = entryType,
            archived = archived,
            q = qParam,
            page = page,
            pageSize = pageSize,
        )
        // 无额外过滤词/标签筛选且第一页时更新 Room 缓存（Stale-While-Revalidate）
        if (tagIds.isEmpty() && qParam == null && page == 1) {
            val now = System.currentTimeMillis()
            val entities = response.items.map { it.toCacheEntity(profileId, now) }
            if (entryType == "note") {
                if (bookId != null) {
                    db.eventDao().replaceBookNotes(profileId, bookId, entities)
                } else {
                    db.eventDao().replaceProfileNotes(profileId, entities)
                }
            } else if (bookId != null) {
                db.eventDao().replaceBookEvents(
                    profileId = profileId,
                    bookId = bookId,
                    isArchived = archived == "archived",
                    events = entities,
                )
            }
        }
        response
    }.mapError()

    suspend fun getEventDetail(eventId: String): Result<EventItem> = runCatching {
        val profileId = currentProfileId() ?: error("未选择服务器")
        val item = api.getEventDetail(eventId)
        db.eventDao().upsert(item.toCacheEntity(profileId, System.currentTimeMillis()))
        item
    }.mapError()

    suspend fun getCachedEvent(eventId: String): EventItem? {
        val profileId = currentProfileId() ?: return null
        val entity = db.eventDao().getEvent(profileId, eventId) ?: return null
        return runCatching { json.decodeFromString<EventItem>(entity.payloadJson) }.getOrNull()
    }

    suspend fun updateEvent(eventId: String, request: EventUpdateRequest): Result<EventItem> = runCatching {
        val profileId = currentProfileId() ?: error("未选择服务器")
        val updated = api.updateEvent(eventId, request)
        db.eventDao().upsert(updated.toCacheEntity(profileId, System.currentTimeMillis()))
        _eventChanges.tryEmit(eventId)
        if (request.isArchived != null || request.bookId != null) {
            _bookChanges.tryEmit(Unit)
            _todoChanges.tryEmit(Unit)
        }
        updated
    }.mapError()

    suspend fun appendEventImages(eventId: String, files: List<Pair<File, String>>): Result<EventItem> = runCatching {
        val profileId = currentProfileId() ?: error("未选择服务器")
        val parts = files.map { (file, mime) ->
            MultipartBody.Part.createFormData(
                "images",
                file.name,
                file.asRequestBody(mime.ifBlank { "image/jpeg" }.toMediaTypeOrNull()),
            )
        }
        val updated = api.appendEventImages(eventId, parts)
        db.eventDao().upsert(updated.toCacheEntity(profileId, System.currentTimeMillis()))
        _eventChanges.tryEmit(eventId)
        updated
    }.mapError()

    suspend fun reorderEventImages(eventId: String, imageIds: List<String>): Result<EventItem> = runCatching {
        val profileId = currentProfileId() ?: error("未选择服务器")
        val updated = api.reorderEventImages(eventId, ReorderImagesRequest(imageIds))
        db.eventDao().upsert(updated.toCacheEntity(profileId, System.currentTimeMillis()))
        _eventChanges.tryEmit(eventId)
        updated
    }.mapError()

    suspend fun deleteEventImage(eventId: String, imageId: String): Result<EventItem> = runCatching {
        val profileId = currentProfileId() ?: error("未选择服务器")
        val updated = api.deleteEventImage(eventId, imageId)
        db.eventDao().upsert(updated.toCacheEntity(profileId, System.currentTimeMillis()))
        _eventChanges.tryEmit(eventId)
        updated
    }.mapError()

    suspend fun appendEventAudios(eventId: String, files: List<Pair<File, String>>): Result<EventItem> = runCatching {
        val profileId = currentProfileId() ?: error("未选择服务器")
        val parts = files.map { (file, mime) ->
            MultipartBody.Part.createFormData(
                "audios",
                file.name,
                file.asRequestBody(mime.ifBlank { "audio/mp4" }.toMediaTypeOrNull()),
            )
        }
        val updated = api.appendEventAudios(eventId, parts)
        db.eventDao().upsert(updated.toCacheEntity(profileId, System.currentTimeMillis()))
        _eventChanges.tryEmit(eventId)
        updated
    }.mapError()

    suspend fun deleteEventAudio(eventId: String, audioId: String): Result<EventItem> = runCatching {
        val profileId = currentProfileId() ?: error("未选择服务器")
        val updated = api.deleteEventAudio(eventId, audioId)
        db.eventDao().upsert(updated.toCacheEntity(profileId, System.currentTimeMillis()))
        _eventChanges.tryEmit(eventId)
        updated
    }.mapError()

    suspend fun analyzeEvent(
        eventId: String,
        providerId: String? = null,
        strategy: String = "replace_uncompleted",
    ): Result<EventItem> = runCatching {
        val profileId = currentProfileId() ?: error("未选择服务器")
        val updated = api.analyzeEvent(eventId, EventAnalyzeRequest(providerId = providerId, strategy = strategy))
        db.eventDao().upsert(updated.toCacheEntity(profileId, System.currentTimeMillis()))
        _eventChanges.tryEmit(eventId)
        updated
    }.mapError()

    suspend fun convertEventToNote(eventId: String): Result<EventItem> = runCatching {
        val profileId = currentProfileId() ?: error("未选择服务器")
        val cachedTodoIds = db.todoDao().getTodoIdsByEvent(profileId, eventId)
        val converted = api.convertEventToNote(eventId)
        db.eventDao().upsert(converted.toCacheEntity(profileId, System.currentTimeMillis()))
        // 清理该事件已被后端软删除的待办缓存并取消其本地闹钟提醒
        cachedTodoIds.forEach { todoId -> reminderScheduler.cancelForTodo(todoId) }
        db.todoDao().deleteByEvent(profileId, eventId)
        _eventChanges.tryEmit(eventId)
        _bookChanges.tryEmit(Unit)
        _todoChanges.tryEmit(Unit)
        scope.launch { runCatching { refreshBooks() } }
        scope.launch { runCatching { syncTodosIncrementalAndReminders() } }
        converted
    }.mapError()

    suspend fun deleteEvent(eventId: String, deleteTodos: Boolean): Result<Unit> = runCatching {
        val profileId = currentProfileId() ?: error("未选择服务器")
        api.deleteEvent(eventId, deleteTodos = deleteTodos)
        db.eventDao().deleteEvent(profileId, eventId)
        _eventChanges.tryEmit(eventId)
        _bookChanges.tryEmit(Unit)
        _todoChanges.tryEmit(Unit)
        scope.launch { runCatching { refreshBooks() } }
        scope.launch { runCatching { syncTodosIncrementalAndReminders() } }
        Unit
    }.mapError()

    // -------------------- Todos & Reminders --------------------

    suspend fun fetchTodos(
        view: String? = null,
        bookId: String? = null,
        query: String? = null,
    ): Result<TodoListResponse> = runCatching {
        api.listTodos(
            view = view,
            bookId = bookId,
            q = query?.trim()?.takeIf { it.isNotEmpty() },
        )
    }.mapError()

    suspend fun createTodo(request: TodoCreateRequest): Result<TodoItem> = runCatching {
        val profileId = currentProfileId() ?: error("未选择服务器")
        val created = api.createTodo(request)
        db.todoDao().upsert(created.toCacheEntity(profileId, System.currentTimeMillis()))
        _todoChanges.tryEmit(Unit)
        if (!created.eventId.isNullOrBlank()) _eventChanges.tryEmit(created.eventId)
        scope.launch { runCatching { refreshRemindersOnly() } }
        created
    }.mapError()

    suspend fun updateTodo(todoId: String, request: TodoUpdateRequest): Result<TodoItem> = runCatching {
        val profileId = currentProfileId() ?: error("未选择服务器")
        val updated = api.updateTodo(todoId, request)
        db.todoDao().upsert(updated.toCacheEntity(profileId, System.currentTimeMillis()))
        if (updated.isDone) {
            reminderScheduler.cancelForTodo(todoId)
        } else {
            scope.launch { runCatching { refreshRemindersOnly() } }
        }
        _todoChanges.tryEmit(Unit)
        if (!updated.eventId.isNullOrBlank()) _eventChanges.tryEmit(updated.eventId)
        updated
    }.mapError()

    suspend fun deleteTodo(todoId: String, eventId: String? = null): Result<Unit> = runCatching {
        val profileId = currentProfileId() ?: error("未选择服务器")
        api.deleteTodo(todoId)
        db.todoDao().deleteTodo(profileId, todoId)
        reminderScheduler.cancelForTodo(todoId)
        _todoChanges.tryEmit(Unit)
        if (!eventId.isNullOrBlank()) _eventChanges.tryEmit(eventId)
        Unit
    }.mapError()

    suspend fun syncTodosIncrementalAndReminders() {
        val profile = _activeProfile.value ?: prefs.snapshotActiveProfile() ?: return
        if (!profile.isLoggedIn || tokenStore.getToken(profile.tokenRefKey).isNullOrBlank()) return

        val cursor = prefs.getTodoSyncCursor(profile.profileId)
        val resp = api.listTodos(updatedSince = cursor)
        val now = System.currentTimeMillis()
        if (cursor == null) {
            db.todoDao().replaceProfileTodos(
                profile.profileId,
                resp.items.filter { it.deletedAt == null }.map { it.toCacheEntity(profile.profileId, now) },
            )
        } else {
            resp.items.forEach { item ->
                if (item.deletedAt != null) {
                    db.todoDao().deleteTodo(profile.profileId, item.id)
                } else {
                    db.todoDao().upsert(item.toCacheEntity(profile.profileId, now))
                }
            }
        }
        if (resp.serverTime.isNotBlank()) {
            prefs.setTodoSyncCursor(profile.profileId, resp.serverTime)
        }
        refreshRemindersOnly()
    }

    suspend fun refreshRemindersOnly() {
        val profile = _activeProfile.value ?: prefs.snapshotActiveProfile() ?: return
        if (!profile.isLoggedIn) return
        val settings: ReminderSettings = prefs.reminderSettings.first()
        val reminders = if (settings.enabled) {
            api.listTodoReminders(withinHours = 168)
        } else {
            emptyList()
        }
        reminderScheduler.syncReminders(profile.profileId, reminders, settings.enabled)
    }

    // -------------------- Offline Drafts --------------------

    fun observeDrafts(profileId: String): Flow<List<DraftEvent>> {
        return db.draftDao().observeDrafts(profileId).map { rows -> rows.map { it.toDomain() } }
    }

    fun observePendingDraftCount(profileId: String): Flow<Int> {
        return db.draftDao().observePendingCount(profileId)
    }

    suspend fun getDraft(draftId: String): DraftEvent? {
        return db.draftDao().getDraft(draftId)?.toDomain()
    }

    suspend fun getUploadableDrafts(profileId: String): List<DraftEvent> {
        return db.draftDao().getUploadableDrafts(profileId).map { it.toDomain() }
    }

    suspend fun saveDraft(draft: DraftEvent, enqueueNow: Boolean) {
        db.draftDao().upsert(draft.toEntity())
        if (enqueueNow && draft.status == DraftStatus.QUEUED) {
            DraftUploadWorker.enqueue(context)
        }
    }

    suspend fun updateDraftStatus(
        draftId: String,
        status: DraftStatus,
        retryCount: Int,
        lastError: String?,
    ) {
        db.draftDao().updateStatus(
            draftId = draftId,
            status = status.name,
            retryCount = retryCount,
            lastError = lastError,
            updatedAt = System.currentTimeMillis(),
        )
    }

    suspend fun onDraftUploadedSuccess(profileId: String, draftId: String, created: EventItem) {
        db.eventDao().upsert(created.toCacheEntity(profileId, System.currentTimeMillis()))
        db.draftDao().deleteById(draftId)
        sandboxFiles.deleteDraftDir(draftId)
        _eventChanges.tryEmit(created.id)
        _bookChanges.tryEmit(Unit)
        scope.launch { runCatching { refreshBooks() } }
    }

    suspend fun retryDraft(draftId: String) {
        val draft = db.draftDao().getDraft(draftId) ?: return
        db.draftDao().updateStatus(
            draftId = draft.draftId,
            status = DraftStatus.QUEUED.name,
            retryCount = draft.retryCount,
            lastError = null,
            updatedAt = System.currentTimeMillis(),
        )
        DraftUploadWorker.enqueue(context)
    }

    suspend fun retryAllDrafts(profileId: String) {
        val list = db.draftDao().observeDrafts(profileId).first()
        val now = System.currentTimeMillis()
        list.filter { it.status != DraftStatus.SYNCED.name && it.status != DraftStatus.UPLOADING.name }
            .forEach { d ->
                db.draftDao().updateStatus(
                    draftId = d.draftId,
                    status = DraftStatus.QUEUED.name,
                    retryCount = d.retryCount,
                    lastError = null,
                    updatedAt = now,
                )
            }
        DraftUploadWorker.enqueue(context)
    }

    suspend fun deleteDraft(draftId: String) {
        db.draftDao().deleteById(draftId)
        sandboxFiles.deleteDraftDir(draftId)
    }

    suspend fun cleanupOrphanDraftFiles() {
        val ids = db.draftDao().getAllDraftIds().toSet()
        sandboxFiles.cleanupOrphanDirs(ids)
    }

    // -------------------- SSE & Reconcile --------------------

    private suspend fun handleSseEvent(event: SseEvent) {
        when (event) {
            is SseEvent.Connected -> Unit
            is SseEvent.AiProcessing -> {
                if (event.eventId.isNotBlank()) {
                    runCatching { getEventDetail(event.eventId) }
                    _eventChanges.tryEmit(event.eventId)
                }
            }
            is SseEvent.AiCompleted -> {
                if (event.eventId.isNotBlank()) {
                    runCatching { getEventDetail(event.eventId) }
                    _eventChanges.tryEmit(event.eventId)
                }
                runCatching { refreshBooks() }
                runCatching { syncTodosIncrementalAndReminders() }
                _todoChanges.tryEmit(Unit)
            }
            is SseEvent.AiFailed -> {
                if (event.eventId.isNotBlank()) {
                    runCatching { getEventDetail(event.eventId) }
                    _eventChanges.tryEmit(event.eventId)
                }
            }
        }
    }

    private suspend fun reconcilePendingAiEvents() {
        val profileId = currentProfileId() ?: return
        val pendingIds = db.eventDao().getPendingAiEventIds(profileId)
        if (pendingIds.isEmpty()) return
        var anyCompleted = false
        pendingIds.forEach { id ->
            val updated = runCatching { getEventDetail(id) }.getOrNull()?.getOrNull()
            if (updated != null && updated.aiStatus == "completed") {
                anyCompleted = true
                _eventChanges.tryEmit(id)
            }
        }
        if (anyCompleted) {
            runCatching { syncTodosIncrementalAndReminders() }
            _todoChanges.tryEmit(Unit)
        }
    }

    // -------------------- Mapping & Error Helpers --------------------

    private fun EventItem.toCacheEntity(profileId: String, now: Long): CachedEventEntity {
        return CachedEventEntity(
            profileId = profileId,
            eventId = id,
            bookId = bookId,
            entryType = entryType.ifBlank { "event" },
            isArchived = isArchived,
            aiStatus = aiStatus,
            createdAtIso = createdAt,
            payloadJson = json.encodeToString(this),
            updatedAtMs = now,
        )
    }

    private fun TodoItem.toCacheEntity(profileId: String, now: Long): CachedTodoEntity {
        return CachedTodoEntity(
            profileId = profileId,
            todoId = id,
            bookId = bookId,
            eventId = eventId,
            status = status,
            dueAtIso = dueAt,
            remindAtIso = remindAt,
            payloadJson = json.encodeToString(this),
            updatedAtMs = now,
        )
    }

    private fun DraftEvent.toEntity(): DraftEventEntity {
        return DraftEventEntity(
            draftId = draftId,
            profileId = profileId,
            clientRequestId = clientRequestId,
            bookId = bookId,
            title = title,
            note = note,
            saveMode = saveMode,
            entryType = entryType.ifBlank { "event" },
            providerId = providerId,
            tagIdsJson = json.encodeToString(tagIds),
            newTagsJson = json.encodeToString(newTags),
            source = source,
            attachmentsJson = json.encodeToString(attachments),
            status = status.name,
            retryCount = retryCount,
            lastError = lastError,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    private fun DraftEventEntity.toDomain(): DraftEvent {
        return DraftEvent(
            draftId = draftId,
            profileId = profileId,
            clientRequestId = clientRequestId,
            bookId = bookId,
            title = title,
            note = note,
            saveMode = saveMode,
            entryType = entryType.ifBlank { "event" },
            providerId = providerId,
            tagIds = runCatching { json.decodeFromString<List<String>>(tagIdsJson) }.getOrDefault(emptyList()),
            newTags = runCatching { json.decodeFromString<List<String>>(newTagsJson) }.getOrDefault(emptyList()),
            source = source,
            attachments = runCatching { json.decodeFromString<List<DraftAttachment>>(attachmentsJson) }.getOrDefault(emptyList()),
            status = runCatching { DraftStatus.valueOf(status) }.getOrDefault(DraftStatus.LOCAL_DRAFT),
            retryCount = retryCount,
            lastError = lastError,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    private fun <T> Result<T>.mapError(): Result<T> {
        val err = exceptionOrNull() ?: return this
        return Result.failure(IllegalStateException(extractReadableError(err), err))
    }

    fun extractReadableError(err: Throwable, rawErrorBody: String? = null): String {
        if (err is HttpException) {
            val bodyStr = rawErrorBody ?: runCatching { err.response()?.errorBody()?.string() }.getOrNull()
            val detail = bodyStr?.let {
                runCatching { json.decodeFromString<ApiErrorResponse>(it).detail }.getOrNull()
            }
            if (!detail.isNullOrBlank()) return detail
            return "服务返回错误 (${err.code()})"
        }
        return classifyNetworkError(err)
    }

    private fun classifyNetworkError(err: Throwable?): String {
        return when (err) {
            is UnknownHostException -> "DNS 解析失败，请检查域名或局域网连接"
            is ConnectException -> "端口不可达或服务器未启动"
            is SocketTimeoutException -> "连接超时，请确认服务器可达"
            is SSLException -> "TLS/HTTPS 证书校验失败"
            else -> err?.message?.takeIf { it.isNotBlank() } ?: "网络请求失败"
        }
    }
}
