package com.ghostporttechnologies.chamber

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ghostporttechnologies.chamber.data.Ask
import com.ghostporttechnologies.chamber.data.ChamberApi
import com.ghostporttechnologies.chamber.data.DiffReply
import com.ghostporttechnologies.chamber.data.ChamberException
import com.ghostporttechnologies.chamber.data.LoginReply
import com.ghostporttechnologies.chamber.data.Message
import com.ghostporttechnologies.chamber.data.AccountMe
import com.ghostporttechnologies.chamber.data.Me
import com.ghostporttechnologies.chamber.data.Room
import com.ghostporttechnologies.chamber.data.Ticket
import com.ghostporttechnologies.chamber.data.WebLook
import com.ghostporttechnologies.chamber.data.Chamber
import com.ghostporttechnologies.chamber.data.ScreenLock
import com.ghostporttechnologies.chamber.drive.DriveSync
import com.ghostporttechnologies.chamber.push.Notifier
import com.ghostporttechnologies.chamber.push.Push
import com.ghostporttechnologies.chamber.data.changes
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Starting : Screen
    data class SignIn(val mfaToken: String? = null, val hint: String? = null) : Screen
    data class Chat(val room: String) : Screen
    /** [reason]: why, as Chamber says it (manual, idle, reopen); the unlock screen tells the person (T-0527). */
    data class Locked(val then: Screen, val reason: String? = null) : Screen
    data object Tickets : Screen
    /** [fromRoom]: opened from a ticket number in that room's chat, so Back returns there (T-0444). */
    data class TicketOpen(val id: String, val fromRoom: String? = null) : Screen
    data object Settings : Screen
    data object DrivingOff : Screen
    /** Settings > Open-source licences, and one entry's licence by its key (T-0425). */
    data object Licences : Screen
    data class LicenceOpen(val key: String) : Screen
}

data class ChatState(
    /** The room these messages are from: going back to the same room keeps them on screen while it refreshes. */
    val room: String = "",
    val messages: List<Message> = emptyList(),
    val roles: Map<String, String> = emptyMap(),
    val loading: Boolean = true,
    val sending: Boolean = false,
)

data class TicketView(
    val ticket: Ticket? = null,
    val change: DiffReply? = null,
    /** True once the change (or the knowledge that there is none) is on screen: approving needs it. */
    val changeChecked: Boolean = false,
)

private val OPEN_TICKETS = listOf("proposed", "approved", "in_progress")

private val EXPIRED = Regex("expired", RegexOption.IGNORE_CASE)

data class UiState(
    val screen: Screen = Screen.Starting,
    val me: String = "",
    /** Everything /api/me said: the workspace role and the server's own flags (T-0530). */
    val who: Me? = null,
    /** /account/me: the account and its workspace role; loaded alongside, never needed to open the app. */
    val account: AccountMe? = null,
    val rooms: Map<String, Room> = emptyMap(),
    val chat: ChatState = ChatState(),
    val tickets: List<Ticket> = emptyList(),
    val open: TicketView = TicketView(),
    val asks: List<Ask> = emptyList(),
    /** Agents' questions didn't load: said above the message box rather than showing an empty list (T-0444). */
    val asksProblem: String? = null,
    /** Chamber wants the password again before the last action (T-0241). */
    val recheck: Boolean = false,
    val notice: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
    /** Chamber can't be reached right now: the screens show what was loaded last. */
    val offline: Boolean = false,
    /** Done and rejected tickets are fetched only once the person asks to see them (T-0318). */
    val closedShown: Boolean = false,
)

class AppState(app: Application) : AndroidViewModel(app) {

    private val vault = Chamber.vault(app)
    private val api = Chamber.api(app)
    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()
    private var live: Job? = null
    private var presence: Job? = null
    private var afterRecheck: (suspend () -> Unit)? = null
    @Volatile private var touched = false
    /** Chamber is on screen (onStart to onStop): its presence reports run only then. */
    @Volatile private var visible = false

    // T-0434: as on the website, the Chat tab opens straight into a room: the last one opened, kept on this phone.
    private val uiPrefs = app.getSharedPreferences("ui", android.content.Context.MODE_PRIVATE)
    private fun chatRoom(): String = WebLook.roomToOpen(uiPrefs.getString("lastRoom", null), _ui.value.rooms)

    init {
        if (vault.read() == null) show(Screen.SignIn()) else start()
    }

