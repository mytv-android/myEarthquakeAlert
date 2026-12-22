package com.github.mytv.myearthquakealert.ui.harness

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal sealed interface HarnessMdBlock {
    data class Heading(val level: Int, val text: String) : HarnessMdBlock
    data class Paragraph(val text: String) : HarnessMdBlock
    data class ListBlock(val items: List<HarnessMdListItem>) : HarnessMdBlock
    data class CodeBlock(val language: String, val code: String) : HarnessMdBlock
    data class Quote(val blocks: List<HarnessMdBlock>) : HarnessMdBlock
    data class Table(
        val headers: List<String>,
        val rows: List<List<String>>,
        val aligns: List<HarnessMdAlign>,
    ) : HarnessMdBlock

    data object Divider : HarnessMdBlock
}

internal data class HarnessMdListItem(
    val text: String,
    val depth: Int,
    val ordered: Boolean,
    val number: Int,
)

internal enum class HarnessMdAlign { START, CENTER, END }

private val FENCE_OPEN = Regex("^ {0,3}(`{3,}|~{3,})(.*)$")
private val HEADING = Regex("^ {0,3}(#{1,6})(?:[ \\t]+(.*))?$")
private val TRAILING_HASHES = Regex("[ \\t]+#+[ \\t]*$")
private val HR = Regex("^ {0,3}(?:(?:-[ \\t]*){3,}|(?:\\*[ \\t]*){3,}|(?:_[ \\t]*){3,})$")
private val QUOTE = Regex("^ {0,3}>[ \\t]?(.*)$")
private val LIST_ITEM = Regex("^([ \\t]*)([-*+]|(\\d{1,9})[.)])[ \\t]+(.*)$")
private val TABLE_SEPARATOR = Regex("^:?-{3,}:?$")
private const val ESCAPABLE = "\\`*_{}[]()#+-.!|>~"

internal fun parseHarnessMarkdown(source: String): List<HarnessMdBlock> {
    val lines = source.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    val blocks = mutableListOf<HarnessMdBlock>()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        if (line.isBlank()) {
            i++
            continue
        }
        val fence = FENCE_OPEN.matchEntire(line)
        if (fence != null) {
            val marker = fence.groupValues[1]
            val language = fence.groupValues[2].trim()
            val fenceChar = marker[0]
            val code = mutableListOf<String>()
            i++
            while (i < lines.size && !isFenceClose(lines[i], fenceChar, marker.length)) {
                code.add(lines[i])
                i++
            }
            if (i < lines.size) i++
            blocks += HarnessMdBlock.CodeBlock(language, code.joinToString("\n"))
            continue
        }
        val heading = HEADING.matchEntire(line)
        if (heading != null) {
            val level = heading.groupValues[1].length
            val text = heading.groupValues[2].replace(TRAILING_HASHES, "").trim()
            blocks += HarnessMdBlock.Heading(level, text)
            i++
            continue
        }
        if (HR.matches(line)) {
            blocks += HarnessMdBlock.Divider
            i++
            continue
        }
        if (QUOTE.matches(line)) {
            val inner = mutableListOf<String>()
            while (i < lines.size) {
                val match = QUOTE.matchEntire(lines[i]) ?: break
                inner += match.groupValues[1]
                i++
            }
            blocks += HarnessMdBlock.Quote(parseHarnessMarkdown(inner.joinToString("\n")))
            continue
        }
        if (isTableStart(lines, i)) {
            val headers = splitTableRow(lines[i])
            val separators = splitTableRow(lines[i + 1])
            val aligns = separators.map { cell ->
                val left = cell.startsWith(":")
                val right = cell.endsWith(":")
                when {
                    left && right -> HarnessMdAlign.CENTER
                    right -> HarnessMdAlign.END
                    else -> HarnessMdAlign.START
                }
            }
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size) {
                val rowLine = lines[i]
                if (rowLine.isBlank() || !rowLine.contains('|')) break
                val cells = splitTableRow(rowLine)
                rows += List(headers.size) { index -> cells.getOrElse(index) { "" } }
                i++
            }
            blocks += HarnessMdBlock.Table(headers, rows, aligns)
            continue
        }
        if (LIST_ITEM.matches(line)) {
            val items = mutableListOf<HarnessMdListItem>()
            while (i < lines.size) {
                val current = lines[i]
                val match = LIST_ITEM.matchEntire(current)
                if (match != null) {
                    val indent = match.groupValues[1].replace("\t", "  ").length
                    val marker = match.groupValues[2]
                    val ordered = marker != "-" && marker != "*" && marker != "+"
                    val number = if (match.groupValues[3].isNotEmpty()) {
                        match.groupValues[3].toIntOrNull() ?: 1
                    } else {
                        0
                    }
                    items += HarnessMdListItem(
                        text = match.groupValues[4].trim(),
                        depth = (indent / 2).coerceIn(0, 4),
                        ordered = ordered,
                        number = number,
                    )
                    i++
                } else if (current.isNotBlank() && current.first().let { it == ' ' || it == '\t' } &&
                    items.isNotEmpty() && !isBlockStart(lines, i)
                ) {
                    val last = items.removeAt(items.lastIndex)
                    items += last.copy(text = last.text + "\n" + current.trim())
                    i++
                } else {
                    break
                }
            }
            blocks += HarnessMdBlock.ListBlock(items)
            continue
        }
        val paragraph = mutableListOf<String>()
        while (i < lines.size) {
            val current = lines[i]
            if (current.isBlank()) break
            if (paragraph.isNotEmpty() && isBlockStart(lines, i)) break
            paragraph += current
            i++
        }
        if (paragraph.isNotEmpty()) {
            blocks += HarnessMdBlock.Paragraph(paragraph.joinToString("\n"))
        }
    }
    return blocks
}

