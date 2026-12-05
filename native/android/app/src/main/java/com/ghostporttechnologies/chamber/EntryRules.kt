package com.ghostporttechnologies.chamber

/**
 * T-0533: what may come into Chamber from outside, apart from Android so it is unit tested.
 *
 * MainActivity is exported (the launcher, notifications and the Quick Settings long-press must reach it), so any app can
 * start it with any intent. From such an intent Chamber takes one word, and only words that open a page are known. Lock,
 * unlock, driving and every answer (approve, allow, run) never come in this way: the tiles and shortcuts that lock or
 * start driving run inside Chamber (TileServices bound only by Android, an activity that isn't exported), so no other app
 * can hold your alerts by starting driving mode, or turn anything off.
 */
object EntryRules {
    /** A page an outside intent may open. Nothing here changes anything. */
    enum class Page { Questions, Settings }

    /** Android's own action for a long-press on one of Chamber's Quick Settings tiles. */
    const val TILE_PREFERENCES = "android.service.quicksettings.action.QS_TILE_PREFERENCES"

    /** The page for an intent's action and its one word, or null: anything else is ignored. */
    fun page(action: String?, word: String?): Page? = when {
        action == TILE_PREFERENCES -> Page.Settings
        word == "questions" -> Page.Questions
        word == "settings" -> Page.Settings
        else -> null
    }

    /** What Chamber's own Quick Settings tiles show, from the phone's state. */
    enum class TileState { Unavailable, Inactive, Active }

    /** "Lock Chamber": nothing to lock before sign-in; active while locked (a tap then only opens the unlock screen). */
    fun lockTile(signedIn: Boolean, locked: Boolean): TileState = when {
        !signedIn -> TileState.Unavailable
        locked -> TileState.Active
        else -> TileState.Inactive
    }

    /** "Chamber driving": unavailable while driving mode is turned off in Settings, active while it holds alerts. */
    fun driveTile(off: Boolean, driving: Boolean): TileState = when {
        off -> TileState.Unavailable
        driving -> TileState.Active
        else -> TileState.Inactive
    }
}