    private fun show(screen: Screen) = _ui.update { it.copy(screen = screen, error = null, busy = false) }

    /** [signingIn]: a 401 from the sign-in itself is a wrong password or code, not "this session ended". */
    private fun fail(e: Throwable, signingIn: Boolean = false) {
        if (e is ChamberException && e.signedOut && !signingIn) return signedOut()
        if (e is ChamberException && e.locked) return locked(e.lockReason)
        if (signingIn && e is ChamberException && EXPIRED.containsMatchIn(e.message)) {
            // The code step timed out: back to the password, as the web page does.
            _ui.update { it.copy(screen = Screen.SignIn(), busy = false, error = e.message) }
            return
        }
        _ui.update { it.copy(busy = false, error = problem(e)) }
    }

    /** What to show for a failure. Test builds add what failed, so a screenshot is enough to find it. */
    private fun problem(e: Throwable): String {
        if (e is ChamberException) return e.message
        val detail = if (BuildConfig.DEBUG) "\n(${e.javaClass.simpleName}: ${e.message.orEmpty().take(200)})" else ""
        return "Something went wrong. Try again.$detail"
    }

    /** Show a message from the phone itself (e.g. why a confirmation didn't happen). */
    fun say(message: String) = _ui.update { it.copy(error = message, busy = false) }

    fun dismissError() = _ui.update { it.copy(error = null, notice = null) }

    // ── Signing in ──────────────────────────────────────────────────────────────────────────────

    fun signIn(identity: String, password: String) = work(signingIn = true) {
        finishOrAskForCode(api.login(identity, password))
    }

    fun enterCode(code: String) = work(signingIn = true) {
        val mfa = (_ui.value.screen as? Screen.SignIn)?.mfaToken ?: return@work show(Screen.SignIn())
        finishOrAskForCode(api.loginCode(mfa, code))
    }

    private fun finishOrAskForCode(reply: LoginReply) {
        when {
            // Signed in: loading the account is "opening Chamber", so a failure there gets Try again / Sign out.
            reply.token != null -> { vault.write(reply.token); _ui.update { it.copy(screen = Screen.Starting) }; start() }
            // Like the web page: the code box shows unless Chamber says this account has no authenticator code.
            reply.mfa && reply.mfaToken != null && reply.totp != false ->
                show(Screen.SignIn(reply.mfaToken, reply.message ?: "Enter the 6-digit code from your authenticator app, or a recovery code."))
            reply.mfa -> _ui.update {
                it.copy(busy = false, error = "This account signs in with a passkey only. Passkeys in the app are coming; for now add an authenticator code to your account in Chamber on the web.")
            }
            else -> _ui.update { it.copy(busy = false, error = "Chamber didn't sign you in. Try again.") }
        }
    }

    fun signOut() = work {
        api.logout()
        signedOut()
    }

    private fun signedOut() {
        live?.cancel()
        presence?.cancel()
        Push.signedOut(getApplication<Application>()) // no more pushes for this session, and its notifications leave the screen
        ScreenLock.forget(getApplication()) // a lock waiting to be sent has no session left to lock
        DriveSync.forget(getApplication()) // nor a driving change
        QuickTiles.refresh(getApplication())
        vault.clear()
        uiPrefs.edit().remove("lastRoom").apply() // the next person to sign in starts in #general
        _ui.value = UiState(screen = Screen.SignIn())
    }

    // ── Screen lock (the server's, T-0241/T-0359) ───────────────────────────────────────────────

    /** Chamber says this session is locked (its idle or reopen rule, or a lock sent earlier). */
    private fun locked(reason: String?) {
        val app = getApplication<Application>()
        ScreenLock.lockedByChamber(app, reason, _ui.value.me) // so opening Chamber with no signal opens locked too
        showLocked(ScreenLock.read(app)?.reason ?: reason)
    }

    /** Nothing of the workspace stays on screen or in the notification shade while Chamber is locked (T-0527). */
    private fun showLocked(reason: String?) {
        live?.cancel()
        Notifier.clearAll(getApplication())
        val now = _ui.value.screen
        _ui.update { it.copy(screen = if (now is Screen.Locked) now.copy(reason = reason) else Screen.Locked(now, reason), busy = false, error = null) }
    }

