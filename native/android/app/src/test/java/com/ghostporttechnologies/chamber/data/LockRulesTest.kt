package com.ghostporttechnologies.chamber.data

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone's own lock (T-0527): what the unlock screen says, and when a lock waiting on the phone counts as sent. */
class LockRulesTest {

    @Test fun theUnlockScreenSaysWhyItLocked() {
        assertEquals("You locked it.", LockRules.why("manual"))
        assertEquals("It locked after a while without use.", LockRules.why("idle"))
        assertEquals("It locked because Chamber was closed or in the background.", LockRules.why("reopen"))
        assertEquals("Chamber locked it.", LockRules.why(null)) // no reason given, or one this app doesn't know yet
        assertEquals("Chamber locked it.", LockRules.why("audit"))
    }

    @Test fun aWaitingLockIsSentOnlyWhenChamberHasIt() {
        assertEquals(LockRules.Sent.Done, LockRules.sent(200))
        assertEquals("already locked, by an earlier try or Chamber's own rules", LockRules.Sent.Done, LockRules.sent(423))
        assertEquals(LockRules.Sent.SignedOut, LockRules.sent(401))
        for (status in listOf(0, 429, 500, 502, 503, 400, 403)) {
            assertEquals("status $status keeps it waiting", LockRules.Sent.Retry, LockRules.sent(status))
        }
    }

    @Test fun onlyTypingKeysCountAsUse() {
        assertTrue(LockRules.countsAsUse(KeyEvent.KEYCODE_A, printing = true))
        assertTrue(LockRules.countsAsUse(KeyEvent.KEYCODE_DEL, printing = false))
        assertTrue(LockRules.countsAsUse(KeyEvent.KEYCODE_ENTER, printing = false))
        for (key in listOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_CAMERA, KeyEvent.KEYCODE_POWER)) {
            assertFalse("key $key in a pocket", LockRules.countsAsUse(key, printing = false))
        }
    }
}
