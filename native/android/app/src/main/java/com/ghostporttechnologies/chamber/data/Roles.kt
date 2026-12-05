package com.ghostporttechnologies.chamber.data

/**
 * T-0530: who this person is in the workspace, in one place for every screen. It reads the server's own flags first and
 * copies none of permissions.js: whether someone may approve depends on the workspace's approval rules, which only the
 * server knows. Anything Chamber hasn't said counts as no.
 */
object Roles {
    const val OWNER = "owner"
    const val ADMIN = "admin"
    const val MEMBER = "member"
    const val VIEWER = "viewer"
    const val REQUESTER = "requester"

    /** The workspace role: /api/me's, or /account/me's for a requester (whom /api/me refuses). Null until Chamber said. */
    fun role(me: Me?, account: AccountMe?): String? = me?.wsRole ?: account?.workspace?.role

    fun isOwner(me: Me?, account: AccountMe?) = role(me, account) == OWNER
    fun isOwnerOrAdmin(me: Me?, account: AccountMe?) = role(me, account) in setOf(OWNER, ADMIN)

    /** Approve or reject a ticket (one rule on the server, tickets.decide): only on Chamber's own yes, never for an agent. */
    fun mayDecide(me: Me?): Boolean = me != null && me.canApprove == true && me.role != "ai" && me.locked == null

    /** Why Approve and Reject are off, in one line for the person; null when they may decide. */
    fun decideOff(me: Me?, account: AccountMe?): String? = when {
        mayDecide(me) -> null
        me?.locked != null -> "The workspace is locked by its owner, so nothing can be approved now."
        me?.role == "ai" -> "Agents can't approve: a person decides."
        role(me, account) == REQUESTER -> "You're a requester here: you can send requests and follow your own, not approve."
        role(me, account) == VIEWER -> "You're a viewer here: you can approve only if the workspace's approval rules name you."
        me == null -> "Chamber hasn't said yet whether you may approve. Try again in a moment."
        else -> "The workspace's approval rules don't include you, so you can't approve. The owner can change that in Settings."
    }
}
