package com.ghostporttechnologies.chamber

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Build
import android.view.WindowManager

/**
 * T-0528: Chamber's screens never show in Android's recent-apps view, where anyone glancing at the phone could read a chat
 * or a command. On Android 13 and later the activity asks for no picture there: the card stays blank and screenshots of
 * Chamber still work. Android 8 to 12 have no such switch, so FLAG_SECURE is the only way, and there it also blocks
 * screenshots and screen recordings of Chamber.
 */
object RecentApps {
    /** Whether this Android version needs FLAG_SECURE to keep the card blank. */
    fun needsSecureFlag(sdk: Int): Boolean = sdk < Build.VERSION_CODES.TIRAMISU

    /**
     * Call in every activity's onCreate, before anything is drawn. The choice is [needsSecureFlag]'s, so its unit test
     * tests what runs. (Lint can't see that it is false only on API 33+, where setRecentsScreenshotEnabled exists.)
     */
    @SuppressLint("NewApi")
    fun hide(activity: Activity) {
        if (needsSecureFlag(Build.VERSION.SDK_INT)) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else activity.setRecentsScreenshotEnabled(false)
    }
}
