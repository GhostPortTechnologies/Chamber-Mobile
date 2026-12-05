package com.ghostporttechnologies.chamber

import android.os.Build
import android.view.WindowManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * T-0528, on emulators: CI runs it on Android 8 (API 26) and 12L (API 32), which the test phone can't, and on Android 14
 * (API 34), the phone's path. Below 13 Chamber's window must be secure, which is what keeps its recent-apps card blank. On
 * Android 13 and later it must not be, so screenshots keep working; the card is kept blank another way there.
 */
@RunWith(AndroidJUnit4::class)
class RecentAppsTest {

    @Test
    fun theWindowIsSecureExactlyWhereThatIsTheOnlyWayToKeepTheCardBlank() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val secure = (activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
                assertEquals("FLAG_SECURE on Android API ${Build.VERSION.SDK_INT}", Build.VERSION.SDK_INT < 33, secure)
            }
        }
    }
}
