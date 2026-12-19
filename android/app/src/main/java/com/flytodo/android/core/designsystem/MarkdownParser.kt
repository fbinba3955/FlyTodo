package com.flytodo.android.core.designsystem

/**
 * 纯 Kotlin 原生 Markdown 解析器（块级 + 行内 AST），供 FlyMarkdownView 渲染与 JVM 单测。
 * 支持：标题 (H1~H4)、段落、加粗、斜体、删除线、行内代码胶囊、代码块、无序列表、有序列表、勾选列表、引用块、表格、分割线。
 */
sealed class MarkdownBlock {
    data class Heading(val level: Int, val inlines: List<MarkdownInline>) : MarkdownBlock()
    data class Paragraph(val inlines: List<MarkdownInline>) : MarkdownBlock()
    data class BulletItem(val inlines: List<MarkdownInline>, val indent: Int = 0) : MarkdownBlock()
    data class OrderedItem(val number: Int, val inlines: List<MarkdownInline>, val indent: Int = 0) : MarkdownBlock()
    data class CheckboxItem(val checked: Boolean, val inlines: List<MarkdownInline>) : MarkdownBlock()
    data class BlockQuote(val inlines: List<MarkdownInline>) : MarkdownBlock()
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock()
    data class Table(val headers: List<List<MarkdownInline>>, val rows: List<List<List<MarkdownInline>>>) : MarkdownBlock()
    data object HorizontalRule : MarkdownBlock()
}

sealed class MarkdownInline {
    data class Text(val value: String) : MarkdownInline()
    data class Bold(val value: String) : MarkdownInline()
    data class Italic(val value: String) : MarkdownInline()
    data class Strikethrough(val value: String) : MarkdownInline()
    data class Code(val value: String) : MarkdownInline()
    data class Link(val label: String, val url: String) : MarkdownInline()
}

object MarkdownParser {
    private val headingRegex = Regex("^(#{1,6})\\s+(.+)$")
    private val checkboxRegex = Regex("^\\s*[-*+]\\s+\\[([ xX])]\\s*(.*)$")
    private val bulletRegex = Regex("^(\\s*)[-*+]\\s+(.+)$")
    private val orderedRegex = Regex("^(\\s*)(\\d+)\\.\\s+(.+)$")
    private val hrRegex = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")
    private val tableSepRegex = Regex("^\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)+\\|?$")