    fun unlock(password: String) = work {
        ScreenLock.unlock(getApplication()) { api.unlock(password) } // Chamber checks the password; the phone's lock goes only then
        DriveSync.afterUnlock(getApplication()) // a driving change Chamber refused while locked goes now (T-0529)
        QuickTiles.refresh(getApplication())
        if (_ui.value.rooms.isEmpty()) return@work start() // Chamber opened locked, so nothing was loaded yet
        val then = (_ui.value.screen as? Screen.Locked)?.then ?: Screen.Chat(chatRoom())
        _ui.update {
            val fresh = then is Screen.Chat && it.chat.room != then.room // never mix two rooms' messages
            it.copy(screen = then, busy = false, error = null, chat = if (fresh) ChatState(room = (then as Screen.Chat).room) else it.chat)
        }
        listen()
        reportPresence() // a lock answer stopped the reports; without them Chamber's "closed" rule would lock it again
        (then as? Screen.Chat)?.let { refreshChat(it.room) }
        loadAsks() // questions show in Chat, so they load with it
    }

    /** Starts the presence reports again if Chamber is on screen: after an unlock, and after signing in. */
    private fun reportPresence() {
        if (visible) foreground(true)
    }

    /**
     * Lock now (T-0527): on the phone before any network call, so it holds with no signal and after Android closes the app.
     * Android sends it to Chamber as soon as it can (ScreenLock), and the screen shows the unlock box at once.
     */
    fun lockNow() {
        ScreenLock.lockHere(getApplication(), _ui.value.me)
        showLocked("manual")
        QuickTiles.refresh(getApplication()) // the Lock Chamber tile shows "Locked"
    }

    /** Called for every touch. Only "someone used it since the last report" is sent, never what they did. */
    fun touched() { touched = true }

    /** While the app is on screen; stops in the background, so the server's "closed" lock rule can apply. */
    fun foreground(visible: Boolean) {
        this.visible = visible
        presence?.cancel()
        if (visible) recheckLock()
        if (!visible || vault.read() == null) return
        presence = viewModelScope.launch {
            while (true) {
                val active = touched.also { touched = false }
                try {
                    api.activity(active)
                } catch (e: ChamberException) {
                    if (e.locked || e.signedOut) { fail(e); return@launch }
                } catch (e: Throwable) {
                    // offline: the server counts the gap
                }
                kotlinx.coroutines.delay(30_000)
            }
        }
    }

    // ── Rooms and chat ──────────────────────────────────────────────────────────────────────────

    private fun openLocked(mark: ScreenLock.Mark) {
        _ui.update { it.copy(me = mark.username, screen = Screen.Locked(Screen.Chat(chatRoom()), mark.reason), busy = false, error = null) }
        if (!mark.sent) ScreenLock.tellChamber(getApplication()) // Android may have dropped the job with the app; asking again is harmless
    }

    /** "Try again" when opening Chamber failed (no signal, Chamber restarting): the token is kept. */
    fun retryStart() = start()

    private fun start() = work {
        // Locked on this phone: only the unlock screen, and nothing loaded, until Chamber has the password (T-0527).
        ScreenLock.read(getApplication())?.let { mark -> return@work openLocked(mark) }
        val me = try {
            api.me()
        } catch (e: ChamberException) {
            // A requester is refused /api/me: /account/me still says who they are, and the refusal says what they can do.
            if (e.status == 403) runCatching { api.accountMe() }.getOrNull()?.let { a -> _ui.update { it.copy(account = a) } }
            throw e
        }
        val rooms = api.rooms()
        _ui.update { it.copy(me = me.username, who = me, rooms = rooms) }
        viewModelScope.launch { runCatching { api.accountMe() }.onSuccess { a -> _ui.update { it.copy(account = a) } } }
        // Always the chat first: agents' questions show above its message box (T-0444), so a tap on a question's
        // notification lands there too.
        val room = chatRoom()
        _ui.update { it.copy(screen = Screen.Chat(room), chat = ChatState(room = room), busy = false, error = null) }
        listen()
        reportPresence() // also right after signing in, when onStart's reports found no sign-in yet
        loadAsks()
        refreshChat(room)
    }

    private fun listen() {
        live?.cancel()
        var connects = 0
        live = viewModelScope.launch {
            try {
                api.changes(online = { ok ->
                    _ui.update { if (it.offline == !ok) it else it.copy(offline = !ok) }
                    // Back after a gap (no signal, a Chamber restart): what changed meanwhile was never announced.
                    if (ok && connects++ > 0) viewModelScope.launch { catchUp() }
                }).collect { change ->
                    when (change.kind) {
                        "rooms" -> refreshRooms()
                        "tickets", "reviews" -> if (_ui.value.screen.let { it is Screen.Tickets || it is Screen.TicketOpen }) refreshTickets()
                        "asks" -> refreshAsks()
                        "messages" -> (_ui.value.screen as? Screen.Chat)?.let { if (change.room == null || change.room == it.room) refreshChat(it.room) }
                    }
                }
            } catch (e: ChamberException) {
                fail(e)
            }
        }
    }

