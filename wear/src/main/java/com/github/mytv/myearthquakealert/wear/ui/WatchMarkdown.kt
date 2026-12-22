package com.github.mytv.myearthquakealert.wear.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import com.github.mytv.myearthquakealert.wear.ui.theme.WatchColors

private val WATCH_FENCE = Regex("^\\s*(`{3,}|~{3,}).*$")
private val WATCH_HEADING = Regex("^\\s{0,3}#{1,6}\\s+(.*?)\\s*#*\\s*$")
private val WATCH_QUOTE = Regex("^\\s*>\\s?(.*)$")
private val WATCH_BULLET = Regex("^(\\s*)[-*+]\\s+(.*)$")
private val WATCH_HR = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")
private val WATCH_TABLE_SEPARATOR = Regex("^:?-{2,}:?$")
private val WATCH_ESCAPABLE = "\\`*_{}[]()#+-.!|>~"

internal fun buildWatchMarkdown(source: String): AnnotatedString {
    val rawLines = source.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    val lines = mutableListOf<WatchMdLine>()
    var inFence = false
    rawLines.forEach { raw ->
        val trimmed = raw.trim()
        if (WATCH_FENCE.matches(raw)) {
            inFence = !inFence
            return@forEach
        }
        if (inFence) {
            lines += WatchMdLine(raw.trimEnd(), WatchMdLineKind.CODE)
            return@forEach
        }
        if (trimmed.isEmpty()) {
            if (lines.isNotEmpty() && lines.last().kind != WatchMdLineKind.BLANK) {
                lines += WatchMdLine("", WatchMdLineKind.BLANK)
            }
            return@forEach
        }
        val tableCells = watchTableCells(trimmed)
        if (tableCells != null && tableCells.isNotEmpty() &&
            tableCells.all { WATCH_TABLE_SEPARATOR.matches(it) }
        ) {
            return@forEach
        }
        if (tableCells != null && tableCells.size >= 2) {
            lines += WatchMdLine(tableCells.joinToString("  │  "), WatchMdLineKind.TEXT)
            return@forEach
        }
        if (WATCH_HR.matches(raw)) {
            lines += WatchMdLine("────────────", WatchMdLineKind.RULE)
            return@forEach
        }
        WATCH_HEADING.matchEntire(raw)?.let { match ->
            lines += WatchMdLine(match.groupValues[1], WatchMdLineKind.HEADING)
            return@forEach
        }
        WATCH_QUOTE.matchEntire(raw)?.let { match ->
            lines += WatchMdLine(match.groupValues[1], WatchMdLineKind.QUOTE)
            return@forEach
        }
        WATCH_BULLET.matchEntire(raw)?.let { match ->
            val indent = match.groupValues[1].replace("\t", "  ")
            lines += WatchMdLine("$indent• ${match.groupValues[2]}", WatchMdLineKind.TEXT)
            return@forEach
        }
        lines += WatchMdLine(raw.trimEnd(), WatchMdLineKind.TEXT)
    }
    while (lines.isNotEmpty() && lines.last().kind == WatchMdLineKind.BLANK) lines.removeAt(lines.lastIndex)

    return buildAnnotatedString {
        lines.forEachIndexed { index, line ->
            if (index > 0) append('\n')
            when (line.kind) {
                WatchMdLineKind.HEADING -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    appendWatchInline(line.text)
                }
                WatchMdLineKind.CODE -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) {
                    append(line.text)
                }
                WatchMdLineKind.QUOTE -> withStyle(SpanStyle(color = WatchColors.Sub)) {
                    append("│ ")
                    appendWatchInline(line.text)
                }
                WatchMdLineKind.RULE -> withStyle(SpanStyle(color = WatchColors.Sub)) { append(line.text) }
                WatchMdLineKind.TEXT, WatchMdLineKind.BLANK -> appendWatchInline(line.text)
            }
        }
    }
}

private enum class WatchMdLineKind { TEXT, HEADING, QUOTE, CODE, RULE, BLANK }

private data class WatchMdLine(val text: String, val kind: WatchMdLineKind)

private fun watchTableCells(line: String): List<String>? {
    if (!line.contains('|')) return null
    val cells = line.removePrefix("|").removeSuffix("|").split('|').map { it.trim() }
    return cells.takeIf { it.isNotEmpty() && it.any { cell -> cell.isNotEmpty() } }
}

