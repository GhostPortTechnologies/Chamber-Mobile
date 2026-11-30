package com.ghostporttechnologies.chamber.data

/**
 * The Chamber website's message formatting (public/markdown.js, render and inline), as plain data the screens draw
 * (T-0444). The same rules in the same order, so a message reads the same in the app and on the web: ``` blocks,
 * headings, rules, quotes, tables, lists with task boxes, then `code`, links, **bold**, *italic* / _italic_,
 * ~~struck~~, T-1234 ticket links and @mentions inside the text. Unclosed marks stay as typed.
 *
 * One difference on purpose: a [text](address) link shows its address after the text, so nobody taps a link without
 * seeing where it goes.
 */
object ChamberText {

    /** A piece of text with its look. [link] opens in the browser on a tap; [ticket] opens that ticket in the app. */
    data class Run(
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val strike: Boolean = false,
        val code: Boolean = false,
        val link: String? = null,
        val ticket: String? = null,
        val mention: Boolean = false,
        val mentionMe: Boolean = false,
    )

    sealed interface Block
    /** Lines of one paragraph, each a list of runs (the website's <br> between them). */
    data class Paragraph(val lines: List<List<Run>>) : Block
    data class Heading(val level: Int, val runs: List<Run>) : Block
    data object Rule : Block
    data class Quote(val lines: List<List<Run>>) : Block
    data class Table(val head: List<List<Run>>, val align: List<String>, val rows: List<List<List<Run>>>) : Block
    /** [task] is null for a plain item, else whether its box is ticked. [number] is set for numbered lists. */
    data class Item(val depth: Int, val number: Int?, val task: Boolean?, val runs: List<Run>)
    data class Bullets(val items: List<Item>) : Block
    data class Code(val lang: String, val code: String) : Block

    /** The website's rule for cutting a message with "more": over 1,200 characters or over 18 lines. */
    fun isLong(raw: String): Boolean = raw.length > 1200 || raw.split('\n').size > 18

    private val FENCE = Regex("```([a-zA-Z0-9_+#.-]*)[^\\n]*\\n?([\\s\\S]*?)```")
    private val HEADING = Regex("^(#{1,3})\\s+(.+?)\\s*#*\\s*$")
    private val RULE = Regex("^\\s*(?:-{3,}|\\*{3,}|_{3,})\\s*$")
    private val QUOTE = Regex("^\\s*>\\s?")
    private val TABLE_ROW = Regex("^\\s*\\|.*\\|\\s*$")
    private val TABLE_SEP = Regex("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$")
    private val LIST_START = Regex("^(\\s*)([-*+]|\\d+[.)])\\s+\\S")
    private val LIST_ITEM = Regex("^(\\s*)([-*+]|\\d+[.)])\\s+(.*)$")
    private val TASK = Regex("^\\[( |x|X)\\]\\s+([\\s\\S]*)$")
    private val PLACEHOLDER_LINE = Regex("^\u0000(\\d+)\u0000\\s*$")
    private val PLACEHOLDER = Regex("\u0000(\\d+)\u0000")

    /**
     * The characters this formatter uses as its own markers (\u0000, \u0001 and \uE001-\uE006) are taken out of a
     * message first: typed into a message, they could otherwise point at a piece that doesn't exist (found in the
     * review of T-0444: one such message would crash the app every time it opened on that room).
     */
    fun clean(raw: String): String = raw.filterNot { it == '\u0000' || it == '\u0001' || it in '\uE001'..'\uE006' }

