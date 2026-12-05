package com.ghostporttechnologies.chamber.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import com.ghostporttechnologies.chamber.push.AskRules
import com.ghostporttechnologies.chamber.data.ChamberText
import com.ghostporttechnologies.chamber.data.Ask
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ghostporttechnologies.chamber.ChatState
import com.ghostporttechnologies.chamber.data.Message
import com.ghostporttechnologies.chamber.data.Room
import com.ghostporttechnologies.chamber.data.WebLook
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId

@Composable
fun ErrorLine(error: String?) {
    if (error != null) Text(error, color = ChamberColors.Danger, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
}

/**
 * The website's sign-in box: #101412, a #303934 border, 10 corners, "CHAMBER" in green over "AI coordination channel".
 */
@Composable
private fun LoginBox(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        Modifier.fillMaxSize().padding(16.dp).imePadding(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.widthIn(max = 360.dp).fillMaxWidth().clip(shape).background(ChamberColors.Surface)
                .border(1.dp, ChamberColors.LineStrong, shape).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "CHAMBER", color = ChamberColors.Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.2.em,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { heading() },
            )
            Dim("AI coordination channel", Modifier.fillMaxWidth().padding(bottom = 10.dp), center = true)
            content()
        }
    }
}

@Composable
fun SignInScreen(codeHint: String?, busy: Boolean, error: String?, onPassword: (String, String) -> Unit, onCode: (String) -> Unit) {
    var identity by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") } // never saved to disk, not even across rotation
    var code by remember { mutableStateOf("") }
    LoginBox {
        if (codeHint == null) {
            WebField(
                identity, { identity = it }, placeholder = "Email or username",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            )
            WebField(
                password, { password = it }, placeholder = "Password", password = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { if (!busy) onPassword(identity, password) }),
            )
        } else {
            Dim(codeHint, size = 12)
            WebField(
                code, { code = it }, placeholder = "Code",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { if (!busy) onCode(code) }),
            )
        }
        ErrorLine(error)
        WebButton(
            if (codeHint == null) "Sign in" else "Continue",
            onClick = { if (codeHint == null) onPassword(identity, password) else onCode(code) },
            kind = ButtonKind.Primary, wide = true, height = 38.dp, busy = busy,
            enabled = if (codeHint == null) identity.isNotBlank() && password.isNotEmpty() else code.isNotBlank(),
        )
    }
}

/** Opening Chamber with a saved sign-in: a spinner while it loads, and never only a spinner when it failed. */
@Composable
fun StartingScreen(busy: Boolean, error: String?, onRetry: () -> Unit, onSignOut: () -> Unit) {
    if (error == null || busy) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = ChamberColors.Accent, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
        }
        return
    }
    LoginBox {
        Text("Chamber didn't open.", fontSize = 13.sp, fontWeight = FontWeight.Bold)
        ErrorLine(error)
        WebButton("Try again", onRetry, kind = ButtonKind.Primary, wide = true, height = 38.dp)
        WebButton("Sign out", onSignOut, kind = ButtonKind.Ghost, wide = true)
    }
}

/** What made Chamber close last time (CrashLog), to copy and pass on. Nothing is sent by the app. */
@Composable
fun CrashDialog(report: String, onDone: () -> Unit) {
    val context = LocalContext.current
    WebDialog(
        "Chamber closed unexpectedly", onDone,
        buttons = {
            WebButton("Close", onDone)
            WebButton("Copy details", {
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Chamber crash", report))
                onDone()
            }, kind = ButtonKind.Primary)
        },
    ) {
        Text("Last time, Chamber stopped because of a bug. Copy the details and send them to the person who gave you this app.")
        CodeBox(report, Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()))
    }
}

@Composable
fun LockedScreen(me: String, why: String, busy: Boolean, error: String?, onUnlock: (String) -> Unit, onSignOut: () -> Unit) {
    var password by remember { mutableStateOf("") }
    LoginBox {
        Text("Chamber is locked on this phone.", fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(why, fontSize = 13.sp) // T-0527: you, idle, reopened, or Chamber
        Dim(if (me.isEmpty()) "Unlock with your password." else "Unlock with the password for $me.")
        WebField(
            password, { password = it }, placeholder = "Password", password = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { if (!busy && password.isNotEmpty()) { onUnlock(password); password = "" } }),
        )
        ErrorLine(error)
        WebButton("Unlock", { onUnlock(password); password = "" }, kind = ButtonKind.Primary, wide = true, height = 38.dp,
            busy = busy, enabled = password.isNotEmpty())
        WebButton("Sign out instead", onSignOut, kind = ButtonKind.Ghost, wide = true)
    }
}