private fun isFenceClose(line: String, fenceChar: Char, minLength: Int): Boolean {
    val trimmed = line.trimStart(' ')
    if (line.length - trimmed.length > 3) return false
    var count = 0
    while (count < trimmed.length && trimmed[count] == fenceChar) count++
    return count >= minLength && trimmed.substring(count).isBlank()
}

private fun isTableStart(lines: List<String>, index: Int): Boolean {
    if (index + 1 >= lines.size) return false
    val header = lines[index]
    val separator = lines[index + 1]
    if (!header.contains('|') || !separator.contains('|')) return false
    val headers = splitTableRow(header)
    val separators = splitTableRow(separator)
    return headers.isNotEmpty() && headers.size == separators.size &&
        separators.all { TABLE_SEPARATOR.matches(it.trim()) }
}

private fun isBlockStart(lines: List<String>, index: Int): Boolean {
    val line = lines[index]
    if (line.isBlank()) return true
    if (FENCE_OPEN.matches(line) || HEADING.matches(line) || HR.matches(line) ||
        QUOTE.matches(line) || LIST_ITEM.matches(line)
    ) {
        return true
    }
    return isTableStart(lines, index)
}

private fun splitTableRow(line: String): List<String> {
    val cells = mutableListOf<String>()
    val cell = StringBuilder()
    var i = 0
    while (i < line.length) {
        val c = line[i]
        if (c == '\\' && i + 1 < line.length && line[i + 1] == '|') {
            cell.append('|')
            i += 2
            continue
        }
        if (c == '|') {
            cells.add(cell.toString())
            cell.clear()
            i++
            continue
        }
        cell.append(c)
        i++
    }
    cells.add(cell.toString())
    var start = 0
    var end = cells.size
    if (line.trimStart().startsWith("|") && cells.first().isBlank()) start = 1
    if (end > start && line.trimEnd().endsWith("|") && cells.last().isBlank()) end -= 1
    return cells.subList(start, end).map { it.trim() }
}

private data class ParsedMarkdownLink(val label: String, val url: String, val end: Int)

internal fun buildHarnessInline(text: String, palette: HarnessPalette): AnnotatedString = buildAnnotatedString {
    appendHarnessInline(text, palette, palette.primary.copy(alpha = 0.12f), palette.primary)
}

