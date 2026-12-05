package com.ghostporttechnologies.chamber

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * T-0533: no intent from another app can approve, allow, run, unlock, lock, start driving or turn protection off.
 * Two checks: what the one public entry (MainActivity) takes from an intent, and that the manifest opens nothing else.
 */
class EntryRulesTest {

    @Test fun anOutsideIntentCanOnlyOpenAPage() {
        assertEquals(EntryRules.Page.Questions, EntryRules.page(null, "questions"))
        assertEquals(EntryRules.Page.Settings, EntryRules.page(null, "settings"))
        assertEquals("a tile's long-press", EntryRules.Page.Settings, EntryRules.page(EntryRules.TILE_PREFERENCES, null))
        val doers = listOf("lock", "unlock", "drive", "driving", "notdriving", "off", "protection-off", "approve", "allow", "deny",
            "run", "answer", "signout", "Questions", "settings ", "", null)
        for (word in doers) assertNull("\"$word\" must open nothing", EntryRules.page(null, word))
        // The shortcuts' own actions mean nothing to MainActivity: they work only through ShortcutActivity, which isn't exported.
        assertNull(EntryRules.page(ShortcutActivity.LOCK, null))
        assertNull(EntryRules.page(ShortcutActivity.DRIVE, null))
    }

    @Test fun tilesShowTheirState() {
        assertEquals(EntryRules.TileState.Unavailable, EntryRules.lockTile(signedIn = false, locked = false))
        assertEquals(EntryRules.TileState.Inactive, EntryRules.lockTile(signedIn = true, locked = false))
        assertEquals(EntryRules.TileState.Active, EntryRules.lockTile(signedIn = true, locked = true))
        assertEquals(EntryRules.TileState.Unavailable, EntryRules.driveTile(off = true, driving = false))
        assertEquals(EntryRules.TileState.Inactive, EntryRules.driveTile(off = false, driving = false))
        assertEquals(EntryRules.TileState.Active, EntryRules.driveTile(off = false, driving = true))
    }

    @Test fun theManifestOpensNothingElseToOtherApps() {
        val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
            .parse(File("src/main/AndroidManifest.xml"))
        val android = "http://schemas.android.com/apk/res/android"
        val open = mutableMapOf<String, String?>() // exported component -> the permission that guards it
        for (tag in listOf("activity", "service", "receiver", "provider")) {
            val nodes = doc.getElementsByTagName(tag)
            for (i in 0 until nodes.length) {
                val e = nodes.item(i) as org.w3c.dom.Element
                if (e.getAttributeNS(android, "exported") == "true") {
                    open[e.getAttributeNS(android, "name")] = e.getAttributeNS(android, "permission").ifEmpty { null }
                }
            }
        }
        assertEquals(
            "only these may be started from outside Chamber",
            mapOf(
                ".MainActivity" to null, // the launcher and notifications: takes one page word (above)
                ".LockTileService" to "android.permission.BIND_QUICK_SETTINGS_TILE", // only Android can bind a tile
                ".DriveTileService" to "android.permission.BIND_QUICK_SETTINGS_TILE",
            ),
            open,
        )
        assertTrue(File("src/main/AndroidManifest.xml").readText().contains(".ShortcutActivity\"\n            android:exported=\"false\""))
    }
}
