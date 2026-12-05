package com.ghostporttechnologies.chamber.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The "Open-source licences" list in Settings (T-0425). It comes from two files the build writes, never typed by hand:
 *
 * - res/raw/aboutlibraries.json: every library in the app, with its licence, read from the resolved dependencies by the
 *   AboutLibraries Gradle plugin without going online. The licence texts are in app/licences/licenses, and
 *   app/licences/libraries adds the Material Icons, which are drawings copied into the app, not a dependency.
 * - res/raw/google_notices.json: the open-source code inside Google's Play services and Firebase libraries, from the
 *   third_party_licenses files Google puts in each of them.
 */
object Licences {

    /** One row of the list. [key] is unique in the whole list. */
    data class Item(
        val key: String,
        val name: String,
        /** group:artifact:version, for a library from the build. */
        val coordinates: String?,
        val website: String?,
        val licences: List<Licence>,
        /** For code inside Google's libraries: which of them it is in. */
        val inside: List<String> = emptyList(),
    )

    /** A licence as shown: its name, where it is published, and its text (null only if the build had none). */
    data class Licence(val name: String, val url: String?, val text: String?)

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private class Definitions(val libraries: List<Lib> = emptyList(), val licenses: Map<String, Lic> = emptyMap())

    @Serializable
    private class Lib(
        val uniqueId: String,
        val name: String? = null,
        val artifactVersion: String? = null,
        val website: String? = null,
        val licenses: List<String> = emptyList(),
    )

    @Serializable
    private class Lic(val name: String? = null, val url: String? = null, val content: String? = null)

    @Serializable
    private class Notices(val texts: Map<String, String> = emptyMap(), val notices: List<Notice> = emptyList())

    @Serializable
    private class Notice(val name: String, val text: String, val from: List<String> = emptyList())

    /** The libraries in aboutlibraries.json, by name. */
    fun libraries(definitions: String): List<Item> {
        val d = json.decodeFromString<Definitions>(definitions)
        return d.libraries.map { lib ->
            Item(
                key = "lib:" + lib.uniqueId,
                // A POM can leave the name out, or leave it as an unfilled ${...}: then the coordinates are the name.
                name = lib.name?.trim()?.takeIf { it.isNotEmpty() && "\${" !in it } ?: lib.uniqueId,
                coordinates = listOfNotNull(lib.uniqueId, lib.artifactVersion?.takeIf { it.isNotBlank() }).joinToString(":"),
                website = webAddress(lib.website),
                licences = lib.licenses.map { id ->
                    val l = d.licenses[id]
                    Licence(l?.name?.takeIf { it.isNotBlank() } ?: id, webAddress(l?.url), l?.content?.takeIf { it.isNotBlank() })
                },
            )
        }.sortedWith(byName)
    }

    /** The open-source code inside Google's libraries, from google_notices.json: one row for each name and text. */
    fun googleNotices(notices: String): List<Item> {
        val n = json.decodeFromString<Notices>(notices)
        return n.notices.map {
            Item(
                key = "google:${it.name}:${it.text}",
                name = it.name,
                coordinates = null,
                website = null,
                licences = listOf(Licence("Licence and notice", null, n.texts[it.text]?.takeIf { t -> t.isNotBlank() })),
                inside = it.from.sorted(),
            )
        }.sortedWith(byName)
    }

    /** The rows whose name or coordinates contain [query], ignoring case. A blank query keeps all of them. */
    fun filter(items: List<Item>, query: String): List<Item> {
        val q = query.trim()
        if (q.isEmpty()) return items
        return items.filter { it.name.contains(q, ignoreCase = true) || it.coordinates?.contains(q, ignoreCase = true) == true }
    }

    /**
     * A licence text in paragraphs, to draw one at a time (Kotlin's is 112 KB). Each keeps its own line breaks, without
     * the indent all its lines share, so the text fits a phone without changing a word.
     */
    fun paragraphs(text: String): List<String> =
        text.replace("\r\n", "\n").split(Regex("\n[ \t]*\n")).map { it.trimIndent().trim('\n') }.filter { it.isNotBlank() }

    private val byName = compareBy<Item, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.key }

    /** Only a web address becomes a link: a POM can say anything (javascript:, file:, an e-mail address). */
    private fun webAddress(url: String?): String? = url?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
}
