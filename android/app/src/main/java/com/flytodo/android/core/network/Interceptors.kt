package com.flytodo.android.core.network

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * 动态服务器地址与会话提供者，支持运行时热切换多台自建 NAS 服务器。
 */
interface ActiveServerProvider {
    fun currentBaseUrl(): String?
    fun currentProfileId(): String?
    fun currentToken(): String?
}

object SessionExpiredBus {
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    fun emitExpired(profileId: String) {
        _events.tryEmit(profileId)
    }
}

/**
 * 将 Retrofit 占位主机 (https://flytodo.local/) 动态改写为当前激活 ServerProfile 的真实地址，
 * 完整支持子路径反向代理（如 https://nas.example.com/flytodo）。
 */
class DynamicBaseUrlInterceptor(
    private val serverProvider: ActiveServerProvider,
) : Interceptor {
    companion object {
        const val PLACEHOLDER_HOST = "flytodo.local"
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (!original.url.host.equals(PLACEHOLDER_HOST, ignoreCase = true)) {
            return chain.proceed(original)
        }

        val targetBaseStr = serverProvider.currentBaseUrl()
            ?: throw IOException("尚未配置服务器地址")
        val targetBase = targetBaseStr.toHttpUrlOrNull()
            ?: throw IOException("服务器地址格式无效: $targetBaseStr")

        val baseSegments = targetBase.encodedPathSegments.filter { it.isNotEmpty() }
        val reqSegments = original.url.encodedPathSegments.filter { it.isNotEmpty() }

        val newUrlBuilder = original.url.newBuilder()
            .scheme(targetBase.scheme)
            .host(targetBase.host)
            .port(targetBase.port)
            .encodedPath("/")

        baseSegments.forEach { newUrlBuilder.addEncodedPathSegment(it) }
        reqSegments.forEach { newUrlBuilder.addEncodedPathSegment(it) }

        val newReq = original.newBuilder()
            .url(newUrlBuilder.build())
            .build()
        return chain.proceed(newReq)
    }
}

/**
 * 自动注入 Opaque Bearer Token，并在收到非登录接口 401 时触发全局 SessionExpired 事件。
 */
class AuthHeaderInterceptor(
    private val serverProvider: ActiveServerProvider,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val path = original.url.encodedPath
        val isPublicEndpoint = path.endsWith("/api/v1/system/info") ||
            path.endsWith("/api/v1/system/health") ||
            path.endsWith("/api/v1/auth/login") ||
            path.endsWith("/api/v1/auth/register")

        val token = serverProvider.currentToken()
        val request = if (!isPublicEndpoint && !token.isNullOrBlank() && original.header("Authorization") == null) {
            original.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } else {
            original
        }

        val response = chain.proceed(request)

        if (response.code == 401 && !isPublicEndpoint && !path.contains("/api/v1/images/")) {
            serverProvider.currentProfileId()?.let { SessionExpiredBus.emitExpired(it) }
        }
        return response
    }
}

/**
 * 媒体短期签名 URL 双轨鉴权兜底拦截器（对齐设计文档 7.1 节）：
 * 1. 前置预检：若 URL 为 /api/v1/images/... 且 exp 距当前 < 120s，直接剥离 exp/sig 并改带 Bearer Token；
 * 2. 响应兜底：若仍返回 401/403 且带有 exp/sig，单次剥离 exp/sig 改带 Bearer Token 自动重试，实现零裂图。
 */
class MediaAuthFallbackInterceptor(
    private val serverProvider: ActiveServerProvider,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val url = original.url
        val isMediaPath = url.encodedPath.contains("/api/v1/images/")
        if (!isMediaPath) {
            return chain.proceed(original)
        }

        val token = serverProvider.currentToken()
        val expSec = url.queryParameter("exp")?.toLongOrNull()
        val nowSec = System.currentTimeMillis() / 1000L
        val hasSignature = expSec != null && !url.queryParameter("sig").isNullOrBlank()

        // 前置预检：签名将在 120 秒内过期或已过期，直接切换 Bearer 鉴权
        if (hasSignature && (expSec!! - nowSec) < 120L && !token.isNullOrBlank()) {
            val strippedUrl = url.newBuilder()
                .removeAllQueryParameters("exp")
                .removeAllQueryParameters("sig")
                .build()
            val bearerReq = original.newBuilder()
                .url(strippedUrl)
                .header("Authorization", "Bearer $token")
                .build()
            return chain.proceed(bearerReq)
        }

        val response = chain.proceed(original)
        if ((response.code == 401 || response.code == 403) && hasSignature && !token.isNullOrBlank()) {
            response.close()
            val strippedUrl = url.newBuilder()
                .removeAllQueryParameters("exp")
                .removeAllQueryParameters("sig")
                .build()
            val retryReq = original.newBuilder()
                .url(strippedUrl)
                .header("Authorization", "Bearer $token")
                .build()
            val retryResp = chain.proceed(retryReq)
            if (retryResp.code == 401) {
                serverProvider.currentProfileId()?.let { SessionExpiredBus.emitExpired(it) }
            }
            return retryResp
        }
        return response
    }
}
