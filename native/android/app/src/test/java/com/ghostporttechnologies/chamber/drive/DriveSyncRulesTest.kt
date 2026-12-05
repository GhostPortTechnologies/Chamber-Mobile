package com.ghostporttechnologies.chamber.drive

import com.ghostporttechnologies.chamber.drive.DriveSyncRules.Change
import com.ghostporttechnologies.chamber.drive.DriveSyncRules.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** T-0529: what Chamber is told when driving mode changes, and what its answer means. */
class DriveSyncRulesTest {

    private val now = 1_000_000_000L
    private val idle = DriveState()

    @Test fun eachDrivingChangeIsOneChangeForChamber() {
        val byHand = DriveRules.drivingByHand(idle)
        assertEquals("I'm driving now", Change(driving = true), DriveSyncRules.change(idle, byHand, now))
        val inCar = DriveRules.entered(idle, now)
        assertEquals("the phone noticed a vehicle", Change(driving = true), DriveSyncRules.change(idle, inCar, now))
        assertEquals("I'm not driving (a pause)", Change(driving = false), DriveSyncRules.change(byHand, DriveRules.notDriving(byHand, now), now))
        assertEquals("the trip ended", Change(driving = false), DriveSyncRules.change(inCar, DriveRules.left(inCar, now), now))
        assertEquals("turned off (only possible when not driving)", Change(mode = "off"), DriveSyncRules.change(idle, DriveRules.turnedOff(idle, now), now))
        assertNull("turning off while driving is refused, so nothing changes for Chamber", DriveSyncRules.change(byHand, DriveRules.turnedOff(byHand, now), now))
        assertEquals("turned back on, not driving", Change(mode = "on"), DriveSyncRules.change(DriveRules.turnedOff(idle, now), idle, now))
    }

    @Test fun whatChangesNothingForChamberSendsNothing() {
        assertNull(DriveSyncRules.change(idle, idle, now))
        val byHand = DriveRules.drivingByHand(idle)
        assertNull("still driving", DriveSyncRules.change(byHand, DriveRules.entered(byHand, now), now))
        assertNull("a push held while driving", DriveSyncRules.change(byHand, byHand.copy(held = 3), now))
    }

    @Test fun aWaitingChangeAndANewerOneAreToldOnce() {
        assertEquals(Change(driving = false), DriveSyncRules.merge(Change(driving = true), Change(driving = false)))
        assertEquals(Change(driving = false, mode = "off"), DriveSyncRules.merge(Change(mode = "off"), Change(driving = false)))
        assertEquals(Change(driving = true), DriveSyncRules.merge(null, Change(driving = true)))
    }

    @Test fun chambersAnswer() {
        assertEquals(Outcome.Sent, DriveSyncRules.outcome(200))
        assertEquals("locked: kept until the unlock", Outcome.AfterUnlock, DriveSyncRules.outcome(423))
        assertEquals(Outcome.Drop, DriveSyncRules.outcome(401))
        assertEquals(Outcome.Drop, DriveSyncRules.outcome(400))
        for (status in listOf(0, 429, 500, 502, 503)) assertEquals("status $status", Outcome.Retry, DriveSyncRules.outcome(status))
    }
}