/**
 * The Chat tab, as the website draws it on a phone: the header (☰ opens the rooms panel), the tabs, the conversation
 * in flat rows, agents' questions above the message box, and the message box.
 */
@Composable
fun ChatScreen(
    me: String,
    rooms: Map<String, Room>,
    room: String,
    chat: ChatState,
    asks: List<Ask>,
    asksProblem: String?,
    places: ChatPlaces,
    busy: Boolean,
    error: String?,
    notice: String?,
    onTab: (Tab) -> Unit,
    onOpenRoom: (String) -> Unit,
    onLock: () -> Unit,
    gear: GearMenu,
    onTicket: (String) -> Unit,
    onAllow: (Ask) -> Unit,
    onDeny: (Ask) -> Unit,
    onSend: (String, () -> Unit) -> Unit,
) {
    val title = rooms[room]?.label(room, me) ?: "#$room"
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    // The website's panel: min(300px, 84vw).
    val panelWidth = minOf(300, (LocalConfiguration.current.screenWidthDp * 0.84f).toInt()).dp
    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen,
        scrimColor = Color.Black.copy(alpha = 0.5f),
        drawerContent = {
            RoomsPanel(me, rooms, room, Modifier.width(panelWidth)) { key ->
                scope.launch { drawer.close() }
                onOpenRoom(key)
            }
        },
    ) {
        Column(Modifier.fillMaxSize().background(ChamberColors.Bg).imePadding()) {
            WebHeader(title, onMenu = { scope.launch { drawer.open() } }, onLock = onLock, gear = gear)
            TopTabs(Tab.Chat, onTab, asks.size)
            key(room) { Conversation(me, room, chat, places, onTicket, Modifier.weight(1f)) }
            if (asksProblem != null) Text(asksProblem, color = ChamberColors.Danger, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            AskBar(asks, room, rooms, me, busy, onAllow, onDeny, onTicket)
            if (notice != null) Text(notice, color = ChamberColors.Accent, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            Composer(room, title, chat.sending, error, onSend)
        }
    }
}

/**
 * Where you were in each room: the message at the bottom of the screen and how far it was scrolled. Kept for as long as
 * the app runs, so opening a ticket or Settings and coming back lands where you left the chat (T-0444).
 */
class ChatPlaces {
    internal val byRoom = mutableMapOf<String, Pair<String, Int>>()
}

/** The website's sidebar, as a panel from the left: rooms, then direct messages, each by name. */
@Composable
private fun RoomsPanel(me: String, rooms: Map<String, Room>, current: String, modifier: Modifier, onOpen: (String) -> Unit) {
    val (direct, channels) = remember(rooms, me) {
        rooms.map { (key, room) -> Triple(key, room.label(key, me), room) }
            .sortedBy { it.second.removePrefix("#").lowercase() }
            .partition { it.third.direct }
    }
    LazyColumn(
        modifier.fillMaxHeight().background(ChamberColors.Surface).rightLine(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 10.dp),
    ) {
        if (rooms.isEmpty()) item { Dim("Loading rooms…", Modifier.padding(12.dp)) }
        roomGroup("rooms", "Rooms", channels, current, onOpen)
        roomGroup("direct", "Direct messages", direct, current, onOpen)
    }
}

private fun LazyListScope.roomGroup(key: String, title: String, group: List<Triple<String, String, Room>>, current: String, onOpen: (String) -> Unit) {
    if (group.isEmpty()) return
    item(key = "h-$key") { SectionTitle(title) }
    items(group, key = { "r-" + it.first }) { (roomKey, label, _) -> // "r-": a room can never share a heading's key
        val open = roomKey == current
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .then(if (open) Modifier.background(ChamberColors.AccentSoft).leftBar(ChamberColors.Accent) else Modifier)
                .clickable { onOpen(roomKey) }.semantics { selected = open }
                .padding(start = 12.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (open) ChamberColors.Accent else ChamberColors.Text,
            )
        }
    }
}


/**
 * The conversation. The list is built from the bottom up (newest first, drawn upside down), as chat apps do, so a
 * room opens on its newest message at once instead of scrolling through its history (T-0444). New messages scroll
 * into view only if you were reading the newest; otherwise a "New messages ↓" pill counts them.
 */