private fun AnnotatedString.Builder.appendHarnessInline(
    src: String,
    palette: HarnessPalette,
    codeBackground: Color,
    linkColor: Color,
) {
    val len = src.length
    var i = 0
    while (i < len) {
        val c = src[i]
        when {
            c == '\\' && i + 1 < len && src[i + 1] in ESCAPABLE -> {
                append(src[i + 1])
                i += 2
            }
            c == '`' -> {
                var run = 0
                while (i + run < len && src[i + run] == '`') run++
                val close = findBacktickClose(src, i + run, run)
                if (close >= 0) {
                    var content = src.substring(i + run, close)
                    if (content.length >= 2 && content.startsWith(' ') && content.endsWith(' ') &&
                        content.any { it != ' ' }
                    ) {
                        content = content.substring(1, content.length - 1)
                    }
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeBackground,
                            color = palette.ink,
                        ),
                    ) { append(content) }
                    i = close + run
                } else {
                    append(src, i, i + run)
                    i += run
                }
            }
            src.startsWith("**", i) && i + 2 < len && !src[i + 2].isWhitespace() -> {
                val close = findClosingMarker(src, "**", i + 2, null)
                if (close > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        appendHarnessInline(src.substring(i + 2, close), palette, codeBackground, linkColor)
                    }
                    i = close + 2
                } else {
                    append("**")
                    i += 2
                }
            }
            src.startsWith("__", i) && i + 2 < len && !src[i + 2].isWhitespace() &&
                (i == 0 || !src[i - 1].isLetterOrDigit()) -> {
                val close = findClosingMarker(src, "__", i + 2) { idx ->
                    idx + 2 >= len || !src[idx + 2].isLetterOrDigit()
                }
                if (close > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        appendHarnessInline(src.substring(i + 2, close), palette, codeBackground, linkColor)
                    }
                    i = close + 2
                } else {
                    append("__")
                    i += 2
                }
            }
            src.startsWith("~~", i) && i + 2 < len && !src[i + 2].isWhitespace() -> {
                val close = findClosingMarker(src, "~~", i + 2, null)
                if (close > i + 2) {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        appendHarnessInline(src.substring(i + 2, close), palette, codeBackground, linkColor)
                    }
                    i = close + 2
                } else {
                    append("~~")
                    i += 2
                }
            }
            c == '*' && i + 1 < len && !src[i + 1].isWhitespace() && src[i + 1] != '*' -> {
                val close = findSingleMarkerClose(src, '*', i + 1)
                if (close > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        appendHarnessInline(src.substring(i + 1, close), palette, codeBackground, linkColor)
                    }
                    i = close + 1
                } else {
                    append('*')
                    i++
                }
            }
            c == '_' && i + 1 < len && !src[i + 1].isWhitespace() && src[i + 1] != '_' &&
                (i == 0 || !src[i - 1].isLetterOrDigit()) -> {
                val close = findSingleMarkerClose(src, '_', i + 1)
                if (close > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        appendHarnessInline(src.substring(i + 1, close), palette, codeBackground, linkColor)
                    }
                    i = close + 1
                } else {
                    append('_')
                    i++
                }
            }
            c == '[' -> {
                val link = parseMarkdownLink(src, i)
                if (link != null) {
                    withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
                        appendHarnessInline(link.label, palette, codeBackground, linkColor)
                    }
                    i = link.end
                } else {
                    append('[')
                    i++
                }
            }
            else -> {
                append(c)
                i++
            }
        }
    }
}

private fun findBacktickClose(src: String, from: Int, run: Int): Int {
    val marker = "`".repeat(run)
    var idx = src.indexOf(marker, from)
    while (idx >= 0) {
        val beforeOk = idx == 0 || src[idx - 1] != '`'
        val after = idx + run
        val afterOk = after >= src.length || src[after] != '`'
        if (beforeOk && afterOk) return idx
        idx = src.indexOf(marker, idx + 1)
    }
    return -1
}

private fun findClosingMarker(
    src: String,
    marker: String,
    from: Int,
    extra: ((Int) -> Boolean)?,
): Int {
    var idx = src.indexOf(marker, from)
    while (idx >= 0) {
        if (!isEscaped(src, idx) && idx > from && !src[idx - 1].isWhitespace() &&
            (extra == null || extra(idx))
        ) {
            return idx
        }
        idx = src.indexOf(marker, idx + 1)
    }
    return -1
}

