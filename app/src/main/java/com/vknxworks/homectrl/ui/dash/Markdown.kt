package com.vknxworks.homectrl.ui.dash

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.vknxworks.homectrl.ui.theme.CtrlColors

/** Markdown blocks: headings, paragraphs, list items, quotes, rules (what dashboards' markdown cards use). */
sealed class MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock()
    data class Para(val text: String) : MdBlock()
    data class Item(val text: String, val ordered: String?) : MdBlock()
    data class Quote(val text: String) : MdBlock()
    data object Rule : MdBlock()
}

object Md {
    /** HTML tags dashboards use, turned into Markdown or dropped (<ha-icon>, <br>, <b>, <center>). */
    fun clean(s: String): String = s
        .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("</?(b|strong)>", RegexOption.IGNORE_CASE), "**")
        .replace(Regex("</?(i|em)>", RegexOption.IGNORE_CASE), "*")
        .replace(Regex("<ha-icon[^>]*>(</ha-icon>)?", RegexOption.IGNORE_CASE), "")
        .replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")

    fun blocks(md: String): List<MdBlock> {
        val out = mutableListOf<MdBlock>()
        val para = StringBuilder()
        fun flush() {
            if (para.isNotBlank()) out += MdBlock.Para(para.toString().trim())
            para.clear()
        }
        for (raw in clean(md).lines()) {
            val line = raw.trimEnd()
            val t = line.trimStart()
            when {
                t.isEmpty() -> flush()
                t.startsWith("#") -> {
                    flush()
                    val level = t.takeWhile { it == '#' }.length.coerceAtMost(6)
                    out += MdBlock.Heading(level, t.drop(level).trim())
                }
                t == "---" || t == "***" || t == "___" -> {
                    flush()
                    out += MdBlock.Rule
                }
                t.startsWith("- ") || t.startsWith("* ") || t.startsWith("+ ") -> {
                    flush()
                    out += MdBlock.Item(t.drop(2), null)
                }
                Regex("^\\d+[.)] ").containsMatchIn(t) -> {
                    flush()
                    val n = t.substringBefore(' ')
                    out += MdBlock.Item(t.substringAfter(' '), n)
                }
                t.startsWith(">") -> {
                    flush()
                    out += MdBlock.Quote(t.removePrefix(">").trim())
                }
                else -> {
                    if (para.isNotEmpty()) para.append(if (raw.endsWith("  ")) "\n" else " ")
                    para.append(t)
                }
            }
        }
        flush()
        return out
    }

    /** **bold**, *italic*, ~~strike~~, `code` and [links](url). */
    fun inline(s: String, link: SpanStyle): AnnotatedString = buildAnnotatedString {
        var i = 0
        var bold = false
        var italic = false
        var strike = false
        fun style() = SpanStyle(fontWeight = if (bold) FontWeight.Bold else null, fontStyle = if (italic) FontStyle.Italic else null, textDecoration = if (strike) TextDecoration.LineThrough else null)
        while (i < s.length) {
            val r = s.substring(i)
            when {
                r.startsWith("**") || r.startsWith("__") -> { bold = !bold; i += 2 }
                r.startsWith("~~") -> { strike = !strike; i += 2 }
                (r.startsWith("*") || r.startsWith("_")) && (italic || (r.length > 1 && !r[1].isWhitespace())) -> { italic = !italic; i += 1 }
                r.startsWith("`") && r.indexOf('`', 1) > 0 -> {
                    val end = r.indexOf('`', 1)
                    pushStyle(SpanStyle(fontFamily = FontFamily.Monospace))
                    append(r.substring(1, end))
                    pop()
                    i += end + 1
                }
                r.startsWith("[") && Regex("^\\[([^]]*)]\\(([^)]*)\\)").find(r) != null -> {
                    val m = Regex("^\\[([^]]*)]\\(([^)]*)\\)").find(r)!!
                    pushLink(LinkAnnotation.Url(m.groupValues[2], TextLinkStyles(link)))
                    append(m.groupValues[1])
                    pop()
                    i += m.value.length
                }
                else -> {
                    pushStyle(style())
                    append(s[i])
                    pop()
                    i++
                }
            }
        }
    }
}

@Composable
fun Markdown(md: String, modifier: Modifier = Modifier) {
    val link = SpanStyle(color = CtrlColors.AccentText, textDecoration = TextDecoration.Underline)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (b in Md.blocks(md)) {
            when (b) {
                is MdBlock.Heading -> Text(
                    Md.inline(b.text, link),
                    style = when (b.level) { 1 -> MaterialTheme.typography.headlineSmall; 2 -> MaterialTheme.typography.titleLarge; 3 -> MaterialTheme.typography.titleMedium; else -> MaterialTheme.typography.titleSmall }.copy(fontWeight = FontWeight.SemiBold),
                    color = CtrlColors.Text,
                )
                is MdBlock.Para -> Text(Md.inline(b.text, link), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text)
                is MdBlock.Item -> Row {
                    Text(b.ordered ?: "•", style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, modifier = Modifier.width(22.dp))
                    Text(Md.inline(b.text, link), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text)
                }
                is MdBlock.Quote -> Row {
                    Box(Modifier.width(3.dp).height(20.dp).background(CtrlColors.Outline))
                    Text(Md.inline(b.text, link), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, modifier = Modifier.padding(start = 10.dp))
                }
                MdBlock.Rule -> Box(Modifier.fillMaxWidth().height(1.dp).background(CtrlColors.Divider))
            }
        }
    }
}
