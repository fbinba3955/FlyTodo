package com.flytodo.android

import android.content.Context
import coil3.ImageLoader
import com.flytodo.android.core.data.FlyTodoRepository
import com.flytodo.android.core.database.FlyTodoDatabase
import com.flytodo.android.core.database.SecureTokenStore
import com.flytodo.android.core.database.UserPreferencesStore
import com.flytodo.android.core.media.AudioPlaybackController
import com.flytodo.android.core.media.M4aAudioRecorder
import com.flytodo.android.core.media.SandboxFileManager
import com.flytodo.android.core.network.ActiveServerProvider
import com.flytodo.android.core.network.AuthHeaderInterceptor
import com.flytodo.android.core.network.CoilMediaFactory
import com.flytodo.android.core.network.DynamicBaseUrlInterceptor
import com.flytodo.android.core.network.FlyTodoApi
import com.flytodo.android.core.network.MediaAuthFallbackInterceptor
import com.flytodo.android.core.network.SseEventClient
import com.flytodo.android.feature.todos.reminder.TodoReminderScheduler
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/**
 * 清晰的单模块 Composition Root（依赖装配容器），统一管理网络、数据库、媒体、提醒与仓储单例。
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        encodeDefaults = true
    }

    val database: FlyTodoDatabase = FlyTodoDatabase.create(appContext)
    val preferencesStore: UserPreferencesStore = UserPreferencesStore(appContext, json)
    val tokenStore: SecureTokenStore = SecureTokenStore(appContext)
    val sandboxFileManager: SandboxFileManager = SandboxFileManager(appContext)
    val reminderScheduler: TodoReminderScheduler = TodoReminderScheduler(appContext, database.reminderDao())

    private lateinit var repositoryRef: FlyTodoRepository

    private val dynamicServerProvider = object : ActiveServerProvider {
        override fun currentBaseUrl(): String? =
            if (::repositoryRef.isInitialized) repositoryRef.currentBaseUrl() else null

        override fun currentProfileId(): String? =
            if (::repositoryRef.isInitialized) repositoryRef.currentProfileId() else null

        override fun currentToken(): String? =
            if (::repositoryRef.isInitialized) repositoryRef.currentToken() else null
    }

    val mediaOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .addInterceptor(MediaAuthFallbackInterceptor(dynamicServerProvider))
        .build()

    val apiOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .addInterceptor(DynamicBaseUrlInterceptor(dynamicServerProvider))
        .addInterceptor(AuthHeaderInterceptor(dynamicServerProvider))
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(
                    HttpLoggingInterceptor().apply {
                        level = HttpLoggingInterceptor.Level.BASIC
                    }
                )
            }
        }
        .build()

    val api: FlyTodoApi = Retrofit.Builder()
        .baseUrl("https://${DynamicBaseUrlInterceptor.PLACEHOLDER_HOST}/")
        .client(apiOkHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(FlyTodoApi::class.java)

    val sseClient: SseEventClient = SseEventClient(
        baseClient = apiOkHttpClient,
        serverProvider = dynamicServerProvider,
        json = json,
    )

    val repository: FlyTodoRepository = FlyTodoRepository(
        context = appContext,
        api = api,
        db = database,
        prefs = preferencesStore,
        tokenStore = tokenStore,
        sandboxFiles = sandboxFileManager,
        reminderScheduler = reminderScheduler,
        sseClient = sseClient,
        json = json,
    ).also {
        repositoryRef = it
    }

    val imageLoader: ImageLoader = CoilMediaFactory.create(
        context = appContext,
        mediaOkHttpClient = mediaOkHttpClient,
        serverProvider = dynamicServerProvider,
    )

    val audioPlaybackController: AudioPlaybackController = AudioPlaybackController(
        context = appContext,
        mediaOkHttpClient = mediaOkHttpClient,
    )

    fun createAudioRecorder(): M4aAudioRecorder = M4aAudioRecorder(appContext)
}
