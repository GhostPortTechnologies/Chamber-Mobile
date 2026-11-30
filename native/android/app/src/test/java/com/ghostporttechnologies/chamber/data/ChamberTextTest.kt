package com.ghostporttechnologies.chamber.data

import com.ghostporttechnologies.chamber.data.ChamberText.Bullets
import com.ghostporttechnologies.chamber.data.ChamberText.Code
import com.ghostporttechnologies.chamber.data.ChamberText.Heading
import com.ghostporttechnologies.chamber.data.ChamberText.Paragraph
import com.ghostporttechnologies.chamber.data.ChamberText.Quote
import com.ghostporttechnologies.chamber.data.ChamberText.Table
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The website's formatter (public/markdown.js), case by case, as the app reads it (T-0444). */
class ChamberTextTest {

    private fun runs(s: String, me: String = "") = ChamberText.inline(s, me)

    @Test fun boldItalicAndStrike() {
        val r = runs("a **b** c")
        assertEquals(listOf("a ", "b", " c"), r.map { it.text })
        assertEquals(listOf(false, true, false), r.map { it.bold })
        assertTrue(runs("an *x* here").single { it.text == "x" }.italic)
        assertTrue(runs("an _y_ here").single { it.text == "y" }.italic)
        assertTrue(runs("~~gone~~").single().strike)
    }

    @Test fun unclosedOrMidWordMarksStayAsTyped() {
        assertEquals("**open", ChamberText.plain(runs("**open")))
        assertFalse(runs("**open").any { it.bold })
        assertEquals("2*3*4", ChamberText.plain(runs("2*3*4"))) // the website's italic needs a space or ( before the *
        assertFalse(runs("2*3*4").any { it.italic })
    }

    @Test fun codeIsLeftAloneAndCanSitInsideBold() {
        val code = runs("`**x**`").single()
        assertTrue(code.code); assertFalse(code.bold); assertEquals("**x**", code.text)
        val mixed = runs("**see `x`**")
        assertEquals(listOf("see ", "x"), mixed.map { it.text })
        assertTrue(mixed.all { it.bold }); assertTrue(mixed[1].code)
    }

    @Test fun everyLinkShowsItsAddress() {
        val md = runs("[site](https://example.com/a)").single()
        assertEquals("https://example.com/a", md.link)
        assertTrue("the address is on screen, not only the words", md.text.contains("https://example.com/a"))
        val bare = runs("see https://example.com/a.")
        assertEquals("https://example.com/a", bare.single { it.link != null }.link) // the full stop is not part of it
        assertEquals("see https://example.com/a.", ChamberText.plain(bare))
        assertTrue(runs("plain words").all { it.link == null })
    }

    @Test fun ticketsAndMentions() {
        assertEquals("T-0444", runs("fix T-0444 now").single { it.ticket != null }.ticket)
        assertTrue(runs("XT-0444").none { it.ticket != null })
        val m = runs("hi @Ana and @ben", me = "ana")
        assertTrue(m.single { it.text == "@Ana" }.let { it.mention && it.mentionMe })
        assertTrue(m.single { it.text == "@ben" }.let { it.mention && !it.mentionMe })
        assertTrue(runs("mail a@b.com").none { it.mention }) // an email address is not a mention
    }

    @Test fun blocks() {
        val b = ChamberText.parse("before\n```diff\n+a\n-b\n```\nafter")
        assertEquals(3, b.size)
        assertEquals("before", ChamberText.plain((b[0] as Paragraph).lines.single()))
        assertEquals(Code("diff", "+a\n-b"), b[1])
        assertEquals("after", ChamberText.plain((b[2] as Paragraph).lines.single()))

        assertEquals("diff", (ChamberText.parse("```\ndiff --git a/x b/x\n+y\n```").single() as Code).lang) // told apart without a name
        assertEquals("text", (ChamberText.parse("```\nhello\n```").single() as Code).lang)

        val h = ChamberText.parse("## Title").single() as Heading
        assertEquals(2, h.level); assertEquals("Title", ChamberText.plain(h.runs))

        val q = ChamberText.parse("> one\n> two").single() as Quote
        assertEquals(listOf("one", "two"), q.lines.map { ChamberText.plain(it) })

        val p = ChamberText.parse("l1\nl2\n\nl3")
        assertEquals(2, p.size)
        assertEquals(listOf("l1", "l2"), (p[0] as Paragraph).lines.map { ChamberText.plain(it) })
    }

    @Test fun listsWithTaskBoxesAndNumbers() {
        val items = (ChamberText.parse("- a\n- [x] b\n  1. c\n  2. d").single() as Bullets).items
        assertEquals(listOf(0, 0, 1, 1), items.map { it.depth })
        assertEquals(listOf(null, null, 1, 2), items.map { it.number })
        assertNull(items[0].task); assertEquals(true, items[1].task)
        assertEquals(listOf("a", "b", "c", "d"), items.map { ChamberText.plain(it.runs) })
    }

    @Test fun tables() {
        val t = ChamberText.parse("| A | B |\n|---|--:|\n| 1 | 2 |").single() as Table
        assertEquals(listOf("A", "B"), t.head.map { ChamberText.plain(it) })
        assertEquals(listOf("", "right"), t.align)
        assertEquals(listOf("1", "2"), t.rows.single().map { ChamberText.plain(it) })
    }

    @Test fun theFormattersOwnMarkersInAMessageCannotBreakIt() {
        // Typed into a message, these once pointed at pieces that don't exist and would have crashed the app on every
        // opening of that room. They are taken out first; the rest of the message reads as normal.
        val nasty = "a \u0001999\u0001 b \u0000123456789012345\u0000 c \uE001d\uE004 **e**"
        val blocks = ChamberText.parse(nasty, me = "ana")
        val text = blocks.filterIsInstance<Paragraph>().flatMap { it.lines }.joinToString("") { ChamberText.plain(it) }
        assertEquals("a 999 b 123456789012345 c d e", text)
        assertTrue(ChamberText.inline(nasty).single { it.text == "e" }.bold)
        assertEquals("x", ChamberText.plain(ChamberText.inline("\u0001x\u0001")))
    }

    @Test fun longMessagesAreCutByTheWebsitesRule() {
        assertFalse(ChamberText.isLong("x".repeat(1200)))
        assertTrue(ChamberText.isLong("x".repeat(1201)))
        assertFalse(ChamberText.isLong(List(18) { "l" }.joinToString("\n")))
        assertTrue(ChamberText.isLong(List(19) { "l" }.joinToString("\n")))
    }
}