private fun findSingleMarkerClose(src: String, marker: Char, from: Int): Int {
    var idx = src.indexOf(marker, from)
    while (idx >= 0) {
        val prevOk = idx > from && !src[idx - 1].isWhitespace() && src[idx - 1] != marker
        val nextOk = idx + 1 >= src.length || src[idx + 1] != marker
        val boundaryOk = if (marker == '_') {
            (idx + 1 >= src.length || !src[idx + 1].isLetterOrDigit()) &&
                (idx == 0 || !src[idx - 1].isLetterOrDigit())
        } else {
            true
        }
        if (!isEscaped(src, idx) && prevOk && nextOk && boundaryOk) return idx
        idx = src.indexOf(marker, idx + 1)
    }
    return -1
}

private fun isEscaped(src: String, index: Int): Boolean {
    var backslashes = 0
    var i = index - 1
    while (i >= 0 && src[i] == '\\') {
        backslashes++
        i--
    }
    return backslashes % 2 == 1
}

private fun parseMarkdownLink(src: String, start: Int): ParsedMarkdownLink? {
    if (start >= src.length || src[start] != '[') return null
    var i = start + 1
    var brackets = 1
    while (i < src.length) {
        val c = src[i]
        if (c == '\\') {
            i += 2
            continue
        }
        if (c == '[') {
            brackets++
        } else if (c == ']') {
            brackets--
            if (brackets == 0) break
        }
        i++
    }
    if (i >= src.length || i + 1 >= src.length || src[i + 1] != '(') return null
    val closeBracket = i
    var j = closeBracket + 2
    var parens = 1
    while (j < src.length && parens > 0) {
        val c = src[j]
        if (c == '\\') {
            j += 2
            continue
        }
        if (c == '(') {
            parens++
        } else if (c == ')') {
            parens--
            if (parens == 0) break
        }
        j++
    }
    if (j >= src.length) return null
    val label = src.substring(start + 1, closeBracket)
    val url = src.substring(closeBracket + 2, j).trim()
    if (label.isEmpty() && url.isEmpty()) return null
    return ParsedMarkdownLink(label.ifEmpty { url }, url, j + 1)
}

@Composable
fun HarnessMarkdown(
    text: String,
    color: Color,
    style: TextStyle,
    palette: HarnessPalette,
    tv: Boolean,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(text) { parseHarnessMarkdown(text) }
    HarnessMarkdownBlocks(blocks, palette, tv, style, color, modifier)
}

