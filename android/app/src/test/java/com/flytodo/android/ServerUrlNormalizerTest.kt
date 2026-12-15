package com.flytodo.android

import com.flytodo.android.core.network.ServerUrlNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerUrlNormalizerTest {

    @Test
    fun `strips trailing slashes and mistakenly pasted api v1 suffix`() {
        assertEquals(
            "https://todo.example.com",
            ServerUrlNormalizer.stripTrailingApiAndSlashes("  https://todo.example.com/api/v1/  "),
        )
        assertEquals(
            "http://192.168.1.50:8080/flytodo",
            ServerUrlNormalizer.stripTrailingApiAndSlashes("http://192.168.1.50:8080/flytodo/api/"),
        )
    }

    @Test
    fun `private IP and custom port prioritize http without confirmation`() {
        val lan = ServerUrlNormalizer.buildCandidates("192.168.1.100:8080").getOrThrow()
        assertEquals("http://192.168.1.100:8080", lan.primaryUrl)
        assertEquals("https://192.168.1.100:8080", lan.fallbackUrl)
        assertFalse(lan.requiresHttpConfirmation)

        val mdns = ServerUrlNormalizer.buildCandidates("nas.home.lan").getOrThrow()
        assertEquals("http://nas.home.lan", mdns.primaryUrl)
        assertFalse(mdns.requiresHttpConfirmation)
    }

    @Test
    fun `public domain prioritizes https and requires confirmation for http fallback`() {
        val pub = ServerUrlNormalizer.buildCandidates("todo.example.com").getOrThrow()
        assertEquals("https://todo.example.com", pub.primaryUrl)
        assertEquals("http://todo.example.com", pub.fallbackUrl)
        assertTrue(pub.requiresHttpConfirmation)
    }

    @Test
    fun `explicit scheme preserves scheme and subpath with no fallback`() {
        val explicit = ServerUrlNormalizer.buildCandidates("https://nas.example.com/flytodo/").getOrThrow()
        assertEquals("https://nas.example.com/flytodo", explicit.primaryUrl)
        assertNull(explicit.fallbackUrl)
        assertFalse(explicit.requiresHttpConfirmation)
    }

    @Test
    fun `normalizes media cache key stripping exp and sig parameters`() {
        val urlA = "https://nas.example.com/api/v1/images/event/9f8a7b6c/thumb?exp=1700000000&sig=abc123"
        val urlB = "https://nas.example.com/api/v1/images/event/9f8a7b6c/thumb?exp=1700099999&sig=xyz999"
        val keyA = ServerUrlNormalizer.normalizeMediaCacheKey("prof1", urlA)
        val keyB = ServerUrlNormalizer.normalizeMediaCacheKey("prof1", urlB)
        assertEquals("prof1:event:9f8a7b6c:thumb", keyA)
        assertEquals(keyA, keyB)
    }

    @Test
    fun `resolves relative media url with reverse proxy subpath`() {
        assertEquals(
            "https://nas.example.com/flytodo/api/v1/images/event/123/thumb?exp=1&sig=2",
            ServerUrlNormalizer.resolveMediaUrl(
                "https://nas.example.com/flytodo/",
                "/api/v1/images/event/123/thumb?exp=1&sig=2",
            ),
        )
    }
}
