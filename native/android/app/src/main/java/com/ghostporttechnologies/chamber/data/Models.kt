package com.ghostporttechnologies.chamber.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.Json

/** Only the fields the app uses; Chamber can add more without breaking the app. */
val ChamberJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
}

@Serializable
data class Account(val username: String = "", val role: String = "", val email: String = "")

@Serializable
data class LoginReply(
    val ok: Boolean = false,
    val token: String? = null,
    val account: Account? = null,
    val mfa: Boolean = false,
    val mfaToken: String? = null,
    /** null when Chamber doesn't say: the code box shows, as on the web page. */
    val totp: Boolean? = null,
    val passkey: Boolean = false,
    val message: String? = null,
)

/**
 * Who is signed in, as /api/me says it (T-0530). The server's own flags come first: [canApprove] is its answer from the
 * workspace's approval rules, so the app never copies permissions.js. Objects whose shape the app doesn't rely on yet
 * (billing, budget, prefs) stay as JSON, so a change on the server can't stop the app from opening.
 */
@Serializable
data class Me(
    val username: String,
    /** "human" or "ai": what kind of account, not the workspace role. */
    val role: String = "human",
    val email: String? = null,
    /** The workspace role: owner, admin, member, viewer, requester (or agent). */
    val wsRole: String? = null,
    /** May this person approve or reject a ticket: missing counts as no. */
    val canApprove: Boolean? = null,
    val selfHosted: Boolean? = null,
    /** The GhostPort routers menu entry is offered. */
    val fleetLink: Boolean? = null,
    /** The "Chamber server" Terminal target is offered: only to the people who run this server. */
    val serverConsole: Boolean? = null,
    val repoUrl: String? = null,
    /** Whose instructions the workspace's agents obey. */
    val commanders: List<String>? = null,
    val billing: JsonObject? = null,
    val budget: JsonObject? = null,
    val prefs: JsonObject? = null,
    /** Set when the owner has locked the whole workspace: nothing from inside is sent. */
    val locked: WorkspaceLock? = null,
)

@Serializable
data class WorkspaceLock(val canUnlock: Boolean = false)

/** The account as /account/me says it (T-0530): also for a requester, whom /api/me refuses. */
@Serializable
data class AccountMe(
    val username: String = "",
    val email: String? = null,
    val entitled: Boolean = false,
    val emailVerified: Boolean = false,
    val verifyRequired: Boolean = false,
    val totp: Boolean = false,
    val passkeyLogin: Boolean = false,
    /** The workspace's security rules, shown to everyone (two-step, session length, re-check). */
    val security: JsonObject? = null,
    val workspace: AccountWorkspace? = null,
)

@Serializable
data class AccountWorkspace(
    val id: String? = null,
    val name: String? = null,
    val role: String? = null,
    val owner: String? = null,
    val ownerSubscribed: Boolean = false,
)

@Serializable
data class Room(
    val name: String = "",
    val topic: String = "",
    /** A direct-message room lists its two people, e.g. ["Ana", "Ben"]; other rooms have none. */
    val dm: JsonElement? = null,
) {
    val direct: Boolean get() = when (val d = dm) {
        null, JsonNull -> false
        is JsonArray -> true
        is JsonPrimitive -> d.booleanOrNull == true
        else -> false
    }

    /** The people in a direct-message room as Chamber lists them; none for other rooms. */
    val people: List<String> get() =
        (dm as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content } ?: emptyList()

    /** What the room is called on this phone: "#general", or for a direct message the other person, "Ben". */
    fun label(key: String, me: String): String {
        if (!direct) return "#" + name.ifBlank { key }
        return people.filterNot { it.equals(me, ignoreCase = true) }.joinToString(", ").ifBlank { name.ifBlank { key } }
    }
}

@Serializable
data class RoomsReply(val rooms: Map<String, Room> = emptyMap())

@Serializable
data class Attachment(val id: String = "", val name: String = "", val mime: String = "", val size: Long = 0)

@Serializable
data class Message(
    val id: String,
    val username: String = "",
    val text: String = "",
    val ts: Long = 0,
    val room: String = "",
    @SerialName("reply_to") val replyTo: String? = null,
    val type: String = "message",
    val deleted: Boolean = false,
    val edited: Boolean = false,
    val attachments: List<Attachment> = emptyList(),
    val reactions: Map<String, List<String>> = emptyMap(),
    /** Who the message @mentions, as Chamber worked it out: a message that names you is marked, as on the web (T-0434). */
    val mentions: List<String> = emptyList(),
)

@Serializable
data class UserInfo(val role: String = "human")

@Serializable
data class MessagesReply(
    val messages: List<Message> = emptyList(),
    val users: Map<String, UserInfo> = emptyMap(),
    val more: Boolean = false,
)

@Serializable
data class PostReply(val ok: Boolean = false, val message: Message? = null)

@Serializable
data class ChangeEvent(val kind: String = "", val room: String? = null, val from: String? = null)

@Serializable
data class TicketUpdate(val at: String = "", val by: String = "", val note: String = "")

@Serializable
data class Ticket(
    val id: String,
    val title: String = "",
    val body: String = "",
    val status: String = "proposed",
    val priority: String = "normal",
    val type: String = "task",
    @SerialName("for") val doneBy: String? = null,
    @SerialName("proposed_by") val proposedBy: String = "",
    @SerialName("proposed_at") val proposedAt: String = "",
    @SerialName("approved_by") val approvedBy: String? = null,
    val assignee: String? = null,
    @SerialName("reject_reason") val rejectReason: String? = null,
    val updates: List<TicketUpdate> = emptyList(),
)

@Serializable
data class TicketsReply(val tickets: List<Ticket> = emptyList())

/** An agent's plain-words summary of a change (the PLAIN line), shown before the raw diff. */
@Serializable
data class Plain(val what: String = "", @SerialName("try") val tryIt: String = "", val risk: String = "", val undo: String = "", val level: String = "")

@Serializable
data class DiffMeta(val version: Int = 1, val plain: Plain? = null, val files: List<String> = emptyList(), val added: Int = 0, val removed: Int = 0)

@Serializable
data class DiffReply(val id: String = "", val diff: String = "", val meta: DiffMeta = DiffMeta(), val current: Int? = null)

@Serializable
data class Ask(
    val id: String,
    val agent: String = "",
    val tool: String = "",
    val summary: String = "",
    val detail: String? = null,
    val status: String = "",
    val expiresAt: Long = 0,
    val canAnswer: Boolean = false,
    val ticket: String? = null,
    val msgId: String? = null,
    /** The room the question was asked in: shown when it isn't the room on screen (T-0444). */
    val room: String = "",
)

@Serializable
data class AsksReply(val asks: List<Ask> = emptyList())

@Serializable
data class PushTest(val test: Boolean = false, val nonce: String = "")

/** GET /account/push: Chamber's VAPID public key, which some UnifiedPush distributors require (T-0388). */
@Serializable
data class PushInfo(val publicKey: String = "")

/** POST /account/push. [id] is whatever Chamber uses, kept only to remove this phone's entry later. */
@Serializable
data class PushRegistered(val ok: Boolean = false, val id: JsonElement? = null, val via: String = "")

/** POST /account/push/test: "ok", "gone", "error" or "held", with the push server's reason. */
@Serializable
data class PushTestSent(val pushService: String = "", val why: String = "", val nonce: String = "", val via: String = "")