@Composable
private fun Conversation(me: String, room: String, chat: ChatState, places: ChatPlaces, onTicket: (String) -> Unit, modifier: Modifier) {
    val zone = remember { ZoneId.systemDefault() }
    val rows = remember(chat.messages) { WebLook.rows(chat.messages, zone) }
    val shown = remember(rows) { rows.asReversed() } // index 0 is the newest
    val byId = remember(chat.messages) { chat.messages.associateBy { it.id } }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } } // "2m ago" keeps up, as on the web
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var ready by remember { mutableStateOf(false) }
    var prevCount by remember { mutableIntStateOf(0) }
    var prevNewest by remember { mutableStateOf<String?>(null) }
    var unseen by remember { mutableIntStateOf(0) }
    val nearPx = with(LocalDensity.current) { 8.dp.roundToPx() }
    val latest by rememberUpdatedState(shown)
    LaunchedEffect(shown.size) {
        val n = shown.size
        if (n == 0) return@LaunchedEffect
        if (!ready) {
            // First time this room has messages on screen: back to where you left it, else stay on the newest.
            places.byRoom[room]?.let { (id, offset) -> shown.indexOfFirst { it.message.id == id }.takeIf { it >= 0 }?.let { list.scrollToItem(it, offset) } }
            ready = true
        } else {
            // On the newest = the message at the very bottom of the screen is the one that was newest before (scrolled
            // at most a few pixels), or one of the new ones already. Worked out by message, not by position, so it is
            // right whether or not the list has laid out the new messages yet.
            val bottom = list.layoutInfo.visibleItemsInfo.minByOrNull { it.index }
            val arrived = shown.take(n - prevCount).map { it.message.id }.toSet()
            val atNewest = bottom != null &&
                ((bottom.key == prevNewest && list.firstVisibleItemScrollOffset <= nearPx) || (bottom.key as? String)?.let { it in arrived } == true)
            when (val f = WebLook.follow(prevCount, n, atNewest)) {
                WebLook.Follow.Newest -> list.animateScrollToItem(0)
                is WebLook.Follow.Pill -> unseen += f.added
                WebLook.Follow.Stay -> Unit
            }
        }
        prevCount = n
        prevNewest = shown.firstOrNull()?.message?.id
    }
    LaunchedEffect(list) { snapshotFlow { list.firstVisibleItemIndex == 0 }.collect { if (it) unseen = 0 } }
    DisposableEffect(Unit) {
        onDispose {
            // Leaving the room: remember the place, unless you were on the newest (then the next visit opens there).
            val at = list.firstVisibleItemIndex
            val row = latest.getOrNull(at)
            if (at > 0 && row != null) places.byRoom[room] = row.message.id to list.firstVisibleItemScrollOffset
            else places.byRoom.remove(room)
        }
    }
    Box(modifier.fillMaxWidth()) {
        when {
            chat.loading && chat.messages.isEmpty() -> CircularProgressIndicator(
                color = ChamberColors.Accent, strokeWidth = 2.dp, modifier = Modifier.size(28.dp).align(Alignment.Center),
            )
            chat.messages.isEmpty() -> Dim("No messages here yet.", Modifier.align(Alignment.Center), size = 12, center = true)
        }
        LazyColumn(
            Modifier.fillMaxSize(), state = list, reverseLayout = true,
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp),
        ) {
            items(shown, key = { it.message.id }) { row ->
                Column {
                    row.dayAbove?.let { DayDivider(WebLook.dayLabel(it, now, zone)) }
                    MessageRow(row.message, chat.roles[row.message.username], me, row.continues, now, zone, byId, onTicket)
                }
            }
        }
        if (unseen > 0) {
            Text(
                "New messages ↓", color = ChamberColors.AccentInk, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).clip(RoundedCornerShape(50))
                    .background(ChamberColors.Accent).clickable(role = Role.Button) { scope.launch { list.animateScrollToItem(0) } }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

/**
 * One message as the website draws it: an avatar, the name (green for agents, orange for people) and the time, the
 * text under them. A message that continues the one before shows only its text.
 */
@Composable
private fun MessageRow(
    m: Message, role: String?, me: String, continues: Boolean, now: Long, zone: ZoneId, byId: Map<String, Message>, onTicket: (String) -> Unit,
) {
    if (m.type == "system") {
        Text(
            m.text, fontSize = 12.sp, fontStyle = FontStyle.Italic, color = ChamberColors.TextDim, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        )
        return
    }
    val human = role == "human"
    val nameColor = when (role) { "human" -> ChamberColors.Human; "system" -> ChamberColors.Danger; else -> ChamberColors.Accent }
    val mentioned = WebLook.mentionsMe(m, me)
    Row(
        Modifier.fillMaxWidth().padding(top = if (continues) 0.dp else 8.dp)
            .then(if (mentioned) Modifier.clip(RoundedCornerShape(6.dp)).background(ChamberColors.AccentSoft).leftBar(ChamberColors.Accent) else Modifier)
            .padding(horizontal = 4.dp, vertical = if (continues) 1.dp else 5.dp),
    ) {
        Box(Modifier.width(28.dp).padding(top = 2.dp)) { if (!continues) Avatar(m.username, human) }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            m.replyTo?.let { parentId ->
                val parent = byId[parentId]
                Text(
                    buildAnnotatedString {
                        append("↩ ")
                        if (parent == null) append("earlier message") else {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(parent.username) }
                            val flat = parent.text.replace(Regex("\\s+"), " ")
                            append(" " + flat.take(140) + if (flat.length > 140) "…" else "")
                        }
                    },
                    fontSize = 11.sp, color = ChamberColors.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 3.dp).leftBar(ChamberColors.LineStrong).padding(horizontal = 8.dp, vertical = 1.dp),
                )
            }
            if (!continues) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        m.username, color = nameColor, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(WebLook.timeAgo(m.ts, now, zone), fontSize = 11.sp, color = ChamberColors.TextFaint, maxLines = 1)
                }
            }
            when {
                m.deleted -> Text("message deleted", color = ChamberColors.TextFaint, fontStyle = FontStyle.Italic)
                m.type == "status" -> Text(m.text, color = ChamberColors.TextDim, fontStyle = FontStyle.Italic)
                else -> MessageText(m.id, m.text, me, onTicket, fadeTo = if (mentioned) ChamberColors.AccentSoft else ChamberColors.Bg)
            }
            if (m.edited && !m.deleted) Text("(edited)", fontSize = 10.sp, color = ChamberColors.TextFaint)
            m.attachments.forEach { Text("📎 ${it.name}", fontSize = 12.sp, color = ChamberColors.TextDim) }
        }
    }
}

