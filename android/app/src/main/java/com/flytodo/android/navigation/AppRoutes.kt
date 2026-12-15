package com.flytodo.android.navigation

import android.net.Uri
import com.flytodo.android.core.model.QuickCaptureAction

/**
 * Navigation Compose 标准多页面入栈路由表（严格对齐设计文档与架构规范）。
 */
object AppRoutes {
    const val SPLASH = "splash"
    const val SERVER_CONNECT = "server_connect"
    const val AUTH = "auth"
    const val MAIN_SHELL = "main_shell"
    const val MAIN_SHELL_PATTERN = "main_shell?tab={tab}&highlightTodoId={highlightTodoId}"
    const val COMPOSER_PATTERN = "composer?bookId={bookId}&action={action}&draftId={draftId}&entryType={entryType}"
    const val EVENT_DETAIL_PATTERN = "event_detail/{eventId}"
    const val IMAGE_VIEWER_PATTERN = "image_viewer/{eventId}/{initialIndex}"
    const val BOOKS_MANAGE = "books_manage"
    const val BOOK_TAGS_PATTERN = "book_tags/{bookId}"
    const val DRAFTS = "drafts"
    const val SETTINGS = "settings"

    fun mainShell(tab: Int = 2, highlightTodoId: String? = null): String {
        val todoParam = highlightTodoId?.let { Uri.encode(it) }.orEmpty()
        return "main_shell?tab=$tab&highlightTodoId=$todoParam"
    }

    fun composer(
        bookId: String? = null,
        action: QuickCaptureAction = QuickCaptureAction.NOTE,
        draftId: String? = null,
        entryType: String = "event",
    ): String {
        val b = bookId?.let { Uri.encode(it) }.orEmpty()
        val d = draftId?.let { Uri.encode(it) }.orEmpty()
        val e = if (entryType.equals("note", ignoreCase = true)) "note" else "event"
        return "composer?bookId=$b&action=${action.key}&draftId=$d&entryType=$e"
    }

    fun eventDetail(eventId: String): String = "event_detail/${Uri.encode(eventId)}"

    fun imageViewer(eventId: String, initialIndex: Int): String =
        "image_viewer/${Uri.encode(eventId)}/$initialIndex"

    fun bookTags(bookId: String): String = "book_tags/${Uri.encode(bookId)}"

    sealed class DeepLinkTarget {
        data class Todo(val todoId: String) : DeepLinkTarget()
        data class Event(val eventId: String) : DeepLinkTarget()
        data object Drafts : DeepLinkTarget()
        data class Composer(val action: QuickCaptureAction, val bookId: String?) : DeepLinkTarget()
    }

    fun parseDeepLink(uri: Uri?): DeepLinkTarget? {
        if (uri == null || !uri.scheme.equals("flytodo", ignoreCase = true)) return null
        val host = uri.host.orEmpty().lowercase()
        val firstSeg = uri.pathSegments.firstOrNull().orEmpty()
        return when (host) {
            "todo" -> firstSeg.takeIf { it.isNotBlank() }?.let { DeepLinkTarget.Todo(it) }
            "event" -> firstSeg.takeIf { it.isNotBlank() }?.let { DeepLinkTarget.Event(it) }
            "drafts" -> DeepLinkTarget.Drafts
            "composer" -> DeepLinkTarget.Composer(
                action = QuickCaptureAction.fromKey(uri.getQueryParameter("action")),
                bookId = uri.getQueryParameter("bookId"),
            )
            else -> null
        }
    }
}
