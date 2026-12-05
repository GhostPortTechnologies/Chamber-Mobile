package com.ghostporttechnologies.chamber

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.ghostporttechnologies.chamber.data.Chamber
import com.ghostporttechnologies.chamber.data.ScreenLock
import com.ghostporttechnologies.chamber.drive.Drive
import com.ghostporttechnologies.chamber.drive.DriveRules
import com.ghostporttechnologies.chamber.push.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * T-0533: Lock and driving mode one tap away in Quick Settings, also with Chamber closed and the phone locked. Only
 * Android can bind these services (BIND_QUICK_SETTINGS_TILE), so no other app can tap them.
 */
object QuickTiles {
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Asks Android to redraw both tiles: after a lock, an unlock or a driving change made anywhere in Chamber. */
    fun refresh(context: Context) {
        for (service in listOf(LockTileService::class.java, DriveTileService::class.java)) {
            runCatching { TileService.requestListeningState(context, ComponentName(context, service)) }
        }
    }

    /** Opens Chamber from a tile (Android asks for the phone's unlock first) and closes the panel. */
    @SuppressLint("StartActivityAndCollapseDeprecated")
    internal fun open(service: TileService, word: String?) {
        val intent = Intent(service, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .apply { if (word != null) putExtra(Notifier.EXTRA_OPEN, word) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            service.startActivityAndCollapse(
                PendingIntent.getActivity(service, if (word == null) 1 else 2, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        } else {
            @Suppress("DEPRECATION") service.startActivityAndCollapse(intent)
        }
    }

    internal fun show(tile: Tile?, state: EntryRules.TileState, label: String, subtitle: String) {
        tile ?: return
        tile.state = when (state) {
            EntryRules.TileState.Unavailable -> Tile.STATE_UNAVAILABLE
            EntryRules.TileState.Inactive -> Tile.STATE_INACTIVE
            EntryRules.TileState.Active -> Tile.STATE_ACTIVE
        }
        tile.label = label
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = subtitle
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) tile.stateDescription = subtitle // what TalkBack reads
        tile.updateTile()
    }
}

/** "Lock Chamber": locks at once, from anywhere, with the same lock as the button in the app (T-0527's mark). */
class LockTileService : TileService() {

    override fun onStartListening() {
        val state = EntryRules.lockTile(Chamber.vault(this).read() != null, ScreenLock.read(this) != null)
        QuickTiles.show(qsTile, state, "Lock Chamber", when (state) {
            EntryRules.TileState.Unavailable -> "Not signed in"
            EntryRules.TileState.Active -> "Locked"
            EntryRules.TileState.Inactive -> "Tap to lock"
        })
    }

    override fun onClick() {
        when (EntryRules.lockTile(Chamber.vault(this).read() != null, ScreenLock.read(this) != null)) {
            EntryRules.TileState.Unavailable -> Unit
            EntryRules.TileState.Active -> QuickTiles.open(this, null) // already locked: Chamber opens on its unlock screen
            EntryRules.TileState.Inactive -> {
                ScreenLock.lockHere(this, "") // on the phone first; Android sends it to Chamber (T-0527)
                Notifier.clearAll(this)
                onStartListening()
            }
        }
    }
}

/** "Chamber driving": a tap starts driving; while driving, a tap opens the "I'm not driving" check in Chamber. */
class DriveTileService : TileService() {

    override fun onStartListening() {
        val s = Drive.load(this)
        val state = EntryRules.driveTile(s.off, DriveRules.driving(s, System.currentTimeMillis()))
        QuickTiles.show(qsTile, state, "Chamber driving", when (state) {
            EntryRules.TileState.Unavailable -> "Off in Settings"
            EntryRules.TileState.Active -> "Holding alerts"
            EntryRules.TileState.Inactive -> "Tap when you drive"
        })
    }

    override fun onClick() {
        val s = Drive.load(this)
        when (EntryRules.driveTile(s.off, DriveRules.driving(s, System.currentTimeMillis()))) {
            EntryRules.TileState.Unavailable -> QuickTiles.open(this, "settings")
            // Ending a drive needs the "I'm not driving" check (fingerprint or PIN), which only Chamber's own screen asks.
            EntryRules.TileState.Active -> QuickTiles.open(this, null)
            EntryRules.TileState.Inactive -> {
                val app = applicationContext
                QuickTiles.scope.launch { Drive.update(app, DriveRules::drivingByHand) }
            }
        }
    }
}
