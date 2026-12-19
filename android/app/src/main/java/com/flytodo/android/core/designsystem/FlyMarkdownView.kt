package com.flytodo.android.core.designsystem

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun FlyMarkdownView(
    markdown: String,
    modifier: Modifier = Modifier,
    baseTextColor: Color = FlyTodoTheme.colors.ink1,
    compact: Boolean = false,
    maxBlocks: Int = Int.MAX_VALUE,
    selectable: Boolean = !compact,
) {
    val colors = FlyTodoTheme.colors
    val context = LocalContext.current
    val blocks = remember(markdown, maxBlocks) {
        MarkdownParser.parse(markdown).take(maxBlocks)
    }

    if (blocks.isEmpty()) return

    val bodyFontSize = if (compact) 13.5.sp else 15.sp
    val bodyLineHeight = if (compact) 20.sp else 23.sp
    val openUrl: ((String) -> Unit)? = if (selectable) {
        { url -> openExternalUrl(context, url) }
    } else {
        null
    }

    val content: @Composable () -> Unit = {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp),
        ) {
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.Heading -> {
                        val size = when (block.level) {
                            1 -> if (compact) 16.sp else 19.sp
                            2 -> if (compact) 15.sp else 17.sp
                            3 -> if (compact) 14.sp else 15.5.sp
                            else -> if (compact) 13.5.sp else 14.5.sp
                        }
                        Text(
                            text = buildInlineAnnotatedString(block.inlines, colors, openUrl),
                            style = TextStyle(
                                fontSize = size,
                                lineHeight = (size.value + 7f).sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.ink1,
                            ),
                        )
                    }

                    is MarkdownBlock.Paragraph -> {
                        Text(
                            text = buildInlineAnnotatedString(block.inlines, colors, openUrl),
                            style = TextStyle(
                                fontSize = bodyFontSize,
                                lineHeight = bodyLineHeight,
                                color = baseTextColor,
                            ),
                            maxLines = if (compact) 6 else Int.MAX_VALUE,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    is MarkdownBlock.BulletItem -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (block.indent * 14).dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = "•",
                                style = TextStyle(
                                    fontSize = bodyFontSize,
                                    lineHeight = bodyLineHeight,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.accentBlue,
                                ),
                                modifier = Modifier.width(16.dp),
                            )
                            Text(
                                text = buildInlineAnnotatedString(block.inlines, colors, openUrl),
                                style = TextStyle(
                                    fontSize = bodyFontSize,
                                    lineHeight = bodyLineHeight,
                                    color = baseTextColor,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MarkdownBlock.OrderedItem -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (block.indent * 14).dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = "${block.number}.",
                                style = TextStyle(
                                    fontSize = bodyFontSize,
                                    lineHeight = bodyLineHeight,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.ink3,
                                ),
                                modifier = Modifier.width(22.dp),
                            )
                            Text(
                                text = buildInlineAnnotatedString(block.inlines, colors, openUrl),
                                style = TextStyle(
                                    fontSize = bodyFontSize,
                                    lineHeight = bodyLineHeight,
                                    color = baseTextColor,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MarkdownBlock.CheckboxItem -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (block.checked) {
                                    Icons.Rounded.CheckBox
                                } else {
                                    Icons.Rounded.CheckBoxOutlineBlank
                                },
                                contentDescription = null,
                                tint = if (block.checked) colors.green else colors.chkBorder,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(17.dp),
                            )
                            Text(
                                text = buildInlineAnnotatedString(block.inlines, colors, openUrl),
                                style = TextStyle(
                                    fontSize = bodyFontSize,
                                    lineHeight = bodyLineHeight,
                                    color = if (block.checked) colors.ink3 else baseTextColor,
                                    textDecoration = if (block.checked) TextDecoration.LineThrough else null,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MarkdownBlock.BlockQuote -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                                .background(colors.bgSubtle)
                                .padding(vertical = 8.dp, horizontal = 10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(colors.summaryBar),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = buildInlineAnnotatedString(block.inlines, colors, openUrl),
                                style = TextStyle(
                                    fontSize = 13.5.sp,
                                    lineHeight = 20.sp,
                                    color = colors.ink2,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MarkdownBlock.CodeBlock -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                                .background(colors.bgSubtle)
                                .border(1.dp, colors.line, RoundedCornerShape(FlyTodoDimens.radiusMd))
                                .horizontalScroll(rememberScrollState())
                                .padding(10.dp),
                        ) {
                            Text(
                                text = block.code,
                                style = TextStyle(
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = colors.ink1,
                                ),
                            )
                        }
                    }

                    is MarkdownBlock.Table -> {
                        MarkdownTableView(
                            headers = block.headers,
                            rows = block.rows,
                            colors = colors,
                            onOpenUrl = openUrl,
                        )
                    }

                    MarkdownBlock.HorizontalRule -> {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = colors.line,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }

    if (selectable) {
        SelectionContainer {
            content()
        }
    } else {
        content()
    }
}

@Composable
fun SelectableLinkText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val colors = FlyTodoTheme.colors
    val context = LocalContext.current
    val inlines = remember(text) { MarkdownParser.parseInlines(text) }
    SelectionContainer {
        Text(
            text = buildInlineAnnotatedString(inlines, colors) { url ->
                openExternalUrl(context, url)
            },
            style = style,
            modifier = modifier,
        )
    }
}

private fun openExternalUrl(context: Context, rawUrl: String) {
    val normalized = MarkdownParser.normalizeUrl(rawUrl)
    val result = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
    if (result.isFailure) {
        Toast.makeText(context, "无法打开链接", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun MarkdownTableView(
    headers: List<List<MarkdownInline>>,
    rows: List<List<List<MarkdownInline>>>,
    colors: FlyTodoColors,
    onOpenUrl: ((String) -> Unit)?,
) {
    val colCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
            .border(1.dp, colors.line, RoundedCornerShape(FlyTodoDimens.radiusMd)),
    ) {
        Row(
            modifier = Modifier
                .background(colors.bgSubtle)
                .padding(vertical = 6.dp),
        ) {
            for (c in 0 until colCount) {
                val cell = headers.getOrNull(c).orEmpty()
                Text(
                    text = buildInlineAnnotatedString(cell, colors, onOpenUrl),
                    style = TextStyle(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.ink1,
                    ),
                    modifier = Modifier
                        .width(120.dp)
                        .padding(horizontal = 10.dp),
                )
            }
        }
        rows.forEach { row ->
            HorizontalDivider(thickness = 1.dp, color = colors.line)
            Row(modifier = Modifier.padding(vertical = 6.dp)) {
                for (c in 0 until colCount) {
                    val cell = row.getOrNull(c).orEmpty()
                    Text(
                        text = buildInlineAnnotatedString(cell, colors, onOpenUrl),
                        style = TextStyle(
                            fontSize = 12.5.sp,
                            color = colors.ink2,
                        ),
                        modifier = Modifier
                            .width(120.dp)
                            .padding(horizontal = 10.dp),
                    )
                }
            }
        }
    }
}

private fun buildInlineAnnotatedString(
    inlines: List<MarkdownInline>,
    colors: FlyTodoColors,
    onOpenUrl: ((String) -> Unit)? = null,
): AnnotatedString = buildAnnotatedString {
    inlines.forEach { token ->
        when (token) {
            is MarkdownInline.Text -> append(token.value)
            is MarkdownInline.Bold -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.ink1))
                append(token.value)
                pop()
            }
            is MarkdownInline.Italic -> {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                append(token.value)
                pop()
            }
            is MarkdownInline.Strikethrough -> {
                pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = colors.ink3))
                append(token.value)
                pop()
            }
            is MarkdownInline.Code -> {
                // 等宽行内代码胶囊视觉：浅蓝灰底 + 强调色等宽字体
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        color = colors.accentBlue,
                        background = colors.accentBlueSoft,
                    )
                )
                append(" ${token.value} ")
                pop()
            }
            is MarkdownInline.Link -> {
                val linkStyle = SpanStyle(
                    color = colors.accentBlue,
                    textDecoration = TextDecoration.Underline,
                )
                if (onOpenUrl != null) {
                    withLink(
                        LinkAnnotation.Url(
                            url = token.url,
                            styles = TextLinkStyles(style = linkStyle),
                            linkInteractionListener = { onOpenUrl(token.url) },
                        )
                    ) {
                        append(token.label)
                    }
                } else {
                    pushStyle(linkStyle)
                    append(token.label)
                    pop()
                }
            }
        }
    }
}
