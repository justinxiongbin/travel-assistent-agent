package com.yq.travel.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.gfm.tables.TableCell
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.node.*
import org.commonmark.node.Heading as MdHeading
import org.commonmark.node.Link as MdLink
import org.commonmark.node.Text as MdText
import org.commonmark.parser.Parser

private val answerParser = Parser.builder()
    .extensions(listOf(TablesExtension.builder().maxCells(512).build()))
    .maxOpenBlockParsers(16)
    .maxInlineNesting(24)
    .build()

// 流式分片可能停在「- **岳麓」或「- **岳麓山*」。只为显示临时补全末行，原文不变。
private fun streamingPreview(text: String): String {
    val line = text.substringAfterLast('\n')
    if ("**" !in line || '\\' in line || '`' in line) return text
    val parts = line.split("**")
    if (parts.size % 2 == 1) return text
    val tail = parts.last()
    return when {
        tail.isEmpty() -> text.dropLast(2)
        tail.first().isWhitespace() -> text
        tail.endsWith('*') -> "$text*"
        else -> "${text.trimEnd()}**"
    }
}

private fun parseAnswer(text: String, streaming: Boolean): Node? = try {
    val preview = if (streaming) streamingPreview(text) else text
    val document = answerParser.parse(preview)
    // 仅在补全恰好落入原样显示的块中时回退，前文已闭合的代码块不影响后续列表。
    val tail = if (preview != text) generateSequence(document) { it.lastChild }.last() else null
    if (tail is FencedCodeBlock || tail is IndentedCodeBlock || tail is HtmlBlock) {
        answerParser.parse(text)
    } else document
} catch (_: IllegalArgumentException) {
    // 层级或表格超限时仍能读到原始回答。
    null
}

/** 助手正文专用。按累计文本解析，跨分片的列表、表格和行内样式可在下一帧重新识别。 */
@Composable
internal fun MarkdownAnswer(text: String, streaming: Boolean = false) {
    val document = remember(text, streaming) { parseAnswer(text, streaming) }
    if (document == null) Copy(text, size = 16) else Blocks(document)
}

private fun Node.children() = generateSequence(firstChild) { it.next }

@Composable
private fun Blocks(parent: Node, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (block in parent.children()) {
            when (block) {
                is Paragraph -> Text(block.inlineText(), style = TravelTypography.bodyLarge, color = Ink)
                is MdHeading -> {
                    val size = when (block.level) { 1 -> 20; 2 -> 18; else -> 16 }
                    Text(block.inlineText(), style = TravelTypography.titleLarge, color = Ink,
                        fontSize = size.sp, lineHeight = (size + 8).sp)
                }
                is ListBlock -> AnswerList(block)
                is BlockQuote -> Blocks(block, Modifier.drawBehind {
                    drawRect(Mist, size = Size(3.dp.toPx(), size.height))
                }.padding(start = 12.dp))
                is TableBlock -> AnswerTable(block)
                is ThematicBreak -> HorizontalDivider(color = Line)
                is FencedCodeBlock -> CodeBlockText(block.literal)
                is IndentedCodeBlock -> CodeBlockText(block.literal)
                is HtmlBlock -> Copy(block.literal, size = 16)
            }
        }
    }
}

@Composable
private fun AnswerList(list: ListBlock) {
    val start = (list as? OrderedList)?.markerStartNumber
    Column(verticalArrangement = Arrangement.spacedBy(if (list.isTight) 4.dp else 8.dp)) {
        for ((index, item) in list.children().withIndex()) {
            Row {
                Text(if (start == null) "•" else "${start + index}.",
                    Modifier.alignByBaseline().widthIn(min = 16.dp).padding(end = 6.dp),
                    color = Pine, style = TravelTypography.bodyLarge)
                Blocks(item, Modifier.weight(1f).alignByBaseline())
            }
        }
    }
}

@Composable
private fun CodeBlockText(code: String) {
    Text(code.removeSuffix("\n"), Modifier.fillMaxWidth().background(Mist, RoundedCornerShape(10.dp))
        .horizontalScroll(rememberScrollState()).padding(12.dp),
        style = TravelTypography.bodyMedium, color = Ink, fontFamily = FontFamily.Monospace)
}

@Composable
private fun AnswerTable(table: TableBlock) {
    val shape = RoundedCornerShape(10.dp)
    val columns = table.firstChild.firstChild.children().count()
    BoxWithConstraints(Modifier.fillMaxWidth().clip(shape).border(1.dp, Line, shape)) {
        val width = (maxWidth / columns).coerceAtLeast(108.dp)
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            for (row in table.children().flatMap { it.children() }) {
                val header = (row.firstChild as TableCell).isHeader
                if (!header) HorizontalDivider(Modifier.width(width * columns), color = Line)
                Row(if (header) Modifier.background(Mist) else Modifier) {
                    for (cell in row.children().filterIsInstance<TableCell>()) {
                        val align = when (cell.alignment) {
                            TableCell.Alignment.CENTER -> TextAlign.Center
                            TableCell.Alignment.RIGHT -> TextAlign.End
                            else -> TextAlign.Start
                        }
                        Text(cell.inlineText(), Modifier.width(width).padding(horizontal = 10.dp, vertical = 6.dp),
                            color = Ink, style = TravelTypography.bodyMedium, textAlign = align,
                            fontWeight = if (header) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

private val webLinkStyles = TextLinkStyles(
    style = SpanStyle(color = Active, textDecoration = TextDecoration.Underline)
)

private fun Node.inlineText() = buildAnnotatedString { appendChildren(this@inlineText) }

private fun AnnotatedString.Builder.appendChildren(parent: Node) {
    for (node in parent.children()) {
        when (node) {
            is MdText -> append(node.literal)
            is HardLineBreak, is SoftLineBreak -> append('\n')
            is StrongEmphasis -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { appendChildren(node) }
            is Emphasis -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { appendChildren(node) }
            is Code -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Mist)) {
                append(node.literal)
            }
            is MdLink -> {
                val start = length
                appendChildren(node)
                val url = node.destination.toHttpUrlOrNull()
                if (start < length && url != null && url.username.isEmpty() && url.password.isEmpty()) {
                    addLink(LinkAnnotation.Url(url.toString(), webLinkStyles), start, length)
                }
            }
            // 不执行 HTML，不加载图片或向第三方发送请求；图片仅展示替代文字。
            is HtmlInline -> append(node.literal)
            is Image -> appendChildren(node)
        }
    }
}
