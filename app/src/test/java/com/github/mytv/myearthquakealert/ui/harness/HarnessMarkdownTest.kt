package com.github.mytv.myearthquakealert.ui.harness

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HarnessMarkdownTest {

    private val palette = HarnessPalette(
        background = Color(0xFF101419),
        surface = Color(0xFF171C22),
        surfaceHigh = Color(0xFF232A32),
        ink = Color(0xFFE6EDF3),
        muted = Color(0xFF9AA7B4),
        border = Color(0xFF37424D),
        primary = Color(0xFF5FA8E8),
        onPrimary = Color(0xFF0E1217),
        primaryContainer = Color(0xFF1D4A70),
        onPrimaryContainer = Color(0xFFD2E4F7),
        errorContainer = Color(0xFF4B2224),
        onErrorContainer = Color(0xFFFFB4AB),
        ok = Color(0xFF7FD3A0),
        warn = Color(0xFFF2C063),
        error = Color(0xFFFFB4AB),
    )

    @Test
    fun headingsAndParagraphsParse() {
        val blocks = parseHarnessMarkdown("# 标题\n## 二级 ##\n# C#\n\n段落第一行\n段落第二行")
        assertEquals(
            listOf(
                HarnessMdBlock.Heading(1, "标题"),
                HarnessMdBlock.Heading(2, "二级"),
                HarnessMdBlock.Heading(1, "C#"),
                HarnessMdBlock.Paragraph("段落第一行\n段落第二行"),
            ),
            blocks,
        )
    }

    @Test
    fun listsParseWithNestingNumberingAndContinuation() {
        val blocks = parseHarnessMarkdown(
            "- 第一项\n  续行\n  - 嵌套\n- 第二项\n\n1. 甲\n2. 乙",
        )
        assertEquals(
            listOf(
                HarnessMdBlock.ListBlock(
                    listOf(
                        HarnessMdListItem("第一项\n续行", depth = 0, ordered = false, number = 0),
                        HarnessMdListItem("嵌套", depth = 1, ordered = false, number = 0),
                        HarnessMdListItem("第二项", depth = 0, ordered = false, number = 0),
                    ),
                ),
                HarnessMdBlock.ListBlock(
                    listOf(
                        HarnessMdListItem("甲", depth = 0, ordered = true, number = 1),
                        HarnessMdListItem("乙", depth = 0, ordered = true, number = 2),
                    ),
                ),
            ),
            blocks,
        )
    }

    @Test
    fun fencedCodeHandlesLanguageAndUnclosedStreamingFence() {
        val blocks = parseHarnessMarkdown("```kotlin\nval x = 1\n```\n\n```json\n{\"a\": 1}")
        assertEquals(
            listOf(
                HarnessMdBlock.CodeBlock("kotlin", "val x = 1"),
                HarnessMdBlock.CodeBlock("json", "{\"a\": 1}"),
            ),
            blocks,
        )
    }

    @Test
    fun quoteTableAndDividerParse() {
        val blocks = parseHarnessMarkdown(
            "> 引用 **加粗**\n> 第二行\n\n| 名称 | 值 |\n| :--- | ---: |\n| A | 1 |\n| B | 2 |\n\n---",
        )
        assertEquals(
            listOf(
                HarnessMdBlock.Quote(listOf(HarnessMdBlock.Paragraph("引用 **加粗**\n第二行"))),
                HarnessMdBlock.Table(
                    headers = listOf("名称", "值"),
                    rows = listOf(listOf("A", "1"), listOf("B", "2")),
                    aligns = listOf(HarnessMdAlign.START, HarnessMdAlign.END),
                ),
                HarnessMdBlock.Divider,
            ),
            blocks,
        )
    }

    @Test
    fun inlineStylesRenderWithoutLiteralMarkers() {
        val annotated = buildHarnessInline(
            "这是 **重点** 和 `action_intensity` 以及 *斜体* ~~旧~~ [文档](https://example.com/a_(b))",
            palette,
        )
        assertEquals("这是 重点 和 action_intensity 以及 斜体 旧 文档", annotated.text)
        assertNotNull(annotated.spanStyles.firstOrNull {
            annotated.text.substring(it.start, it.end) == "重点" && it.item.fontWeight == FontWeight.Bold
        })
        assertNotNull(annotated.spanStyles.firstOrNull {
            annotated.text.substring(it.start, it.end) == "action_intensity" &&
                it.item.fontFamily == FontFamily.Monospace
        })
        assertNotNull(annotated.spanStyles.firstOrNull {
            annotated.text.substring(it.start, it.end) == "斜体" && it.item.fontStyle == FontStyle.Italic
        })
        assertNotNull(annotated.spanStyles.firstOrNull {
            annotated.text.substring(it.start, it.end) == "旧" &&
                it.item.textDecoration == TextDecoration.LineThrough
        })
        assertNotNull(annotated.spanStyles.firstOrNull {
            annotated.text.substring(it.start, it.end) == "文档" &&
                it.item.textDecoration == TextDecoration.Underline
        })
    }

    @Test
    fun snakeCaseAndEscapedMarkersStayLiteral() {
        assertEquals("action_min_intensity", buildHarnessInline("action_min_intensity", palette).text)
        val escaped = buildHarnessInline("\\*not italic\\*", palette)
        assertEquals("*not italic*", escaped.text)
        assertEquals(0, escaped.spanStyles.size)
        assertEquals("**未闭", buildHarnessInline("**未闭", palette).text)
        assertEquals("foo__bar__", buildHarnessInline("foo__bar__", palette).text)
        assertEquals("粗体", buildHarnessInline("__粗体__", palette).text)
        assertTrue(buildHarnessInline("__粗体__", palette).spanStyles.any { it.item.fontWeight == FontWeight.Bold })
    }
}
