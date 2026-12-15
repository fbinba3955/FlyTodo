package com.flytodo.android.core.network

import com.flytodo.android.core.model.AuthTokenResponse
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
import com.flytodo.android.core.model.OkMessageResponse
import com.flytodo.android.core.model.RegisterRequest
import com.flytodo.android.core.model.ReorderImagesRequest
import com.flytodo.android.core.model.SessionItem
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
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url

interface FlyTodoApi {

    // -------------------- System --------------------

    @GET
    suspend fun probeSystemInfo(@Url fullUrl: String): SystemInfoResponse

    @GET("api/v1/system/info")
    suspend fun getSystemInfo(): SystemInfoResponse

    @GET("api/v1/system/llm-options")
    suspend fun listLlmOptions(): List<LlmProviderOption>

    // -------------------- Auth --------------------

    @POST("api/v1/auth/login")
    suspend fun login(@Body request: LoginRequest): AuthTokenResponse

    @POST("api/v1/auth/register")
    suspend fun register(@Body request: RegisterRequest): AuthTokenResponse

    @POST("api/v1/auth/logout")
    suspend fun logout(): OkMessageResponse

    @GET("api/v1/auth/me")
    suspend fun getMe(): UserProfile

    @PATCH("api/v1/auth/me")
    suspend fun updateMe(@Body request: UpdateProfileRequest): UserProfile

    @GET("api/v1/auth/sessions")
    suspend fun listSessions(): List<SessionItem>

    @DELETE("api/v1/auth/sessions/{sessionId}")
    suspend fun revokeSession(@Path("sessionId") sessionId: String): OkMessageResponse

    // -------------------- Books & Tags --------------------

    @GET("api/v1/books")
    suspend fun listBooks(): List<EventBookItem>

    @POST("api/v1/books")
    suspend fun createBook(@Body request: EventBookCreateRequest): EventBookItem

    @GET("api/v1/books/{bookId}")
    suspend fun getBookDetail(@Path("bookId") bookId: String): EventBookDetailResponse

    @PATCH("api/v1/books/{bookId}")
    suspend fun updateBook(
        @Path("bookId") bookId: String,
        @Body request: EventBookUpdateRequest,
    ): EventBookItem

    @Multipart
    @POST("api/v1/books/{bookId}/cover")
    suspend fun uploadBookCover(
        @Path("bookId") bookId: String,
        @Part file: MultipartBody.Part,
    ): EventBookItem

    @DELETE("api/v1/books/{bookId}/cover")
    suspend fun deleteBookCover(@Path("bookId") bookId: String): EventBookItem

    @DELETE("api/v1/books/{bookId}")
    suspend fun deleteBook(
        @Path("bookId") bookId: String,
        @Query("strategy") strategy: String = "move_to_default",
    ): OkMessageResponse

    @GET("api/v1/books/{bookId}/tags")
    suspend fun listBookTags(@Path("bookId") bookId: String): List<TagItem>

    @POST("api/v1/books/{bookId}/tags")
    suspend fun createBookTag(
        @Path("bookId") bookId: String,
        @Body request: TagCreateRequest,
    ): TagItem

    @PATCH("api/v1/books/{bookId}/tags/{tagId}")
    suspend fun updateBookTag(
        @Path("bookId") bookId: String,
        @Path("tagId") tagId: String,
        @Body request: TagUpdateRequest,
    ): TagItem

    @DELETE("api/v1/books/{bookId}/tags/{tagId}")
    suspend fun deleteBookTag(
        @Path("bookId") bookId: String,
        @Path("tagId") tagId: String,
    ): OkMessageResponse

    // -------------------- Events --------------------

    @Multipart
    @POST("api/v1/events")
    suspend fun createEvent(
        @Part("book_id") bookId: RequestBody?,
        @Part("title") title: RequestBody,
        @Part("note") note: RequestBody,
        @Part("save_mode") saveMode: RequestBody,
        @Part("entry_type") entryType: RequestBody,
        @Part("provider_id") providerId: RequestBody?,
        @Part("tag_ids") tagIds: RequestBody,
        @Part("new_tags") newTags: RequestBody,
        @Part("source") source: RequestBody,
        @Part("client_request_id") clientRequestId: RequestBody,
        @Part images: List<MultipartBody.Part>,
        @Part audios: List<MultipartBody.Part>,
    ): EventItem

