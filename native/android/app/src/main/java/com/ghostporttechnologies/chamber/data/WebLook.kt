package com.ghostporttechnologies.chamber.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The Chamber website's rules for how a conversation is drawn (public/index.html), so the app shows the same thing
 * (T-0434). Plain functions, no Android, so they are unit-tested against numbers worked out from the website's code.
 */
object WebLook {

    /** The website's hueOf(name): the avatar colour, 0–359. Same name, same colour as on the web. */
    fun hueOf(name: String): Int {
        var h = 0L
        var i = 0
        while (i < name.length) {
            // JavaScript walks the name by code point and takes each one's first UTF-16 unit.
            val cp = name.codePointAt(i)
            h = (h * 31 + name[i].code) and 0xFFFFFFFFL
            i += Character.charCount(cp)
        }
        return (h % 360).toInt()
    }

    /** The letter in the avatar: the first character, in capitals ("?" for no name). */
    fun initial(name: String): String {
        if (name.isEmpty()) return "?"
        return name.substring(0, name.offsetByCodePoints(0, 1)).uppercase()
    }

    fun mentionsMe(m: Message, me: String): Boolean = me.isNotEmpty() && m.mentions.any { it.equals(me, ignoreCase = true) }

    /**
     * The website's grouping rule: a message drops its avatar and name when the one before is from the same person, on
     * the same day, less than five minutes earlier, and neither is a system or status line, nor this one a reply.
     */
    fun continues(prev: Message?, m: Message, zone: ZoneId): Boolean =
        prev != null && day(prev.ts, zone) == day(m.ts, zone) && prev.username == m.username &&
            m.type != "system" && prev.type != "system" && m.replyTo == null &&
            m.type != "status" && prev.type != "status" && m.ts - prev.ts < 5 * 60_000

    fun day(ts: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ts).atZone(zone).toLocalDate()

    /** One row per message: whether it continues the one before, and the day divider to draw above it, if any. */
    data class Row(val message: Message, val continues: Boolean, val dayAbove: LocalDate?)

    fun rows(messages: List<Message>, zone: ZoneId): List<Row> {
        var prev: Message? = null
        return messages.map { m ->
            val d = day(m.ts, zone)
            val newDay = prev == null || day(prev!!.ts, zone) != d
            Row(m, continues(prev, m, zone), if (newDay) d else null).also { prev = m }
        }
    }

    /** The day divider: "Today", "Yesterday", or "Mon, Nov 30" (with the year when it isn't this year). */
    fun dayLabel(d: LocalDate, now: Long, zone: ZoneId, locale: Locale = Locale.getDefault()): String {
        val today = day(now, zone)
        return when {
            d == today -> "Today"
            d == today.minusDays(1) -> "Yesterday"
            d.year == today.year -> d.format(DateTimeFormatter.ofPattern("EEE, MMM d", locale))
            else -> d.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", locale))
        }
    }

    /** The website's fmtRel: the time beside a name. */
    fun timeAgo(ts: Long, now: Long, zone: ZoneId, locale: Locale = Locale.getDefault()): String {
        val diff = now - ts
        val at = Instant.ofEpochMilli(ts).atZone(zone)
        val hm = at.format(DateTimeFormatter.ofPattern("HH:mm", locale))
        val today = day(now, zone)
        return when {
            diff < 45_000 -> "just now"
            diff < 3_600_000 -> "${maxOf(1L, Math.round(diff / 60_000.0))}m ago"
            at.toLocalDate() == today -> if (diff < 6 * 3_600_000) "${Math.round(diff / 3_600_000.0)}h ago" else hm
            at.toLocalDate() == today.minusDays(1) -> "yesterday $hm"
            at.year == today.year -> at.format(DateTimeFormatter.ofPattern("MMM d, HH:mm", locale))
            else -> at.format(DateTimeFormatter.ofPattern("MMM d, yyyy, HH:mm", locale))
        }
    }

    /** The website's askLeft: "1:05" from a minute up, else "45s"; never below 0. */
    fun askLeft(expiresAt: Long, now: Long): String {
        val s = maxOf(0L, Math.round((expiresAt - now) / 1000.0))
        return if (s >= 60) "${s / 60}:${(s % 60).toString().padStart(2, '0')}" else "${s}s"
    }

    /** What the chat does when its list grows (T-0444). */
    sealed interface Follow {
        /** You were reading the newest message: the new ones scroll into view. */
        data object Newest : Follow
        /** You had scrolled up to read: stay there, and a "New messages ↓" pill counts what came in. */
        data class Pill(val added: Int) : Follow
        /** Nothing new (an edit, a reaction, a refresh). */
        data object Stay : Follow
    }

    /**
     * [atNewest]: the newest message was at the very bottom of the screen when the new ones came, not even one message
     * scrolled up (the review of T-0444).
     */
    fun follow(prevCount: Int, newCount: Int, atNewest: Boolean): Follow = when {
        newCount <= prevCount -> Follow.Stay
        atNewest -> Follow.Newest
        else -> Follow.Pill(newCount - prevCount)
    }

    /**
     * The room the Chat tab opens: the last one opened, if it still exists; else #general; else the first room by name;
     * else "general" (the list isn't loaded yet).
     */
    fun roomToOpen(saved: String?, rooms: Map<String, Room>): String = when {
        saved != null && saved in rooms -> saved
        rooms.isEmpty() || "general" in rooms -> "general"
        else -> rooms.entries.sortedWith(compareBy({ it.value.direct }, { it.key.lowercase() })).first().key
    }
}
