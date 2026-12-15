package com.flytodo.android.core.network

import java.net.URI

/**
 * 自建服务器 URL 规范化与探测顺序推导器（严格对齐设计文档 3.1 节）。
 */
object ServerUrlNormalizer {

    data class NormalizedCandidates(
        val primaryUrl: String,
        val fallbackUrl: String?,
        val requiresHttpConfirmation: Boolean,
        val hostDisplay: String,
    )

    private val ipv4PrivateRegex = Regex(
        "^(10\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}|192\\.168\\.\\d{1,3}\\.\\d{1,3}|172\\.(1[6-9]|2\\d|3[0-1])\\.\\d{1,3}\\.\\d{1,3}|127\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3})$"
    )

    fun stripTrailingApiAndSlashes(raw: String): String {
        var s = raw.trim()
        while (s.endsWith("/")) {
            s = s.dropLast(1)
        }
        val lower = s.lowercase()
        when {
            lower.endsWith("/api/v1") -> s = s.dropLast(7)
            lower.endsWith("/api") -> s = s.dropLast(4)
        }
        while (s.endsWith("/")) {
            s = s.dropLast(1)
        }
        return s
    }

    fun isPrivateOrLocalHost(host: String): Boolean {
        val h = host.lowercase().trim()
        if (h == "localhost" || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home") || h.endsWith(".internal")) {
            return true
        }
        if (ipv4PrivateRegex.matches(h)) return true
        // IPv6 loopback / link-local
        if (h == "::1" || h == "[::1]") return true
        return false
    }

    fun buildCandidates(input: String): Result<NormalizedCandidates> {
        val cleaned = stripTrailingApiAndSlashes(input)
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("请输入服务器地址"))
        }

        val hasExplicitScheme = cleaned.startsWith("http://", ignoreCase = true) ||
            cleaned.startsWith("https://", ignoreCase = true)

        if (hasExplicitScheme) {
            val uri = runCatching { URI(cleaned) }.getOrNull()
                ?: return Result.failure(IllegalArgumentException("服务器地址格式无效"))
            val host = uri.host
            if (host.isNullOrBlank()) {
                return Result.failure(IllegalArgumentException("无法解析主机名，请检查地址"))
            }
            val normalizedScheme = uri.scheme.lowercase()
            val normalized = rebuildNormalizedUrl(normalizedScheme, uri)
            val display = if (uri.port > 0) "$host:${uri.port}" else host
            return Result.success(
                NormalizedCandidates(
                    primaryUrl = normalized,
                    fallbackUrl = null,
                    requiresHttpConfirmation = false,
                    hostDisplay = display,
                )
            )
        }

        // 未填写协议：根据私网/非443端口决定探测优先级
        val probeUri = runCatching { URI("http://$cleaned") }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("服务器地址格式无效"))
        val host = probeUri.host
        if (host.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("无法解析主机名，请检查地址"))
        }
        val port = probeUri.port
        val isLocal = isPrivateOrLocalHost(host)
        val hasNon443Port = port > 0 && port != 443
        val display = if (port > 0) "$host:$port" else host

        return if (isLocal || hasNon443Port) {
            Result.success(
                NormalizedCandidates(
                    primaryUrl = rebuildNormalizedUrl("http", probeUri),
                    fallbackUrl = rebuildNormalizedUrl("https", probeUri),
                    requiresHttpConfirmation = false,
                    hostDisplay = display,
                )
            )
        } else {
            Result.success(
                NormalizedCandidates(
                    primaryUrl = rebuildNormalizedUrl("https", probeUri),
                    fallbackUrl = rebuildNormalizedUrl("http", probeUri),
                    requiresHttpConfirmation = true,
                    hostDisplay = display,
                )
            )
        }
    }

    /**
     * 将后端返回的相对路径（如 /api/v1/images/event/xxx/thumb?exp=...&sig=...）
     * 拼接为完整可请求绝对 URL（兼容反代子路径）。
     */
    fun resolveMediaUrl(baseUrl: String, relativeOrAbsolute: String?): String {
        if (relativeOrAbsolute.isNullOrBlank()) return ""
        val trimmed = relativeOrAbsolute.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        val cleanBase = stripTrailingApiAndSlashes(baseUrl)
        return if (trimmed.startsWith("/")) {
            "$cleanBase$trimmed"
        } else {
            "$cleanBase/$trimmed"
        }
    }

    /**
     * 解析事件簿封面/图标完整 URL：优先 coverThumbUrl、兜底 coverUrl，并附加 updatedAt 作为缓存版本参数，
     * 避免服务端更换事件簿图标后命中旧缓存。
     */
    fun resolveBookCoverUrl(
        baseUrl: String,
        coverThumbUrl: String?,
        coverUrl: String?,
        updatedAt: String?,
    ): String {
        val raw = coverThumbUrl?.takeIf { it.isNotBlank() }
            ?: coverUrl?.takeIf { it.isNotBlank() }
            ?: return ""
        val resolved = resolveMediaUrl(baseUrl, raw)
        if (resolved.isBlank()) return ""
        val ver = updatedAt?.trim().orEmpty()
        if (ver.isBlank()) return resolved
        val encodedVer = java.net.URLEncoder.encode(ver, "UTF-8")
        val sep = if (resolved.contains('?')) '&' else '?'
        return "$resolved${sep}v=$encodedVer"
    }

    /**
     * 归一化媒体缓存 Key：剔除 exp/sig 查询参数，避免短期签名刷新导致磁盘缓存击穿；
     * 对于可替换的事件簿封面/图标（kind == "book"），保留 v= 版本参数以便更新后即时生效。
     */
    fun normalizeMediaCacheKey(profileId: String, rawUrl: String): String {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return "$profileId:$rawUrl"
        val path = uri.path.orEmpty()
        val match = Regex("/api/v1/images/([^/]+)/([^/]+)/([^/?#]+)").find(path)
        return if (match != null) {
            val (kind, targetId, variant) = match.destructured
            val versionSuffix = if (kind == "book") {
                uri.rawQuery
                    ?.split('&')
                    ?.firstOrNull { it.startsWith("v=") }
                    ?.removePrefix("v=")
                    ?.takeIf { it.isNotBlank() }
                    ?.let { ":$it" }
                    .orEmpty()
            } else {
                ""
            }
            "$profileId:$kind:$targetId:$variant$versionSuffix"
        } else {
            "$profileId:${uri.scheme}://${uri.authority}$path"
        }
    }

    private fun rebuildNormalizedUrl(scheme: String, uri: URI): String {
        val hostPart = uri.rawAuthority ?: uri.host
        val pathPart = uri.rawPath.orEmpty().trimEnd('/')
        return "$scheme://$hostPart$pathPart"
    }
}
