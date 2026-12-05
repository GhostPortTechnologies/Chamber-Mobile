package com.ghostporttechnologies.chamber.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T-0530: the workspace role and Approve, from saved /api/me and /account/me replies in the shapes server.js and
 * accounts.js send (names and addresses made up).
 */
class RolesTest {

    private fun me(json: String) = ChamberJson.decodeFromString<Me>(json)
    private fun account(json: String) = ChamberJson.decodeFromString<AccountMe>(json)

    private val owner = me("""{"username":"ana","role":"human","email":"ana@example.com","accounts":true,"selfHosted":false,
        "billing":{"state":"ok","access":"full","payer":"ana","isPayer":true,"trial":false},"commanders":["ana"],"serverConsole":true,
        "fleetLink":true,"canApprove":true,"budget":{"monthlyCents":5000,"spentCents":1200,"over":false},
        "repoUrl":"https://github.com/example/app","wsRole":"owner","prefs":{"plain":true}}""")
    private val admin = me("""{"username":"ben","role":"human","accounts":true,"canApprove":true,"wsRole":"admin","prefs":{}}""")
    private val member = me("""{"username":"cy","role":"human","accounts":true,"canApprove":true,"wsRole":"member"}""")
    private val viewer = me("""{"username":"vic","role":"human","accounts":true,"canApprove":false,"wsRole":"viewer"}""")
    private val namedViewer = me("""{"username":"val","role":"human","accounts":true,"canApprove":true,"wsRole":"viewer"}""")
    private val agent = me("""{"username":"build-agent","role":"ai","accounts":true,"canApprove":false,"wsRole":"agent","mayAsk":true,"peers":["review-bot"]}""")
    private val lockedWorkspace = me("""{"username":"ana","role":"human","email":null,"accounts":true,"wsRole":"owner","locked":{"canUnlock":true}}""")
    // A requester gets 403 from /api/me; /account/me still answers.
    private val requester = account("""{"email":"rita@example.com","username":"rita","role":"human","entitled":true,"subStatus":null,
        "emailVerified":true,"verifyRequired":true,"totp":false,"passkeyLogin":false,"needsTotp":false,"security":{"twoFactor":"optional"},
        "workspace":{"id":"w1","name":"Acme","role":"requester","owner":"ana","ownerSubscribed":true}}""")

    @Test fun theServersFlagsAreRead() {
        assertEquals("owner", owner.wsRole)
        assertEquals(true, owner.serverConsole)
        assertEquals(true, owner.fleetLink)
        assertEquals(listOf("ana"), owner.commanders)
        assertEquals("https://github.com/example/app", owner.repoUrl)
        assertNotNull(owner.billing); assertNotNull(owner.budget); assertNotNull(owner.prefs)
        assertNull("not sent to an admin", admin.serverConsole)
        assertEquals(true, lockedWorkspace.locked?.canUnlock)
    }

    @Test fun aChangedShapeOnTheServerCantStopSignIn() {
        // Billing as text instead of an object would fail; anything else new or missing is fine.
        val odd = me("""{"username":"ana","wsRole":"owner","canApprove":true,"somethingNew":{"x":1},"budget":null}""")
        assertTrue(Roles.mayDecide(odd))
        assertNull(odd.budget)
    }

    @Test fun approveFollowsTheServersAnswerOnly() {
        assertTrue(Roles.mayDecide(owner)); assertNull(Roles.decideOff(owner, null))
        assertTrue(Roles.mayDecide(admin))
        assertTrue(Roles.mayDecide(member))
        assertTrue("a viewer the approval rules name", Roles.mayDecide(namedViewer))
        assertFalse(Roles.mayDecide(viewer))
        assertTrue(Roles.decideOff(viewer, null)!!.startsWith("You're a viewer here"))
        assertFalse(Roles.mayDecide(agent))
        assertEquals("Agents can't approve: a person decides.", Roles.decideOff(agent, null))
        assertFalse("a locked workspace", Roles.mayDecide(lockedWorkspace))
        assertTrue(Roles.decideOff(lockedWorkspace, null)!!.contains("locked by its owner"))
    }

    @Test fun missingFlagsCountAsNo() {
        val noFlag = me("""{"username":"cy","wsRole":"member"}""") // an older server, or a reply cut short
        assertFalse(Roles.mayDecide(noFlag))
        assertTrue(Roles.decideOff(noFlag, null)!!.startsWith("The workspace's approval rules don't include you"))
        assertFalse(Roles.mayDecide(null))
        assertTrue(Roles.decideOff(null, null)!!.startsWith("Chamber hasn't said yet"))
    }

    @Test fun aRequestersRoleComesFromTheirAccount() {
        assertEquals("requester", Roles.role(null, requester))
        assertTrue(Roles.decideOff(null, requester)!!.startsWith("You're a requester here"))
        assertEquals("owner", Roles.role(owner, requester)) // /api/me wins when there is one
        assertTrue(Roles.isOwner(owner, null)); assertFalse(Roles.isOwner(admin, null))
        assertTrue(Roles.isOwnerOrAdmin(admin, null)); assertFalse(Roles.isOwnerOrAdmin(member, null))
        assertTrue(requester.emailVerified); assertEquals("Acme", requester.workspace?.name)
    }
}