private fun AnnotatedString.Builder.appendWatchInline(src: String) {
    val len = src.length
    var i = 0
    while (i < len) {
        val c = src[i]
        when {
            c == '\\' && i + 1 < len && src[i + 1] in WATCH_ESCAPABLE -> {
                append(src[i + 1])
                i += 2
            }
            c == '`' -> {
                var run = 0
                while (i + run < len && src[i + run] == '`') run++
                val close = findWatchBacktickClose(src, i + run, run)
                if (close >= 0) {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = WatchColors.Chip,
                            color = WatchColors.Text,
                        ),
                    ) { append(src.substring(i + run, close)) }
                    i = close + run
                } else {
                    append(src, i, i + run)
                    i += run
                }
            }
            src.startsWith("**", i) && i + 2 < len && !src[i + 2].isWhitespace() -> {
                val close = findWatchMarkerClose(src, "**", i + 2, null)
                if (close > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        appendWatchInline(src.substring(i + 2, close))
                    }
                    i = close + 2
                } else {
                    append("**")
                    i += 2
                }
            }
            src.startsWith("__", i) && i + 2 < len && !src[i + 2].isWhitespace() &&
                (i == 0 || !src[i - 1].isLetterOrDigit()) -> {
                val close = findWatchMarkerClose(src, "__", i + 2) { idx ->
                    idx + 2 >= len || !src[idx + 2].isLetterOrDigit()
                }
                if (close > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        appendWatchInline(src.substring(i + 2, close))
                    }
                    i = close + 2
                } else {
                    append("__")
                    i += 2
                }
            }
            src.startsWith("~~", i) && i + 2 < len && !src[i + 2].isWhitespace() -> {
                val close = findWatchMarkerClose(src, "~~", i + 2, null)
                if (close > i + 2) {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        appendWatchInline(src.substring(i + 2, close))
                    }
                    i = close + 2
                } else {
                    append("~~")
                    i += 2
                }
            }
            c == '*' && i + 1 < len && !src[i + 1].isWhitespace() && src[i + 1] != '*' -> {
                val close = findWatchSingleClose(src, '*', i + 1)
                if (close > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        appendWatchInline(src.substring(i + 1, close))
                    }
                    i = close + 1
                } else {
                    append('*')
                    i++
                }
            }
            c == '_' && i + 1 < len && !src[i + 1].isWhitespace() && src[i + 1] != '_' &&
                (i == 0 || !src[i - 1].isLetterOrDigit()) -> {
                val close = findWatchSingleClose(src, '_', i + 1)
                if (close > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        appendWatchInline(src.substring(i + 1, close))
                    }
                    i = close + 1
                } else {
                    append('_')
                    i++
                }
            }
            c == '[' -> {
                val link = parseWatchLink(src, i)
                if (link != null) {
                    withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) {
                        appendWatchInline(link.first)
                    }
                    i = link.second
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

private fun findWatchBacktickClose(src: String, from: Int, run: Int): Int {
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

private fun findWatchMarkerClose(src: String, marker: String, from: Int, extra: ((Int) -> Boolean)?): Int {
    var idx = src.indexOf(marker, from)
    while (idx >= 0) {
        if (watchEscaped(src, idx)) {
            idx = src.indexOf(marker, idx + 1)
            continue
        }
        if (idx > from && !src[idx - 1].isWhitespace() && (extra == null || extra(idx))) return idx
        idx = src.indexOf(marker, idx + 1)
    }
    return -1
}

private fun findWatchSingleClose(src: String, marker: Char, from: Int): Int {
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
        if (!watchEscaped(src, idx) && prevOk && nextOk && boundaryOk) return idx
        idx = src.indexOf(marker, idx + 1)
    }
    return -1
}

private fun watchEscaped(src: String, index: Int): Boolean {
    var backslashes = 0
    var i = index - 1
    while (i >= 0 && src[i] == '\\') {
        backslashes++
        i--
    }
    return backslashes % 2 == 1
}

private fun parseWatchLink(src: String, start: Int): Pair<String, Int>? {
    var i = start + 1
    var brackets = 1
    while (i < src.length) {
        when (src[i]) {
            '\\' -> i += 1
            '[' -> brackets++
            ']' -> {
                brackets--
                if (brackets == 0) break
            }
        }
        i++
    }
    if (i >= src.length || i + 1 >= src.length || src[i + 1] != '(') return null
    val closeBracket = i
    var j = closeBracket + 2
    var parens = 1
    while (j < src.length && parens > 0) {
        when (src[j]) {
            '\\' -> j += 1
            '(' -> parens++
            ')' -> parens--
        }
        if (parens == 0) break
        j++
    }
    if (j >= src.length) return null
    val label = src.substring(start + 1, closeBracket)
    val url = src.substring(closeBracket + 2, j).trim()
    if (label.isEmpty() && url.isEmpty()) return null
    return label.ifEmpty { url } to (j + 1)
}
