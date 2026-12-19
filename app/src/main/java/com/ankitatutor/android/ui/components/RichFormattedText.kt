package com.ankitatutor.android.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.ankitatutor.android.ui.theme.TutorTheme

private sealed class RichBlock {
    data class Heading(val level: Int, val text: String) : RichBlock()
    data class Code(val lang: String, val code: String) : RichBlock()
    data class Paragraph(val text: String) : RichBlock()
}

/**
 * Native Jetpack Compose Markdown + LaTeX math symbol renderer.
 * Converts `$O(n \log n)$`, `$O(n^2)$`, `\le`, `\ge`, `\to`, `**bold**`, `` `code` ``,
 * headings, bullets, and fenced code blocks into crisp Material 3 typography with zero raw symbols.
 */
@Composable
fun RichFormattedText(
    raw: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    baseStyle: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    val primary = MaterialTheme.colorScheme.primary
    val codeBg = TutorTheme.colors.codeBg
    val codeInk = TutorTheme.colors.codeInk
    val inlineCodeBg = TutorTheme.colors.surface2

    val blocks = remember(raw) { parseRichBlocks(raw) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is RichBlock.Heading -> {
                    val headingStyle = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    Text(
                        text = buildInlineAnnotated(
                            cleanMath(block.text),
                            primary = primary,
                            inlineCodeBg = inlineCodeBg,
                        ),
                        style = headingStyle,
                        color = primary,
                    )
                }
                is RichBlock.Code -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = codeBg,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp),
                        ) {
                            if (block.lang.isNotBlank()) {
                                Text(
                                    text = block.lang.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF4ADEB8),
                                    modifier = Modifier.padding(bottom = 6.dp),
                                )
                            }
                            Text(
                                text = block.code,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                color = codeInk,
                            )
                        }
                    }
                }
                is RichBlock.Paragraph -> {
                    Text(
                        text = buildInlineAnnotated(
                            cleanMath(block.text),
                            primary = primary,
                            inlineCodeBg = inlineCodeBg,
                        ),
                        style = baseStyle,
                        color = textColor,
                    )
                }
            }
        }
    }
}

private fun parseRichBlocks(raw: String): List<RichBlock> {
    val result = mutableListOf<RichBlock>()
    val lines = raw.replace("\r\n", "\n").split("\n")
    var i = 0
    val paraBuf = StringBuilder()

    fun flushPara() {
        val txt = paraBuf.toString().trim()
        if (txt.isNotEmpty()) result.add(RichBlock.Paragraph(txt))
        paraBuf.clear()
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()
        if (trimmed.startsWith("```")) {
            flushPara()
            val lang = trimmed.removePrefix("```").trim()
            val codeBuf = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                if (codeBuf.isNotEmpty()) codeBuf.append('\n')
                codeBuf.append(lines[i])
                i++
            }
            result.add(RichBlock.Code(lang, codeBuf.toString()))
            i++
            continue
        }
        val headingMatch = Regex("^(#{1,4})\\s+(.+)$").find(trimmed)
        if (headingMatch != null) {
            flushPara()
            result.add(RichBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2].trim()))
            i++
            continue
        }
        if (trimmed.isEmpty()) {
            flushPara()
            i++
            continue
        }
        val normalizedLine = when {
            trimmed.startsWith("- ") -> "• " + trimmed.removePrefix("- ")
            trimmed.startsWith("* ") -> "• " + trimmed.removePrefix("* ")
            else -> line
        }
        if (paraBuf.isNotEmpty()) paraBuf.append('\n')
        paraBuf.append(normalizedLine)
        i++
    }
    flushPara()
    return result
}

internal fun cleanMath(input: String): String {
    var s = input
    // Unwrap display & inline LaTeX delimiters (protecting currency amounts like $500 to $50)
    s = s.replace(Regex("""\$\$([\s\S]*?)\$\$""")) { it.groupValues[1].trim() }
    s = s.replace(Regex("""\\\[([\s\S]*?)\\\]""")) { it.groupValues[1].trim() }
    s = s.replace(Regex("""\\\((.*?)\\\)""")) { it.groupValues[1].trim() }
    s = s.replace(Regex("""\$(?!\d[\d,.]*(?:\s|/|[kKmMbB]\b))([^$\n]+?)\$""")) { it.groupValues[1].trim() }

    // Unwrap \text{...}, \mathrm{...}, \mathbf{...} completely (including matching closing brace!)
    s = s.replace(Regex("""\\(?:text|mathrm|mathbf|operatorname)\{([^}]+)\}""")) { it.groupValues[1] }

    // LaTeX operators & math symbols -> crisp Unicode
    val replacements = listOf(
        """\log""" to "log",
        """\ln""" to "ln",
        """\min""" to "min",
        """\max""" to "max",
        """\leq""" to "≤",
        """\le""" to "≤",
        """\geq""" to "≥",
        """\ge""" to "≥",
        """\neq""" to "≠",
        """\ne""" to "≠",
        """\approx""" to "≈",
        """\rightarrow""" to "→",
        """\to""" to "→",
        """\leftarrow""" to "←",
        """\leftrightarrow""" to "↔",
        """\Rightarrow""" to "⇒",
        """\times""" to "×",
        """\cdot""" to "·",
        """\infty""" to "∞",
        """\Omega""" to "Ω",
        """\Theta""" to "Θ",
        """\sum""" to "∑",
        """\sqrt""" to "√",
        """\pm""" to "±",
        """\left""" to "",
        """\right""" to "",
    )
    for ((k, v) in replacements) {
        s = s.replace(k, v)
    }
    s = s.replace(Regex("""\\frac\{([^}]+)\}\{([^}]+)\}""")) { "(${it.groupValues[1]})/(${it.groupValues[2]})" }
    s = s.replace(Regex("""\^\{?2\}?"""), "²")
    s = s.replace(Regex("""\^\{?3\}?"""), "³")
    s = s.replace(Regex("""\^\{?n\}?"""), "ⁿ")
    s = s.replace(Regex("""\^\{([^}]+)\}""")) { "^${it.groupValues[1]}" }
    s = s.replace(Regex("""_\{([^}]+)\}""")) { "[${it.groupValues[1]}]" }
    // Clean stray braces left from \text{...}
    s = s.replace(Regex("""\\([a-zA-Z]+)""")) { it.groupValues[1] }
    return s
}

private fun buildInlineAnnotated(
    text: String,
    primary: Color,
    inlineCodeBg: Color,
): AnnotatedString = buildAnnotatedString {
    val tokenRegex = Regex("""(\*\*[^*\n]+\*\*|`[^`\n]+`|\*[^*\n]+\*)""")
    var cursor = 0
    for (match in tokenRegex.findAll(text)) {
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }
        val tok = match.value
        when {
            tok.startsWith("**") && tok.endsWith("**") && tok.length > 4 -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(tok.substring(2, tok.length - 2))
                }
            }
            tok.startsWith("`") && tok.endsWith("`") && tok.length > 2 -> {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = primary,
                        background = inlineCodeBg,
                    ),
                ) {
                    append(" ${tok.substring(1, tok.length - 1)} ")
                }
            }
            tok.startsWith("*") && tok.endsWith("*") && tok.length > 2 -> {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(tok.substring(1, tok.length - 1))
                }
            }
            else -> append(tok)
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}