    @GET("api/v1/events")
    suspend fun listEvents(
        @Query("book_id") bookId: String? = null,
        @Query("tag_ids") tagIds: String? = null,
        @Query("ai_status") aiStatus: String? = null,
        @Query("save_mode") saveMode: String? = null,
        @Query("entry_type") entryType: String = "event",
        @Query("archived") archived: String = "active",
        @Query("q") q: String? = null,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 30,
    ): EventListResponse

    @GET("api/v1/events/{eventId}")
    suspend fun getEventDetail(@Path("eventId") eventId: String): EventItem

    @PATCH("api/v1/events/{eventId}")
    suspend fun updateEvent(
        @Path("eventId") eventId: String,
        @Body request: EventUpdateRequest,
    ): EventItem

    @Multipart
    @POST("api/v1/events/{eventId}/images")
    suspend fun appendEventImages(
        @Path("eventId") eventId: String,
        @Part images: List<MultipartBody.Part>,
    ): EventItem

    @PATCH("api/v1/events/{eventId}/images/reorder")
    suspend fun reorderEventImages(
        @Path("eventId") eventId: String,
        @Body request: ReorderImagesRequest,
    ): EventItem

    @DELETE("api/v1/events/{eventId}/images/{imageId}")
    suspend fun deleteEventImage(
        @Path("eventId") eventId: String,
        @Path("imageId") imageId: String,
    ): EventItem

    @Multipart
    @POST("api/v1/events/{eventId}/audios")
    suspend fun appendEventAudios(
        @Path("eventId") eventId: String,
        @Part audios: List<MultipartBody.Part>,
    ): EventItem

    @DELETE("api/v1/events/{eventId}/audios/{audioId}")
    suspend fun deleteEventAudio(
        @Path("eventId") eventId: String,
        @Path("audioId") audioId: String,
    ): EventItem

    @POST("api/v1/events/{eventId}/analyze")
    suspend fun analyzeEvent(
        @Path("eventId") eventId: String,
        @Body request: EventAnalyzeRequest = EventAnalyzeRequest(),
    ): EventItem

    @POST("api/v1/events/{eventId}/convert-to-note")
    suspend fun convertEventToNote(@Path("eventId") eventId: String): EventItem

    @DELETE("api/v1/events/{eventId}")
    suspend fun deleteEvent(
        @Path("eventId") eventId: String,
        @Query("delete_todos") deleteTodos: Boolean = true,
    ): OkMessageResponse

    // -------------------- Todos --------------------

    @GET("api/v1/todos")
    suspend fun listTodos(
        @Query("book_id") bookId: String? = null,
        @Query("event_id") eventId: String? = null,
        @Query("tag_ids") tagIds: String? = null,
        @Query("status") status: String? = null,
        @Query("priority") priority: String? = null,
        @Query("view") view: String? = null,
        @Query("q") q: String? = null,
        @Query("updated_since") updatedSince: String? = null,
    ): TodoListResponse

    @GET("api/v1/todos/reminders")
    suspend fun listTodoReminders(
        @Query("within_hours") withinHours: Int = 168,
    ): List<TodoItem>

    @POST("api/v1/todos")
    suspend fun createTodo(@Body request: TodoCreateRequest): TodoItem

    @GET("api/v1/todos/{todoId}")
    suspend fun getTodo(@Path("todoId") todoId: String): TodoItem

    @PATCH("api/v1/todos/{todoId}")
    suspend fun updateTodo(
        @Path("todoId") todoId: String,
        @Body request: TodoUpdateRequest,
    ): TodoItem

    @DELETE("api/v1/todos/{todoId}")
    suspend fun deleteTodo(@Path("todoId") todoId: String): OkMessageResponse
}
