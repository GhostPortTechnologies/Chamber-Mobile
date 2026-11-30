package com.ghostporttechnologies.chamber.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class WebLookTest {

    private val utc = ZoneId.of("UTC")
    private fun at(iso: String) = ZonedDateTime.parse(iso).toInstant().toEpochMilli()
    private fun msg(user: String, iso: String, type: String = "message", replyTo: String? = null, id: String = iso + user) =
        Message(id = id, username = user, text = "x", ts = at(iso), type = type, replyTo = replyTo)

    @Test fun avatarHuesMatchTheWebsite() {
        // Each number is what the website's hueOf() gives, run in Node from public/index.html's own code.
        val web = mapOf(
            "Ana" to 92, "ben" to 219, "review-bot" to 170, "build-agent" to 6, "a" to 97, "" to 0,
            "Ünal" to 325, "😀x" to 67, "a-very-long-agent-name-that-wraps-around" to 355,
        )
        web.forEach { (name, hue) -> assertEquals(name, hue, WebLook.hueOf(name)) }
        assertEquals("A", WebLook.initial("Ana"))
        assertEquals("R", WebLook.initial("review-bot"))
        assertEquals("?", WebLook.initial(""))
        assertEquals("😀", WebLook.initial("😀x")) // a whole character, never half of one
    }

    @Test fun aMessageContinuesOnlyUnderTheWebsitesRule() {
        val first = msg("ana", "2026-11-30T10:00:00Z")
        assertTrue(WebLook.continues(first, msg("ana", "2026-11-30T10:04:59Z"), utc))
        assertFalse("no message before", WebLook.continues(null, first, utc))
        assertFalse("someone else", WebLook.continues(first, msg("ben", "2026-11-30T10:01:00Z"), utc))
        assertFalse("names are compared exactly", WebLook.continues(first, msg("Ana", "2026-11-30T10:01:00Z"), utc))
        assertFalse("five minutes or more", WebLook.continues(first, msg("ana", "2026-11-30T10:05:00Z"), utc))
        assertFalse("a reply starts its own block", WebLook.continues(first, msg("ana", "2026-11-30T10:01:00Z", replyTo = "m0"), utc))
        assertTrue("after a reply is fine", WebLook.continues(msg("ana", "2026-11-30T10:00:00Z", replyTo = "m0"), msg("ana", "2026-11-30T10:01:00Z"), utc))
        assertFalse("a status line", WebLook.continues(first, msg("ana", "2026-11-30T10:01:00Z", type = "status"), utc))
        assertFalse("after a status line", WebLook.continues(msg("ana", "2026-11-30T10:00:00Z", type = "status"), msg("ana", "2026-11-30T10:01:00Z"), utc))
        assertFalse("a system line", WebLook.continues(first, msg("ana", "2026-11-30T10:01:00Z", type = "system"), utc))
        assertFalse("after a system line", WebLook.continues(msg("ana", "2026-11-30T10:00:00Z", type = "system"), msg("ana", "2026-11-30T10:01:00Z"), utc))
        assertFalse("across midnight", WebLook.continues(msg("ana", "2026-11-29T23:58:00Z"), msg("ana", "2026-11-30T00:01:00Z"), utc))
        // The day is the phone's own: on the US west coast those two are the same afternoon.
        assertTrue(WebLook.continues(msg("ana", "2026-11-29T23:58:00Z"), msg("ana", "2026-11-30T00:01:00Z"), ZoneId.of("America/Los_Angeles")))
    }

    @Test fun rowsCarryTheDayDividers() {
        val rows = WebLook.rows(listOf(
            msg("ana", "2026-11-29T09:00:00Z"), msg("ana", "2026-11-29T09:01:00Z"), msg("ben", "2026-11-30T08:00:00Z"),
        ), utc)
        assertEquals(LocalDate.of(2026, 11, 29), rows[0].dayAbove)
        assertFalse(rows[0].continues)
        assertNull(rows[1].dayAbove)
        assertTrue(rows[1].continues)
        assertEquals(LocalDate.of(2026, 11, 30), rows[2].dayAbove)
        assertFalse(rows[2].continues)
    }

    @Test fun datesReadAsOnTheWebsite() {
        val now = at("2026-11-30T20:00:00Z")
        val us = Locale.US
        assertEquals("Today", WebLook.dayLabel(LocalDate.of(2026, 11, 30), now, utc, us))
        assertEquals("Yesterday", WebLook.dayLabel(LocalDate.of(2026, 11, 29), now, utc, us))
        assertEquals("Sun, Nov 1", WebLook.dayLabel(LocalDate.of(2026, 11, 1), now, utc, us))
        assertEquals("Sun, Nov 30, 2025", WebLook.dayLabel(LocalDate.of(2025, 11, 30), now, utc, us))

        assertEquals("just now", WebLook.timeAgo(now - 44_999, now, utc, us))
        assertEquals("1m ago", WebLook.timeAgo(now - 45_000, now, utc, us))
        assertEquals("2m ago", WebLook.timeAgo(now - 90_000, now, utc, us))
        assertEquals("59m ago", WebLook.timeAgo(now - 59 * 60_000, now, utc, us))
        assertEquals("3h ago", WebLook.timeAgo(now - 3 * 3_600_000, now, utc, us))
        assertEquals("13:00", WebLook.timeAgo(at("2026-11-30T13:00:00Z"), now, utc, us)) // today, six hours or more ago
        assertEquals("yesterday 14:05", WebLook.timeAgo(at("2026-11-29T14:05:00Z"), now, utc, us))
        assertEquals("Nov 6, 22:14", WebLook.timeAgo(at("2026-11-06T22:14:00Z"), now, utc, us))
        assertEquals("Nov 6, 2025, 22:14", WebLook.timeAgo(at("2025-11-06T22:14:00Z"), now, utc, us))
    }

    @Test fun questionCountdownAsOnTheWebsite() {
        val now = 1_000_000L
        assertEquals("1:05", WebLook.askLeft(now + 65_000, now))
        assertEquals("1:00", WebLook.askLeft(now + 60_000, now))
        assertEquals("1:00", WebLook.askLeft(now + 59_600, now)) // rounded, as Math.round does on the web
        assertEquals("45s", WebLook.askLeft(now + 45_000, now))
        assertEquals("0s", WebLook.askLeft(now - 5_000, now)) // never below zero
    }

    @Test fun newMessagesScrollIntoViewOnlyFromTheNewest() {
        assertEquals(WebLook.Follow.Stay, WebLook.follow(10, 10, true)) // an edit or a refresh: nothing new
        assertEquals(WebLook.Follow.Newest, WebLook.follow(10, 12, true)) // you were on the newest message
        assertEquals(WebLook.Follow.Pill(2), WebLook.follow(10, 12, false)) // scrolled up, even by one: stay, and count them
        assertEquals(WebLook.Follow.Stay, WebLook.follow(12, 11, false)) // one was removed
    }

    @Test fun mentionsOfMeIgnoreCase() {
        val m = Message(id = "m", username = "review-bot", mentions = listOf("Ana"))
        assertTrue(WebLook.mentionsMe(m, "ana"))
        assertFalse(WebLook.mentionsMe(m, "ben"))
        assertFalse(WebLook.mentionsMe(m, "")) // not signed in yet
        assertTrue(WebLook.mentionsMe(ChamberJson.decodeFromString<Message>("""{"id":"m","mentions":["Ben"]}"""), "ben"))
        assertFalse(WebLook.mentionsMe(ChamberJson.decodeFromString<Message>("""{"id":"m","mentions":null}"""), "ben"))
    }

    @Test fun theChatTabOpensTheLastRoom() {
        val rooms = ChamberJson.decodeFromString<RoomsReply>(
            """{"rooms":{"general":{"name":"general"},"ops":{"name":"ops"},"dm:a:b":{"name":"A & B","dm":["A","B"]}}}""",
        ).rooms
        assertEquals("ops", WebLook.roomToOpen("ops", rooms))
        assertEquals("general", WebLook.roomToOpen("gone", rooms))
        assertEquals("general", WebLook.roomToOpen(null, rooms))
        assertEquals("general", WebLook.roomToOpen("ops", emptyMap())) // not loaded yet
        val noGeneral = rooms - "general"
        assertEquals("ops", WebLook.roomToOpen(null, noGeneral)) // a room before a direct message
        assertEquals("dm:a:b", WebLook.roomToOpen(null, noGeneral - "ops"))
    }
}
