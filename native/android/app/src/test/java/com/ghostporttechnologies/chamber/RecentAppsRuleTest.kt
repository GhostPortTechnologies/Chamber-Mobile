package com.ghostporttechnologies.chamber

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** T-0528: which Android versions need FLAG_SECURE to keep Chamber's recent-apps card blank. */
class RecentAppsRuleTest {

    @Test fun android8To12NeedTheSecureFlagAndLaterOnesDont() {
        assertTrue(RecentApps.needsSecureFlag(26)) // Android 8, the oldest the app runs on
        assertTrue(RecentApps.needsSecureFlag(32)) // Android 12L
        assertFalse(RecentApps.needsSecureFlag(33)) // Android 13: setRecentsScreenshotEnabled(false) instead
        assertFalse(RecentApps.needsSecureFlag(36))
    }
}