    /** Reload what the current screen shows, plus the waiting-questions count. Failures stay quiet: the next change retries. */
    private suspend fun catchUp() {
        refreshRooms()
        loadAsks()
        when (val s = _ui.value.screen) {
            is Screen.Chat -> runCatching { refreshChat(s.room) }
            Screen.Tickets, is Screen.TicketOpen -> runCatching { refreshTickets() }
            else -> Unit
        }
    }

    private suspend fun refreshRooms() {
        runCatching { api.rooms() }.onSuccess { rooms -> _ui.update { it.copy(rooms = rooms) } }
    }

    fun openRoom(room: String) {
        uiPrefs.edit().putString("lastRoom", room).apply()
        _ui.update { it.copy(screen = Screen.Chat(room), chat = if (it.chat.room == room) it.chat else ChatState(room = room), error = null) }
        work { refreshChat(room) }
    }

    /** The Chat tab: the last room opened (#general the first time). */
    fun openChat() = openRoom(chatRoom())

    /**
     * A tap on a notification about an agent's question: the chat, where questions show above the message box
     * (T-0444). Never skips sign-in or the screen lock: before them, the chat opens after them anyway.
     */
    /**
     * Locked from a tile or a shortcut while Chamber stayed in memory: the unlock screen, before anything else (T-0533).
     * Called when Chamber comes back on screen, and when it gets the focus back from the Quick Settings panel.
     */
    fun recheckLock() {
        if (_ui.value.screen !is Screen.Locked) ScreenLock.read(getApplication())?.let { showLocked(it.reason) }
    }

    /** Settings, from a tile's long-press (T-0533): behind sign-in and the lock, as every page opened from outside. */
    fun openSettings() {
        when (val now = _ui.value.screen) {
            Screen.Starting, is Screen.SignIn -> Unit
            is Screen.Locked -> _ui.update { it.copy(screen = now.copy(then = Screen.Settings)) }
            else -> tab(Screen.Settings)
        }
    }

    fun openQuestions() {
        when (val now = _ui.value.screen) {
            Screen.Starting, is Screen.SignIn -> Unit
            is Screen.Locked -> if (now.then !is Screen.Chat) _ui.update { it.copy(screen = now.copy(then = Screen.Chat(chatRoom()))) }
            is Screen.Chat -> work { refreshAsks() }
            else -> { openChat(); work { refreshAsks() } }
        }
    }

    fun back() {
        when (_ui.value.screen) {
            is Screen.TicketOpen -> (_ui.value.screen as Screen.TicketOpen).fromRoom?.let { openRoom(it) } ?: tab(Screen.Tickets)
            Screen.Tickets, Screen.Settings -> openChat()
            Screen.DrivingOff, Screen.Licences -> show(Screen.Settings)
            is Screen.LicenceOpen -> show(Screen.Licences)
            else -> Unit
        }
    }

    fun tab(to: Screen) {
        show(to)
        when (to) {
            Screen.Tickets -> work { refreshTickets() }
            else -> Unit
        }
    }

    // ── Tickets: decisions only inside an opened ticket (CHAMBER-MOBILE-SOP §4) ─────────────────

    private suspend fun refreshTickets() {
        // Open tickets only, unless the person asked for the closed ones too: a fraction of the whole list.
        val tickets = if (_ui.value.closedShown) api.tickets() else OPEN_TICKETS.flatMap { api.tickets(it) }
        _ui.update { st ->
            val open = st.open.ticket?.let { cur -> tickets.firstOrNull { it.id == cur.id } }
            st.copy(tickets = tickets, open = if (open != null) st.open.copy(ticket = open) else st.open)
        }
    }

    fun showClosed(show: Boolean) {
        _ui.update { it.copy(closedShown = show) }
        if (show) work { refreshTickets() }
    }

