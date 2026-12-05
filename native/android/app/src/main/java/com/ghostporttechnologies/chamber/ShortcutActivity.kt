package com.ghostporttechnologies.chamber

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.ghostporttechnologies.chamber.data.Chamber
import com.ghostporttechnologies.chamber.data.ScreenLock
import com.ghostporttechnologies.chamber.drive.Drive
import com.ghostporttechnologies.chamber.drive.DriveRules
import com.ghostporttechnologies.chamber.push.Notifier
import kotlinx.coroutines.launch

/**
 * T-0533: the launcher shortcuts "Lock now" and "I'm driving now" (long-press Chamber's icon). Not exported: the launcher
 * starts a shortcut as Chamber itself, and no other app can start this, so nothing outside Chamber can lock it or hold
 * your alerts. It does its one thing and closes; it shows nothing.
 */
class ShortcutActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when (intent?.action) {
            LOCK -> if (Chamber.vault(this).read() != null) {
                ScreenLock.lockHere(this, "") // on the phone first; Android sends it to Chamber (T-0527)
                Notifier.clearAll(this)
                QuickTiles.refresh(this)
                Toast.makeText(this, "Chamber is locked.", Toast.LENGTH_SHORT).show()
            }
            DRIVE -> {
                val app = applicationContext
                QuickTiles.scope.launch { Drive.update(app, DriveRules::drivingByHand) }
                Toast.makeText(this, "Driving mode: Chamber holds your alerts until you stop.", Toast.LENGTH_SHORT).show()
            }
        }
        finish()
    }

    companion object {
        const val LOCK = "com.ghostporttechnologies.chamber.shortcut.LOCK"
        const val DRIVE = "com.ghostporttechnologies.chamber.shortcut.DRIVE"

        /**
         * Published from code, not shortcuts.xml: the test build's package name ends in .dev, which a static file can't
         * follow. Safe to call on every start.
         */
        fun publish(context: Context) {
            fun shortcut(id: String, label: String, long: String, icon: Int, action: String) =
                ShortcutInfoCompat.Builder(context, id)
                    .setShortLabel(label)
                    .setLongLabel(long)
                    .setIcon(IconCompat.createWithResource(context, icon))
                    .setIntent(Intent(context, ShortcutActivity::class.java).setAction(action))
                    .build()
            runCatching {
                ShortcutManagerCompat.setDynamicShortcuts(context, listOf(
                    shortcut("lock", "Lock now", "Lock Chamber now", R.drawable.ic_tile_lock, LOCK),
                    shortcut("drive", "I'm driving now", "Chamber: I'm driving now", R.drawable.ic_tile_drive, DRIVE),
                ))
            }
        }
    }
}
