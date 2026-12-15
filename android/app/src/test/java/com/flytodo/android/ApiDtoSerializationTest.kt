package com.flytodo.android

import com.flytodo.android.core.model.EventBookItem
import com.flytodo.android.core.model.EventItem
import com.flytodo.android.core.model.EventUpdateRequest
import com.flytodo.android.core.model.SystemInfoResponse
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiDtoSerializationTest {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        encodeDefaults = true
    }

    @Test
    fun `decodes EventItem matching backend schemas py including ai_brief and ai_summary`() {
        val raw = """
            {
              "id": "11111111-1111-1111-1111-111111111111",
              "book_id": "22222222-2222-2222-2222-222222222222",
              "book_name": "默认事件簿",
              "source": "android_app",
              "title": "项目评审纪要",
              "note": "原始记录",
              "save_mode": "ai",
              "ai_status": "completed",
              "ai_brief": "确定了周三上线窗口与回滚方案",
              "ai_summary": "### 关键信息\n- **窗口**：周三 20:00",
              "ai_error": "",
              "is_archived": false,
              "images": [],
              "audios": [],
              "tags": [{"id": "33333333-3333-3333-3333-333333333333", "name": "研发", "color": "#2563EB", "source": "ai"}],
              "todos": [],
              "created_at": "2026-12-15T01:00:00Z",
              "updated_at": "2026-12-15T01:01:00Z"
            }
        """.trimIndent()

        val event = json.decodeFromString<EventItem>(raw)
        assertEquals("项目评审纪要", event.title)
        assertEquals("event", event.entryType)
        assertFalse(event.isNote)
        assertEquals("确定了周三上线窗口与回滚方案", event.aiBrief)
        assertTrue(event.aiSummary.contains("### 关键信息"))
        assertEquals(1, event.tags.size)
        assertEquals("ai", event.tags[0].source)
    }

    @Test
    fun `decodes Note EventItem with entry_type and converted_to_note_at and EventBookItem note_count`() {
        val noteRaw = """
            {
              "id": "11111111-1111-1111-1111-111111111112",
              "book_id": "22222222-2222-2222-2222-222222222222",
              "book_name": "知识库",
              "entry_type": "note",
              "source": "android_app",
              "title": "PostgreSQL 调优笔记",
              "note": "### 原待办记录\n- [x] 检查索引",
              "save_mode": "raw",
              "ai_status": "none",
              "ai_brief": "",
              "ai_summary": "",
              "ai_error": "",
              "is_archived": false,
              "converted_to_note_at": "2026-12-15T01:40:00Z",
              "images": [],
              "audios": [],
              "tags": [],
              "todos": [],
              "created_at": "2026-12-15T01:00:00Z",
              "updated_at": "2026-12-15T01:40:00Z"
            }
        """.trimIndent()
        val noteEvent = json.decodeFromString<EventItem>(noteRaw)
        assertEquals("note", noteEvent.entryType)
        assertTrue(noteEvent.isNote)
        assertEquals("2026-12-15T01:40:00Z", noteEvent.convertedToNoteAt)

        val bookRaw = """
            {
              "id": "22222222-2222-2222-2222-222222222222",
              "name": "知识库",
              "description": "技术沉淀",
              "cover_color": "#2563EB",
              "is_default": false,
              "visibility": "private",
              "sort_order": 1,
              "event_count": 5,
              "note_count": 12,
              "pending_todo_count": 3,
              "tag_count": 4,
              "created_at": "2026-12-15T01:00:00Z",
              "updated_at": "2026-12-15T01:40:00Z"
            }
        """.trimIndent()
        val book = json.decodeFromString<EventBookItem>(bookRaw)
        assertEquals(5, book.eventCount)
        assertEquals(12, book.noteCount)
        assertEquals(3, book.pendingTodoCount)
    }

    @Test
    fun `patch EventUpdateRequest omits null fields`() {
        val patch = EventUpdateRequest(isArchived = true, archiveTodos = true)
        val encoded = json.encodeToString(patch)
        assertTrue(encoded.contains("\"is_archived\":true"))
        assertTrue(encoded.contains("\"archive_todos\":true"))
        assertFalse(encoded.contains("\"title\""))
        assertFalse(encoded.contains("\"note\""))
    }

    @Test
    fun `decodes SystemInfoResponse`() {
        val raw = """
            {
              "app_name": "FlyTodo",
              "version": "1.3.0",
              "initialized": true,
              "has_default_llm": true,
              "registration_mode": "invite_only",
              "max_images_per_event": 9,
              "max_image_size_mb": 10
            }
        """.trimIndent()
        val info = json.decodeFromString<SystemInfoResponse>(raw)
        assertEquals("FlyTodo", info.appName)
        assertTrue(info.initialized)
        assertEquals("invite_only", info.registrationMode)
        assertEquals(9, info.maxImagesPerEvent)
    }
}