    fun parse(markdown: String): List<MarkdownBlock> {
        if (markdown.isBlank()) return emptyList()
        val lines = markdown.replace("\r\n", "\n").replace("\r", "\n").lines()
        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0

        while (i < lines.size) {
            val rawLine = lines[i]
            val trimmed = rawLine.trim()

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // Fenced code block
            if (trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim()
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines.add(lines[i])
                    i++
                }
                if (i < lines.size) i++ // consume closing ```
                blocks.add(MarkdownBlock.CodeBlock(lang, codeLines.joinToString("\n")))
                continue
            }

            // Horizontal rule
            if (hrRegex.matches(trimmed)) {
                blocks.add(MarkdownBlock.HorizontalRule)
                i++
                continue
            }

            // Heading
            val headingMatch = headingRegex.matchEntire(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length.coerceIn(1, 4)
                val text = headingMatch.groupValues[2].trim()
                blocks.add(MarkdownBlock.Heading(level, parseInlines(text)))
                i++
                continue
            }

            // Table (header + separator row)
            if (trimmed.contains("|") && i + 1 < lines.size && tableSepRegex.matches(lines[i + 1].trim())) {
                val headerCells = splitTableRow(trimmed).map { parseInlines(it) }
                i += 2
                val bodyRows = mutableListOf<List<List<MarkdownInline>>>()
                while (i < lines.size && lines[i].trim().contains("|") && lines[i].trim().isNotEmpty()) {
                    val cells = splitTableRow(lines[i].trim()).map { parseInlines(it) }
                    bodyRows.add(cells)
                    i++
                }
                blocks.add(MarkdownBlock.Table(headerCells, bodyRows))
                continue
            }

            // Blockquote
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoteLines.add(lines[i].trim().removePrefix(">").trim())
                    i++
                }
                blocks.add(MarkdownBlock.BlockQuote(parseInlines(quoteLines.joinToString("\n"))))
                continue
            }

            // Checkbox list item
            val checkboxMatch = checkboxRegex.matchEntire(rawLine)
            if (checkboxMatch != null) {
                val checked = checkboxMatch.groupValues[1].equals("x", ignoreCase = true)
                val content = checkboxMatch.groupValues[2].trim()
                blocks.add(MarkdownBlock.CheckboxItem(checked, parseInlines(content)))
                i++
                continue
            }

            // Bullet list item
            val bulletMatch = bulletRegex.matchEntire(rawLine)
            if (bulletMatch != null) {
                val indent = (bulletMatch.groupValues[1].length / 2).coerceAtMost(3)
                blocks.add(MarkdownBlock.BulletItem(parseInlines(bulletMatch.groupValues[2].trim()), indent))
                i++
                continue
            }

            // Ordered list item
            val orderedMatch = orderedRegex.matchEntire(rawLine)
            if (orderedMatch != null) {
                val indent = (orderedMatch.groupValues[1].length / 2).coerceAtMost(3)
                val number = orderedMatch.groupValues[2].toIntOrNull() ?: 1
                blocks.add(MarkdownBlock.OrderedItem(number, parseInlines(orderedMatch.groupValues[3].trim()), indent))
                i++
                continue
            }

            // Paragraph (merge consecutive plain text lines)
            val paraLines = mutableListOf(trimmed)
            i++
            while (i < lines.size) {
                val next = lines[i]
                val nextTrimmed = next.trim()
                if (nextTrimmed.isEmpty() ||
                    nextTrimmed.startsWith("```") ||
                    nextTrimmed.startsWith(">") ||
                    headingRegex.matches(nextTrimmed) ||
                    hrRegex.matches(nextTrimmed) ||
                    checkboxRegex.matches(next) ||
                    bulletRegex.matches(next) ||
                    orderedRegex.matches(next) ||
                    (nextTrimmed.contains("|") && i + 1 < lines.size && tableSepRegex.matches(lines[i + 1].trim()))
                ) {
                    break
                }
                paraLines.add(nextTrimmed)
                i++
            }
            blocks.add(MarkdownBlock.Paragraph(parseInlines(paraLines.joinToString("\n"))))
        }

        return blocks
    }

    private fun splitTableRow(line: String): List<String> {
        val stripped = line.removePrefix("|").removeSuffix("|")
        return stripped.split("|").map { it.trim() }
    }

    private val bareUrlRegex = Regex(
        pattern = "^(?:https?://|www\\.)[^\\s<>\"'`\\u4E00-\\u9FFF\\u3000-\\u303F\\uFF00-\\uFFEF]+",
        option = RegexOption.IGNORE_CASE,
    )
    private val angleUrlRegex = Regex(
        pattern = "^<(https?://[^\\s<>]+)>",
        option = RegexOption.IGNORE_CASE,
    )

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("www.", ignoreCase = true)) {
            "https://$trimmed"
        } else {
            trimmed
        }
    }

    private fun trimTrailingUrlPunctuation(raw: String): String {
        var end = raw.length
        while (end > 0) {
            val ch = raw[end - 1]
            val shouldTrim = when (ch) {
                '.', ',', ';', ':', '!', '?' -> true
                ')' -> raw.substring(0, end).count { it == ')' } > raw.substring(0, end).count { it == '(' }
                ']' -> raw.substring(0, end).count { it == ']' } > raw.substring(0, end).count { it == '[' }
                '}' -> raw.substring(0, end).count { it == '}' } > raw.substring(0, end).count { it == '{' }
                else -> false
            }
            if (shouldTrim) end-- else break
        }
        return raw.substring(0, end)
    }

    fun parseInlines(text: String): List<MarkdownInline> {
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<MarkdownInline>()
        val buffer = StringBuilder()
        var idx = 0

        fun flushBuffer() {
            if (buffer.isNotEmpty()) {
                result.add(MarkdownInline.Text(buffer.toString()))
                buffer.clear()
            }
        }

        while (idx < text.length) {
            // Inline code: `code`
            if (text[idx] == '`') {
                val end = text.indexOf('`', idx + 1)
                if (end > idx + 1) {
                    flushBuffer()
                    result.add(MarkdownInline.Code(text.substring(idx + 1, end)))
                    idx = end + 1
                    continue
                }
            }

            // Bold: **text** or __text__
            if (idx + 1 < text.length && ((text[idx] == '*' && text[idx + 1] == '*') || (text[idx] == '_' && text[idx + 1] == '_'))) {
                val delim = text.substring(idx, idx + 2)
                val end = text.indexOf(delim, idx + 2)
                if (end > idx + 2) {
                    flushBuffer()
                    result.add(MarkdownInline.Bold(text.substring(idx + 2, end)))
                    idx = end + 2
                    continue
                }
            }

            // Strikethrough: ~~text~~
            if (idx + 1 < text.length && text[idx] == '~' && text[idx + 1] == '~') {
                val end = text.indexOf("~~", idx + 2)
                if (end > idx + 2) {
                    flushBuffer()
                    result.add(MarkdownInline.Strikethrough(text.substring(idx + 2, end)))
                    idx = end + 2
                    continue
                }
            }

            // Link: [label](url)
            if (text[idx] == '[') {
                val closeBracket = text.indexOf(']', idx + 1)
                if (closeBracket > idx + 1 && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen > closeBracket + 2) {
                        val rawUrl = text.substring(closeBracket + 2, closeParen).trim()
                        if (rawUrl.isNotEmpty()) {
                            flushBuffer()
                            result.add(
                                MarkdownInline.Link(
                                    label = text.substring(idx + 1, closeBracket),
                                    url = normalizeUrl(rawUrl),
                                )
                            )
                            idx = closeParen + 1
                            continue
                        }
                    }
                }
            }

            // Angle autolink: <https://example.com>
            if (text[idx] == '<') {
                val angleMatch = angleUrlRegex.find(text.substring(idx))
                if (angleMatch != null) {
                    val url = angleMatch.groupValues[1]
                    flushBuffer()
                    result.add(MarkdownInline.Link(label = url, url = normalizeUrl(url)))
                    idx += angleMatch.value.length
                    continue
                }
            }

            // Bare URL: https://... / http://... / www....
            val prevChar = if (idx > 0) text[idx - 1] else null
            val validBoundary = prevChar == null || (!prevChar.isLetterOrDigit() && prevChar != '/' && prevChar != '@')
            if (validBoundary && (text[idx] == 'h' || text[idx] == 'H' || text[idx] == 'w' || text[idx] == 'W')) {
                val urlMatch = bareUrlRegex.find(text.substring(idx))
                if (urlMatch != null) {
                    val cleaned = trimTrailingUrlPunctuation(urlMatch.value)
                    if (cleaned.length > 7) {
                        flushBuffer()
                        result.add(MarkdownInline.Link(label = cleaned, url = normalizeUrl(cleaned)))
                        idx += cleaned.length
                        continue
                    }
                }
            }

            // Italic: *text* (avoid matching mid-word or lone *)
            if (text[idx] == '*' && (idx + 1 < text.length && text[idx + 1] != ' ' && text[idx + 1] != '*')) {
                val end = text.indexOf('*', idx + 1)
                if (end > idx + 1 && text[end - 1] != ' ') {
                    flushBuffer()
                    result.add(MarkdownInline.Italic(text.substring(idx + 1, end)))
                    idx = end + 1
                    continue
                }
            }

            buffer.append(text[idx])
            idx++
        }

        flushBuffer()
        return result
    }
}
