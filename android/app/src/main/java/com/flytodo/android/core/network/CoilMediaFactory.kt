package com.flytodo.android.core.network

import android.content.Context
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.key.Keyer
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.Options
import coil3.request.crossfade
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.io.File

/**
 * 构建共享 OkHttpClient 的 Coil 3 ImageLoader：
 * - 自定义 Keyer 剔除 exp/sig 查询参数，避免短期签名刷新导致磁盘缓存击穿；
 * - 磁盘缓存上限 250MB，存放于独立 cacheDir/flytodo_image_cache（清理绝不触碰 files/drafts/）。
 */
object CoilMediaFactory {
    private const val DISK_CACHE_DIR = "flytodo_image_cache"
    private const val MAX_DISK_CACHE_BYTES = 250L * 1024L * 1024L

    fun create(
        context: Context,
        mediaOkHttpClient: OkHttpClient,
        serverProvider: ActiveServerProvider,
    ): ImageLoader {
        val cacheDir = File(context.cacheDir, DISK_CACHE_DIR)
        return ImageLoader.Builder(context)
            .crossfade(true)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { mediaOkHttpClient }))
                add(NormalizedMediaKeyer(serverProvider))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.toOkioPath())
                    .maxSizeBytes(MAX_DISK_CACHE_BYTES)
                    .build()
            }
            .build()
    }

    fun getCacheSizeBytes(context: Context): Long {
        val dir = File(context.cacheDir, DISK_CACHE_DIR)
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun clearImageCache(context: Context) {
        val dir = File(context.cacheDir, DISK_CACHE_DIR)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }
}

private class NormalizedMediaKeyer(
    private val serverProvider: ActiveServerProvider,
) : Keyer<String> {
    override fun key(data: String, options: Options): String? {
        if (!data.contains("/api/v1/images/")) return null
        val profileId = serverProvider.currentProfileId() ?: "default"
        return ServerUrlNormalizer.normalizeMediaCacheKey(profileId, data)
    }
}