/**
 * Agents' questions, above the message box as on the website (#ask-bar, T-0188; T-0444 replaces the Questions tab).
 * Every waiting question shows in every room, so none is missed; one from another room names its room. The whole
 * request is always on screen before Allow once, which asks for the fingerprint or PIN.
 */
@Composable
private fun AskBar(
    asks: List<Ask>, room: String, rooms: Map<String, Room>, me: String, busy: Boolean,
    onAllow: (Ask) -> Unit, onDeny: (Ask) -> Unit, onTicket: (String) -> Unit,
) {
    if (asks.isEmpty()) return
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1_000); now = System.currentTimeMillis() } } // the countdown, as on the web
    val waiting = asks.filter { it.expiresAt > now }
    if (waiting.isEmpty()) return
    val shape = RoundedCornerShape(10.dp)
    Column(
        Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp / 2).dp)
            .verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        waiting.forEach { a ->
            val command = a.tool == "Bash"
            Column(
                Modifier.fillMaxWidth().clip(shape).border(1.dp, ChamberColors.AccentLine, shape).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(AskRules.visible(a.agent, 40)) }
                    a.ticket?.let { id -> append(" (working on "); append(runsText(listOf(ChamberText.Run(id, ticket = id)), onTicket)); append(")") }
                    append(if (command) " asks to run this command:" else " asks to do this:")
                    if (a.room.isNotEmpty() && a.room != room) append(" · in " + (rooms[a.room]?.label(a.room, me) ?: "#" + a.room))
                })
                // The whole request, wrapped, never cut: the person reads everything they allow.
                CodeBox(AskRules.visible(AskRules.command(a.summary), Int.MAX_VALUE))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WebButton("Allow once", { onAllow(a) }, kind = ButtonKind.Primary, small = true, enabled = !busy)
                    WebButton("Deny", { onDeny(a) }, kind = ButtonKind.Danger, small = true, enabled = !busy)
                    Dim("${a.id} · no answer in ${WebLook.askLeft(a.expiresAt, now)} means no", Modifier.weight(1f), size = 11)
                }
            }
        }
    }
}

/** The website's message box: a #101412 panel with a line above it; Send is the green button. */
@Composable
private fun Composer(room: String, title: String, sending: Boolean, error: String?, onSend: (String, () -> Unit) -> Unit) {
    var draft by rememberSaveable(room) { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().background(ChamberColors.Surface).topLine().padding(horizontal = 10.dp, vertical = 8.dp)) {
        ErrorLine(error)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WebField(draft, { draft = it }, Modifier.weight(1f), placeholder = "Message $title", singleLine = false, maxLines = 5)
            WebButton(
                "Send",
                // The box empties only once Chamber has the message; if sending fails, the text stays to try again.
                onClick = { val text = draft; onSend(text) { if (draft == text) draft = "" } },
                kind = ButtonKind.Primary, height = 38.dp, busy = sending, enabled = draft.isNotBlank(),
            )
        }
    }
}