    fun parse(raw: String, me: String = ""): List<Block> {
        val codes = mutableListOf<Code>()
        val text = FENCE.replace(clean(raw)) { m ->
            codes += Code(normLang(m.groupValues[1]).ifEmpty { detectLang(m.groupValues[2]) }, m.groupValues[2].removeSuffix("\n"))
            "\u0000${codes.size - 1}\u0000"
        }
        val lines = text.split('\n')
        val out = mutableListOf<Block>()
        val para = mutableListOf<String>()
        fun flush() {
            if (para.isEmpty()) return
            // A code block inside a line of text (rare) splits the paragraph around it.
            var buf = mutableListOf<List<Run>>()
            for (l in para) {
                var rest = l
                while (true) {
                    val m = PLACEHOLDER.find(rest) ?: break
                    val before = rest.substring(0, m.range.first)
                    if (before.isNotBlank()) buf += inline(before, me)
                    if (buf.isNotEmpty()) { out += Paragraph(buf); buf = mutableListOf() }
                    m.groupValues[1].toIntOrNull()?.let { codes.getOrNull(it) }?.let { out += it }
                    rest = rest.substring(m.range.last + 1)
                }
                if (rest.isNotEmpty() || l.isEmpty()) buf += inline(rest, me)
            }
            if (buf.isNotEmpty()) out += Paragraph(buf)
            para.clear()
        }
        fun cells(r: String) = r.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }
        var i = 0
        while (i < lines.size) {
            val l = lines[i]
            val heading = HEADING.find(l)
            when {
                heading != null -> { flush(); out += Heading(heading.groupValues[1].length, inline(heading.groupValues[2], me)); i++ }
                RULE.matches(l) -> { flush(); out += Rule; i++ }
                QUOTE.containsMatchIn(l) -> { // the patterns start with ^, so they only match at the start of a line
                    flush()
                    val q = mutableListOf<List<Run>>()
                    while (i < lines.size && QUOTE.containsMatchIn(lines[i])) { q += inline(QUOTE.replaceFirst(lines[i], ""), me); i++ }
                    out += Quote(q)
                }
                TABLE_ROW.matches(l) && i + 1 < lines.size && TABLE_SEP.matches(lines[i + 1]) -> {
                    flush()
                    val align = cells(lines[i + 1]).map {
                        when { Regex("^:-+:$").matches(it) -> "center"; Regex("-+:$").containsMatchIn(it) -> "right"; else -> "" }
                    }
                    val head = cells(l).map { inline(it, me) }
                    i += 2
                    val rows = mutableListOf<List<List<Run>>>()
                    while (i < lines.size && TABLE_ROW.matches(lines[i])) { rows += cells(lines[i]).map { inline(it, me) }; i++ }
                    out += Table(head, align, rows)
                }
                LIST_START.containsMatchIn(l) -> {
                    flush()
                    val (items, next) = list(lines, i, me)
                    out += Bullets(items)
                    i = next
                }
                PLACEHOLDER_LINE.matches(l) -> {
                    flush(); PLACEHOLDER_LINE.find(l)?.groupValues?.get(1)?.toIntOrNull()?.let { codes.getOrNull(it) }?.let { out += it }; i++
                }
                l.isEmpty() -> { flush(); i++ }
                else -> { para += l; i++ }
            }
        }
        flush()
        return out
    }

    /** A run of list lines from [start], nested by indent like the website: returns the items and the next line. */
    private fun list(lines: List<String>, start: Int, me: String): Pair<List<Item>, Int> {
        data class Level(val ordered: Boolean, val indent: Int, var next: Int = 1)
        val stack = ArrayDeque<Level>()
        val items = mutableListOf<Item>()
        var i = start
        while (i < lines.size) {
            val m = LIST_ITEM.find(lines[i]) ?: break
            val indent = m.groupValues[1].replace("\t", "  ").length
            val ordered = m.groupValues[2].any { it.isDigit() }
            while (stack.isNotEmpty() && indent < stack.last().indent) stack.removeLast()
            if (stack.isEmpty() || indent > stack.last().indent) stack.addLast(Level(ordered, indent))
            else if (stack.last().ordered != ordered) { stack.removeLast(); stack.addLast(Level(ordered, indent)) }
            val level = stack.last()
            val number = if (ordered) level.next++ else null
            val t = TASK.find(m.groupValues[3])
            items += if (t != null) Item(stack.size - 1, number, t.groupValues[1] != " ", inline(t.groupValues[2], me))
            else Item(stack.size - 1, number, null, inline(m.groupValues[3], me))
            i++
        }
        return items to i
    }

    // Inline marks, in the website's order. Finished pieces are parked behind \u0001n\u0001 so later rules leave them
    // alone; bold, italic and strike become private-use markers that open and close a style.
    private const val B_ON = ''; private const val B_OFF = ''
    private const val I_ON = ''; private const val I_OFF = ''
    private const val S_ON = ''; private const val S_OFF = ''
    private val CODE = Regex("`([^`\\n]+)`")
    private val MD_LINK = Regex("\\[([^\\]\\n]{1,200})\\]\\((https?://[^\\s)]+)\\)")
    private val BARE_URL = Regex("(^|[^\"'=>\\w])(https?://[^\\s<]+[^\\s<.,;:!?)\\]'\"])")
    private val BOLD = Regex("\\*\\*([^*\\n]+?)\\*\\*")
    private val ITALIC_STAR = Regex("(^|[\\s(])\\*([^*\\s][^*\\n]*?[^*\\s]|[^*\\s])\\*(?=[\\s).,;:!?]|$)")
    private val ITALIC_UNDER = Regex("(^|[\\s(])_([^_\\s][^_\\n]*?[^_\\s]|[^_\\s])_(?=[\\s).,;:!?]|$)")
    private val STRIKE = Regex("~~([^~\\n]+?)~~")
    private val TICKET = Regex("(^|[^\\w-])(T-\\d{4})\\b")
    private val MENTION = Regex("(^|[^\\w/])@([A-Za-z0-9_-]{2,24})")
    private val STASHED = Regex("\u0001(\\d+)\u0001")

    fun inline(src: String, me: String = ""): List<Run> {
        val store = mutableListOf<Run>()
        fun stash(r: Run): String { store += r; return "\u0001${store.size - 1}\u0001" }
        var s = clean(src)
        s = CODE.replace(s) { stash(Run(it.groupValues[1], code = true)) }
        s = MD_LINK.replace(s) { stash(Run(it.groupValues[1] + " (" + it.groupValues[2] + ")", link = it.groupValues[2])) }
        s = BARE_URL.replace(s) { it.groupValues[1] + stash(Run(it.groupValues[2], link = it.groupValues[2])) }
        s = BOLD.replace(s) { "$B_ON${it.groupValues[1]}$B_OFF" }
        s = ITALIC_STAR.replace(s) { it.groupValues[1] + I_ON + it.groupValues[2] + I_OFF }
        s = ITALIC_UNDER.replace(s) { it.groupValues[1] + I_ON + it.groupValues[2] + I_OFF }
        s = STRIKE.replace(s) { "$S_ON${it.groupValues[1]}$S_OFF" }
        s = TICKET.replace(s) { it.groupValues[1] + stash(Run(it.groupValues[2], ticket = it.groupValues[2])) }
        s = MENTION.replace(s) {
            val name = it.groupValues[2]
            it.groupValues[1] + stash(Run("@$name", mention = true, mentionMe = me.isNotEmpty() && name.equals(me, ignoreCase = true)))
        }
        // Walk the marked-up text once, carrying the open styles onto each piece.
        val runs = mutableListOf<Run>()
        var bold = 0; var italic = 0; var strike = 0
        val buf = StringBuilder()
        fun emit() { if (buf.isNotEmpty()) { runs += Run(buf.toString(), bold > 0, italic > 0, strike > 0); buf.clear() } }
        var k = 0
        while (k < s.length) {
            val c = s[k]
            when (c) {
                B_ON -> { emit(); bold++ }
                B_OFF -> { emit(); bold-- }
                I_ON -> { emit(); italic++ }
                I_OFF -> { emit(); italic-- }
                S_ON -> { emit(); strike++ }
                S_OFF -> { emit(); strike-- }
                '\u0001' -> {
                    val m = STASHED.find(s, k)
                    val r = m?.takeIf { it.range.first == k }?.groupValues?.get(1)?.toIntOrNull()?.let { store.getOrNull(it) }
                    if (m != null && r != null) {
                        emit()
                        runs += r.copy(bold = r.bold || bold > 0, italic = r.italic || italic > 0, strike = r.strike || strike > 0)
                        k = m.range.last + 1
                        continue
                    } // otherwise nothing is dropped: a lone marker can't be here, since clean() took them out
                }
                else -> buf.append(c)
            }
            k++
        }
        emit()
        return runs
    }

    /** The website's language names for a ``` block, so a diff is coloured as a diff. */
    fun normLang(lang: String): String = when (val l = lang.lowercase()) {
        "javascript" -> "js"; "typescript" -> "ts"; "py" -> "python"; "sh", "shell", "zsh" -> "bash"; "golang" -> "go"
        "rs" -> "rust"; "patch" -> "diff"; "yml" -> "yaml"; "htm", "xml" -> "html"; "plaintext", "plain", "txt" -> "text"
        else -> l
    }

    private val DIFF = Regex("^\\s*(?:diff --git|@@ |index [0-9a-f]+\\.\\.|--- a/|\\+\\+\\+ b/)", RegexOption.MULTILINE)

    /** Only diffs are told apart for now (their lines are coloured); other code shows as plain monospace. */
    fun detectLang(code: String): String = if (DIFF.containsMatchIn(code)) "diff" else "text"

    /** All the text a block shows, for tests and for copying. */
    fun plain(runs: List<Run>): String = runs.joinToString("") { it.text }
}