    fun openTicket(id: String, fromRoom: String? = null) {
        val ticket = _ui.value.tickets.firstOrNull { it.id == id }
        _ui.update { it.copy(screen = Screen.TicketOpen(id, fromRoom), open = TicketView(ticket = ticket), error = null, notice = null) }
        work {
            // A ticket number tapped in chat (T-0444) may not be loaded yet, or may be closed: Chamber has no route for one
            // ticket, so it comes from the whole list.
            if (ticket == null) {
                val found = api.tickets().firstOrNull { it.id == id }
                if ((_ui.value.screen as? Screen.TicketOpen)?.id == id) _ui.update { it.copy(open = it.open.copy(ticket = found)) }
            }
            val change = api.diff(id)
            if ((_ui.value.screen as? Screen.TicketOpen)?.id == id) _ui.update { it.copy(open = it.open.copy(change = change, changeChecked = true)) }
        }
    }

    /** Called only after the person confirmed with fingerprint or PIN on the opened ticket. */
    fun decide(approve: Boolean, reason: String?) {
        val open = _ui.value.open
        val ticket = open.ticket ?: return
        if (approve && !open.changeChecked) return
        guarded {
            api.decide(ticket.id, approve, _ui.value.me, reason, open.change?.meta?.version)
            refreshTickets()
            _ui.update { it.copy(notice = if (approve) "You approved ${ticket.id}." else "You sent ${ticket.id} back.") }
        }
    }

    // ── Agents' questions ───────────────────────────────────────────────────────────────────────

    private suspend fun refreshAsks() {
        val asks = api.waitingAsks()
        _ui.update { it.copy(asks = asks, asksProblem = null) }
    }

    /** Questions load along with the chat. If that fails, it is said above the message box instead of hidden. */
    private suspend fun loadAsks() {
        try {
            refreshAsks()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val why = (e as? ChamberException)?.message?.let { ": $it" } ?: ". It tries again when Chamber reconnects."
            _ui.update { it.copy(asksProblem = "Agents' questions didn't load$why") }
        }
    }

    /** Allow is called only after the fingerprint or PIN confirmation; Deny needs none. */
    fun answer(ask: Ask, allow: Boolean) = guarded {
        api.answer(ask.id, allow)
        refreshAsks()
        _ui.update { it.copy(notice = if (allow) "Allowed once: ${ask.id}." else "You said no to ${ask.id}.") }
    }

    // ── Password re-check: Chamber asks again before sensitive actions ──────────────────────────

    private fun guarded(action: suspend () -> Unit) = work {
        try {
            action()
        } catch (e: ChamberException) {
            if (!e.recheck) throw e
            afterRecheck = action
            _ui.update { it.copy(recheck = true, busy = false, error = e.message) }
        }
    }

    fun recheck(password: String) = work {
        api.recheck(password)
        val again = afterRecheck
        afterRecheck = null
        _ui.update { it.copy(recheck = false, error = null) }
        again?.invoke()
    }

    fun cancelRecheck() {
        afterRecheck = null
        _ui.update { it.copy(recheck = false, error = null, notice = "Not sent.") }
    }

    private suspend fun refreshChat(room: String) {
        val current = _ui.value.chat
        val since = current.messages.maxOfOrNull { it.ts }
        val reply = api.messages(room, since = since)
        if ((_ui.value.screen as? Screen.Chat)?.room != room) return
        val merged = (current.messages.associateBy { it.id } + reply.messages.associateBy { it.id }).values
            .filter { it.type != "status" || it.text.isNotBlank() }
            .sortedBy { it.ts }
        _ui.update {
            it.copy(chat = it.chat.copy(messages = merged, roles = it.chat.roles + reply.users.mapValues { u -> u.value.role }, loading = false))
        }
    }

    /** [sent] runs only once Chamber has the message, so a weak signal never throws away what was typed. */
    fun send(text: String, sent: () -> Unit) {
        val room = (_ui.value.screen as? Screen.Chat)?.room ?: return
        if (text.isBlank()) return
        _ui.update { it.copy(chat = it.chat.copy(sending = true), error = null) }
        viewModelScope.launch {
            try {
                api.send(room, text)
                sent()
                refreshChat(room)
            } catch (e: Throwable) {
                fail(e)
            } finally {
                _ui.update { it.copy(chat = it.chat.copy(sending = false)) }
            }
        }
    }

    private fun work(signingIn: Boolean = false, block: suspend () -> Unit) {
        _ui.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                block()
                _ui.update { it.copy(busy = false) }
            } catch (e: Throwable) {
                fail(e, signingIn)
            }
        }
    }
}
