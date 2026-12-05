package com.ghostporttechnologies.chamber.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The open-source licences list, read from the two files the build writes (T-0425). */
class LicencesTest {

    // The shape the AboutLibraries plugin writes, cut down to what the app reads, plus fields it must ignore.
    private val definitions = """
        {"libraries":[
          {"uniqueId":"com.squareup.okhttp3:okhttp","artifactVersion":"4.12.0","name":"okhttp","website":"https://square.github.io/okhttp/","licenses":["Apache-2.0"],"developers":[]},
          {"uniqueId":"androidx.compose.material3:material3","artifactVersion":"1.4.0","name":"Compose Material3 Components","licenses":["Apache-2.0"]},
          {"uniqueId":"com.example:unnamed","artifactVersion":"1.0","name":"${'$'}{project.artifactId}","licenses":["Apache-2.0"]},
          {"uniqueId":"com.google.android.gms:play-services-base","artifactVersion":"18.5.0","licenses":["ASDKL"],"website":"javascript:alert(1)"},
          {"uniqueId":"google:material-design-icons","name":"Material Icons (lock, settings, back arrow)","licenses":["Apache-2.0"]},
          {"uniqueId":"com.example:odd","artifactVersion":"2","name":"Odd","licenses":["Unknown-1.0"]},
          {"uniqueId":"com.example:sly","artifactVersion":"1","name":"Sly","licenses":["Sly-1.0"]}
        ],
        "licenses":{
          "Apache-2.0":{"name":"Apache License 2.0","url":"https://www.apache.org/licenses/LICENSE-2.0","content":"Apache text","hash":"Apache-2.0"},
          "ASDKL":{"name":"Android Software Development Kit License","url":"https://developer.android.com/studio/terms","content":" "},
          "Sly-1.0":{"name":"Sly","url":"javascript:alert(1)","content":"text"}
        }}
    """.trimIndent()

    private val notices = """
        {"texts":{"a1":"MIT text","b2":"Apache text","c3":"Apache text, older copy"},
         "notices":[
           {"name":"Guava JDK5","text":"b2","from":["play-services-tasks-18.2.0","play-services-base-18.5.0"]},
           {"name":"Animal Sniffer","text":"a1","from":["play-services-base-18.5.0"]},
           {"name":"Guava JDK5","text":"c3","from":["firebase-iid-interop-17.1.0"]},
           {"name":"Lost","text":"zz","from":["x-1"]}
         ]}
    """.trimIndent()

    @Test fun librariesComeOutByNameWithTheirLicenceText() {
        val libs = Licences.libraries(definitions)
        assertEquals(
            listOf("com.example:unnamed", "com.google.android.gms:play-services-base", "Compose Material3 Components",
                "Material Icons (lock, settings, back arrow)", "Odd", "okhttp", "Sly"),
            libs.map { it.name },
        )
        val okhttp = libs.single { it.name == "okhttp" }
        assertEquals("com.squareup.okhttp3:okhttp:4.12.0", okhttp.coordinates)
        assertEquals("https://square.github.io/okhttp/", okhttp.website)
        assertEquals(listOf(Licences.Licence("Apache License 2.0", "https://www.apache.org/licenses/LICENSE-2.0", "Apache text")), okhttp.licences)
        assertEquals("google:material-design-icons", libs.single { it.name.startsWith("Material Icons") }.coordinates)
    }

    @Test fun aMissingOrOddFieldNeverShowsWrongly() {
        val libs = Licences.libraries(definitions)
        val gms = libs.single { it.name == "com.google.android.gms:play-services-base" } // no name: its coordinates
        assertNull("only web addresses become links", gms.website)
        assertNull("a blank text is no text", gms.licences.single().text)
        val odd = libs.single { it.name == "Odd" }.licences.single() // a licence id the file has no entry for
        assertEquals(Licences.Licence("Unknown-1.0", null, null), odd)
        assertNull("a licence's address is a link only if it is a web address", libs.single { it.name == "Sly" }.licences.single().url)
    }

    @Test fun googleNoticesKeepEachTextAndWhereItIs() {
        val inside = Licences.googleNotices(notices)
        assertEquals(listOf("Animal Sniffer", "Guava JDK5", "Guava JDK5", "Lost"), inside.map { it.name })
        val guava = inside.filter { it.name == "Guava JDK5" }
        assertEquals(setOf("Apache text", "Apache text, older copy"), guava.map { it.licences.single().text }.toSet())
        assertEquals(listOf("play-services-base-18.5.0", "play-services-tasks-18.2.0"), guava.single { it.licences.single().text == "Apache text" }.inside)
        assertNull(inside.single { it.name == "Lost" }.licences.single().text)
        assertEquals("every row has its own key", inside.size, inside.map { it.key }.toSet().size)
    }

    @Test fun theFilterMatchesNamesAndCoordinates() {
        val libs = Licences.libraries(definitions)
        assertEquals(listOf("okhttp"), Licences.filter(libs, " OKHTTP ").map { it.name })
        assertEquals(listOf("Compose Material3 Components"), Licences.filter(libs, "material3").map { it.name })
        assertEquals(libs, Licences.filter(libs, "  "))
        assertTrue(Licences.filter(libs, "nothing like this").isEmpty())
    }

    @Test fun licenceTextsSplitIntoParagraphsWithoutChangingAWord() {
        val text = "                                 Apache License\n                           Version 2.0, January 2004\n\n" +
            "   1. Definitions.\n\n      \"License\" shall mean the terms\n      and conditions.\r\n\r\n\n"
        val p = Licences.paragraphs(text)
        assertEquals(listOf("      Apache License\nVersion 2.0, January 2004", "1. Definitions.", "\"License\" shall mean the terms\nand conditions."), p)
        val words = { s: String -> s.split(Regex("\\s+")).filter { it.isNotEmpty() } }
        assertEquals(words(text), words(p.joinToString("\n\n")))
        assertTrue(Licences.paragraphs("\n \n").isEmpty())
    }
}
