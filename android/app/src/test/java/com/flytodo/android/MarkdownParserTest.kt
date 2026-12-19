package com.flytodo.android

import com.flytodo.android.core.designsystem.MarkdownBlock
import com.flytodo.android.core.designsystem.MarkdownInline
import com.flytodo.android.core.designsystem.MarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun `parses headings lists checkboxes quotes tables and inline styles`() {
        val sample = """
            ### 关键信息
            - **时间**：2026-12-16 14:00
            - **账号**：`admin@flytodo.local`
            - [x] 已确认会议室
            - [ ] 发送会议纪要

            1. 第一步准备材料
            2. 第二步同步团队

            > 这是引用提示与 *斜体* 文本

            | 字段 | 内容 |
            | --- | --- |
            | 地点 | 3楼大会议室 |
            | 状态 | ~~待定~~ **已定** |
        """.trimIndent()

        val blocks = MarkdownParser.parse(sample)

        val heading = blocks[0] as MarkdownBlock.Heading
        assertEquals(3, heading.level)
        assertEquals(listOf(MarkdownInline.Text("关键信息")), heading.inlines)

        val bullet1 = blocks[1] as MarkdownBlock.BulletItem
        assertEquals(MarkdownInline.Bold("时间"), bullet1.inlines.first())

        val bullet2 = blocks[2] as MarkdownBlock.BulletItem
        assertTrue(bullet2.inlines.any { it is MarkdownInline.Code && it.value == "admin@flytodo.local" })

        val checked = blocks[3] as MarkdownBlock.CheckboxItem
        assertTrue(checked.checked)
        val unchecked = blocks[4] as MarkdownBlock.CheckboxItem
        assertFalse(unchecked.checked)

        val ordered1 = blocks[5] as MarkdownBlock.OrderedItem
        assertEquals(1, ordered1.number)

        val quote = blocks[7] as MarkdownBlock.BlockQuote
        assertTrue(quote.inlines.any { it is MarkdownInline.Italic && it.value == "斜体" })

        val table = blocks[8] as MarkdownBlock.Table
        assertEquals(2, table.headers.size)
        assertEquals(2, table.rows.size)
        val statusCell = table.rows[1][1]
        assertTrue(statusCell.any { it is MarkdownInline.Strikethrough && it.value == "待定" })
        assertTrue(statusCell.any { it is MarkdownInline.Bold && it.value == "已定" })
    }

    @Test
    fun `parses fenced code block and horizontal rule`() {
        val sample = """
            ```kotlin
            val x = 42
            ```
            ---
        """.trimIndent()

        val blocks = MarkdownParser.parse(sample)
        assertEquals(2, blocks.size)
        val code = blocks[0] as MarkdownBlock.CodeBlock
        assertEquals("kotlin", code.language)
        assertEquals("val x = 42", code.code)
        assertEquals(MarkdownBlock.HorizontalRule, blocks[1])
    }

    @Test
    fun `parses markdown links angle links and bare urls with trailing punctuation`() {
        val sample = "参考 [FlyTodo](https://github.com/fbinba3955/FlyTodo)，地址 https://example.com/path_(1)，官网 www.flytodo.app。详见 <https://docs.example.com/guide>！"
        val inlines = MarkdownParser.parseInlines(sample)
        val links = inlines.filterIsInstance<MarkdownInline.Link>()

        assertEquals(4, links.size)
        assertEquals(MarkdownInline.Link("FlyTodo", "https://github.com/fbinba3955/FlyTodo"), links[0])
        assertEquals(MarkdownInline.Link("https://example.com/path_(1)", "https://example.com/path_(1)"), links[1])
        assertEquals(MarkdownInline.Link("www.flytodo.app", "https://www.flytodo.app"), links[2])
        assertEquals(MarkdownInline.Link("https://docs.example.com/guide", "https://docs.example.com/guide"), links[3])
    }
}
