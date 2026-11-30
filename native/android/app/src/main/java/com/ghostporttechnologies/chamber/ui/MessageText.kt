package com.ghostporttechnologies.chamber.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostporttechnologies.chamber.data.ChamberText

/*
 * A message's text drawn as the website draws it (T-0444; public/markdown.js and the .msg .text styles in
 * public/index.html). Links open the browser only when tapped; a ticket number opens the ticket in the app.
 */

private val LINK = TextLinkStyles(SpanStyle(color = ChamberColors.Accent, textDecoration = TextDecoration.Underline))

/** The runs of one line as styled text. */
fun runsText(runs: List<ChamberText.Run>, onTicket: (String) -> Unit): AnnotatedString = buildAnnotatedString {
    for (r in runs) {
        val style = SpanStyle(
            fontWeight = if (r.bold || r.mention) FontWeight.Bold else null,
            fontStyle = if (r.italic) FontStyle.Italic else null,
            textDecoration = if (r.strike) TextDecoration.LineThrough else null,
            color = when { r.mention -> ChamberColors.Accent; r.code -> ChamberColors.Text; else -> Color.Unspecified },
            background = when { r.code -> ChamberColors.Surface2; r.mentionMe -> ChamberColors.AccentSoft; else -> Color.Unspecified },
            fontSize = if (r.code) 12.sp else androidx.compose.ui.unit.TextUnit.Unspecified,
        )
        when {
            r.link != null -> withLink(LinkAnnotation.Url(r.link, LINK)) { withStyle(style) { append(r.text) } }
            r.ticket != null -> {
                val id = r.ticket
                withLink(LinkAnnotation.Clickable("ticket:$id", LINK) { onTicket(id) }) { withStyle(style) { append(r.text) } }
            }
            else -> withStyle(style) { append(r.text) }
        }
    }
}

private fun lines(lines: List<List<ChamberText.Run>>, onTicket: (String) -> Unit): AnnotatedString = buildAnnotatedString {
    lines.forEachIndexed { i, l -> if (i > 0) append("\n"); append(runsText(l, onTicket)) }
}

/** A diff in the website's colours: added lines green, removed red, hunk headers blue. */
fun diffText(diff: String): AnnotatedString = buildAnnotatedString {
    diff.lineSequence().forEachIndexed { i, line ->
        if (i > 0) append("\n")
        val color = when {
            line.startsWith("+++") || line.startsWith("---") -> ChamberColors.TextDim
            line.startsWith("+") -> ChamberColors.DiffAdd
            line.startsWith("-") -> ChamberColors.DiffDel
            line.startsWith("@@") -> ChamberColors.DiffHunk
            else -> ChamberColors.Text
        }
        withStyle(SpanStyle(color = color)) { append(line) }
    }
}

/**
 * The whole text of a message. A long one (the website's rule: over 1,200 characters or 18 lines) is cut at about 220
 * high and fades out, with "more" to open it and "less" to close it again.
 */
@Composable
fun MessageText(id: String, raw: String, me: String, onTicket: (String) -> Unit, color: Color = ChamberColors.Text, fadeTo: Color = ChamberColors.Bg) {
    val blocks = remember(raw, me) { ChamberText.parse(raw, me) }
    val long = remember(raw) { ChamberText.isLong(raw) }
    var open by rememberSaveable(id) { mutableStateOf(false) }
    Column {
        val cut = long && !open
        Column(
            (if (cut) Modifier.heightIn(max = 220.dp).clipToBounds().fadeBottom(fadeTo) else Modifier),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            blocks.forEach { Block(it, onTicket, color) }
        }
        if (long) {
            Text(
                if (open) "less" else "more", fontSize = 11.sp, color = ChamberColors.TextDim,
                modifier = Modifier.padding(top = 2.dp).clickable(role = Role.Button) { open = !open }.padding(vertical = 4.dp),
            )
        }
    }
}

/** The website's mask on a cut message: the last part fades into the page. */
private fun Modifier.fadeBottom(to: Color) = drawWithContent {
    drawContent()
    val h = minOf(64.dp.toPx(), size.height)
    drawRect(
        Brush.verticalGradient(listOf(to.copy(alpha = 0f), to), startY = size.height - h, endY = size.height),
        topLeft = Offset(0f, size.height - h), size = Size(size.width, h),
    )
}

@Composable
private fun Block(b: ChamberText.Block, onTicket: (String) -> Unit, color: Color) {
    when (b) {
        is ChamberText.Paragraph -> Text(lines(b.lines, onTicket), color = color)
        is ChamberText.Heading -> Text(
            runsText(b.runs, onTicket), color = ChamberColors.Text, fontWeight = FontWeight.Bold,
            fontSize = when (b.level) { 1 -> 16.sp; 2 -> 14.sp; else -> 13.sp },
        )
        ChamberText.Rule -> Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(ChamberColors.Line))
        is ChamberText.Quote -> Text(
            lines(b.lines, onTicket), color = ChamberColors.TextDim,
            modifier = Modifier.leftBar(ChamberColors.LineStrong).padding(start = 10.dp),
        )
        is ChamberText.Bullets -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            b.items.forEach { item ->
                Row(Modifier.padding(start = (item.depth * 16).dp)) {
                    val mark = when {
                        item.task == true -> "☑"
                        item.task == false -> "☐"
                        item.number != null -> "${item.number}."
                        else -> "•"
                    }
                    Text(mark, color = if (item.task == true) ChamberColors.Accent else ChamberColors.TextDim, modifier = Modifier.width(24.dp))
                    Text(
                        runsText(item.runs, onTicket),
                        color = if (item.task == true) ChamberColors.TextDim else color,
                        textDecoration = if (item.task == true) TextDecoration.LineThrough else null,
                    )
                }
            }
        }
        is ChamberText.Code -> {
            val shape = RoundedCornerShape(6.dp)
            Text(
                if (b.lang == "diff") diffText(b.code) else AnnotatedString(b.code),
                fontSize = 12.sp, lineHeight = 17.sp, softWrap = false, color = ChamberColors.Text,
                modifier = Modifier.fillMaxWidth().clip(shape).background(ChamberColors.Surface).border(1.dp, ChamberColors.Line, shape)
                    .horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
        is ChamberText.Table -> TableBlock(b, onTicket)
    }
}

/** A table: the text is monospace, so padding each cell to its column's width lines the columns up. */
@Composable
private fun TableBlock(t: ChamberText.Table, onTicket: (String) -> Unit) {
    val all = listOf(t.head) + t.rows
    val widths = (0 until all.maxOf { it.size }).map { c -> all.maxOf { row -> row.getOrNull(c)?.let { ChamberText.plain(it).length } ?: 0 } }
    fun row(cells: List<List<ChamberText.Run>>, bold: Boolean) = buildAnnotatedString {
        widths.forEachIndexed { c, w ->
            if (c > 0) append("  ")
            val runs = cells.getOrNull(c) ?: emptyList()
            val pad = " ".repeat((w - ChamberText.plain(runs).length).coerceAtLeast(0))
            val right = t.align.getOrNull(c) == "right"
            if (right) append(pad)
            if (bold) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(runsText(runs, onTicket)) } else append(runsText(runs, onTicket))
            if (!right) append(pad)
        }
    }
    Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Text(row(t.head, true), softWrap = false)
        Text("─".repeat(widths.sum() + 2 * (widths.size - 1)), softWrap = false, color = ChamberColors.LineStrong)
        t.rows.forEach { Text(row(it, false), softWrap = false) }
    }
}