@Composable
private fun HarnessMarkdownBlocks(
    blocks: List<HarnessMdBlock>,
    palette: HarnessPalette,
    tv: Boolean,
    baseStyle: TextStyle,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (tv) 12.dp else 8.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is HarnessMdBlock.Heading -> {
                    val factor = when (block.level) {
                        1 -> 1.5f
                        2 -> 1.36f
                        3 -> 1.23f
                        4 -> 1.13f
                        5 -> 1.05f
                        else -> 0.98f
                    }
                    MarkdownInlineText(
                        text = block.text,
                        color = contentColor,
                        style = scaledStyle(baseStyle, factor, FontWeight.Bold),
                        palette = palette,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = if (block.level <= 2) (if (tv) 6.dp else 4.dp) else 0.dp),
                    )
                }
                is HarnessMdBlock.Paragraph -> MarkdownInlineText(
                    text = block.text,
                    color = contentColor,
                    style = baseStyle,
                    palette = palette,
                    modifier = Modifier.fillMaxWidth(),
                )
                is HarnessMdBlock.ListBlock -> Column(
                    verticalArrangement = Arrangement.spacedBy(if (tv) 6.dp else 3.dp),
                ) {
                    block.items.forEach { item ->
                        val indent = (item.depth * (if (tv) 22 else 16)).dp
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = indent),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(if (tv) 8.dp else 6.dp),
                        ) {
                            Text(
                                text = if (item.ordered) "${item.number}." else "•",
                                color = palette.muted,
                                style = baseStyle.copy(
                                    fontWeight = if (item.ordered) FontWeight.Medium else FontWeight.Normal,
                                ),
                                modifier = Modifier.widthIn(min = if (item.ordered) 24.dp else 12.dp),
                            )
                            MarkdownInlineText(
                                text = item.text,
                                color = contentColor,
                                style = baseStyle,
                                palette = palette,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                is HarnessMdBlock.CodeBlock -> {
                    val codeStyle = scaledStyle(baseStyle, 0.88f, FontWeight.Normal).copy(
                        fontFamily = FontFamily.Monospace,
                    )
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surfaceHigh)
                            .border(1.dp, palette.border, RoundedCornerShape(10.dp)),
                    ) {
                        if (block.language.isNotBlank()) {
                            Text(
                                text = block.language,
                                color = palette.muted,
                                style = scaledStyle(baseStyle, 0.72f, FontWeight.Medium),
                                modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 2.dp),
                            )
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(10.dp),
                        ) {
                            Text(
                                text = block.code.ifEmpty { " " },
                                color = palette.ink,
                                style = codeStyle,
                                softWrap = false,
                            )
                        }
                    }
                }
                is HarnessMdBlock.Quote -> Row(
                    Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surfaceHigh),
                ) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(palette.primary.copy(alpha = 0.7f)),
                    )
                    HarnessMarkdownBlocks(
                        blocks = block.blocks,
                        palette = palette,
                        tv = tv,
                        baseStyle = scaledStyle(baseStyle, 0.95f),
                        contentColor = palette.muted,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
                is HarnessMdBlock.Table -> {
                    val shape = RoundedCornerShape(10.dp)
                    val cellStyle = scaledStyle(baseStyle, 0.86f)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .border(1.dp, palette.border, shape),
                    ) {
                        MarkdownTableRow(
                            cells = block.headers,
                            aligns = block.aligns,
                            header = true,
                            palette = palette,
                            contentColor = contentColor,
                            cellStyle = cellStyle,
                        )
                        block.rows.forEach { row ->
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(palette.border),
                            )
                            MarkdownTableRow(
                                cells = row,
                                aligns = block.aligns,
                                header = false,
                                palette = palette,
                                contentColor = contentColor,
                                cellStyle = cellStyle,
                            )
                        }
                    }
                }
                HarnessMdBlock.Divider -> Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .height(1.dp)
                        .background(palette.border),
                )
            }
        }
    }
}

@Composable
private fun MarkdownTableRow(
    cells: List<String>,
    aligns: List<HarnessMdAlign>,
    header: Boolean,
    palette: HarnessPalette,
    contentColor: Color,
    cellStyle: TextStyle,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (header) palette.surfaceHigh else Color.Transparent),
        verticalAlignment = Alignment.Top,
    ) {
        cells.forEachIndexed { index, cell ->
            val align = when (aligns.getOrNull(index) ?: HarnessMdAlign.START) {
                HarnessMdAlign.START -> TextAlign.Start
                HarnessMdAlign.CENTER -> TextAlign.Center
                HarnessMdAlign.END -> TextAlign.End
            }
            MarkdownInlineText(
                text = cell,
                color = contentColor,
                style = if (header) cellStyle.copy(fontWeight = FontWeight.Bold) else cellStyle,
                palette = palette,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 6.dp),
                textAlign = align,
            )
        }
    }
}

@Composable
private fun MarkdownInlineText(
    text: String,
    color: Color,
    style: TextStyle,
    palette: HarnessPalette,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
) {
    val annotated = remember(text, palette) { buildHarnessInline(text, palette) }
    Text(
        text = annotated,
        color = color,
        style = style,
        modifier = modifier,
        textAlign = textAlign,
    )
}

private fun scaledStyle(
    base: TextStyle,
    factor: Float,
    weight: FontWeight? = null,
): TextStyle {
    val baseSize = base.fontSize.value.takeIf { it.isFinite() && it > 0f } ?: 16f
    val size = baseSize * factor
    return base.copy(
        fontSize = size.sp,
        lineHeight = (size * 1.4f).sp,
        fontWeight = weight ?: base.fontWeight,
    )
}
