package com.ghostporttechnologies.chamber.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ghostporttechnologies.chamber.TicketView
import com.ghostporttechnologies.chamber.data.Ask
import com.ghostporttechnologies.chamber.data.Ticket
import com.ghostporttechnologies.chamber.data.TicketQueue
import com.ghostporttechnologies.chamber.push.AskRules
import java.text.DateFormat
import java.util.Date

// As on the web: critical in red, high in amber, normal dimmed, low fainter.
private fun priorityColor(priority: String): Color = when (priority) {
    "critical" -> ChamberColors.Danger
    "high" -> ChamberColors.Warn
    "low" -> ChamberColors.TextFaint
    else -> ChamberColors.TextDim
}

@Composable
fun Notice(notice: String?) {
    if (notice != null) Text(notice, color = ChamberColors.Accent, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
}

private fun statusLabel(s: String) = when (s) {
    "proposed" -> "Waiting for approval"
    "approved" -> "Approved"
    "in_progress" -> "In progress"
    "done" -> "Done"
    "rejected" -> "Not going ahead"
    else -> s
}

/** A list to read and open. There are deliberately no approve buttons here: decisions happen inside a ticket. */
@Composable
fun TicketsScreen(
    tickets: List<Ticket>, error: String?, notice: String?, showDone: Boolean, onShowDone: (Boolean) -> Unit,
    waiting: Int, onTab: (Tab) -> Unit, onLock: () -> Unit, onSettings: () -> Unit, onOpen: (String) -> Unit,
) {
    val queue = remember(tickets) { TicketQueue.arrange(tickets) }
    val now = System.currentTimeMillis()
    Column(Modifier.fillMaxSize()) {
        WebHeader(null, onLock = onLock, onSettings = onSettings)
        TopTabs(Tab.Tickets, waiting, onTab)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (error != null || notice != null) item { Column { ErrorLine(error); Notice(notice) } }
            // T-0318: decisions first, in the order that unblocks the most; approving happens inside the ticket, one at a time.
            section("decide", "Needs your decision", queue.decide, now, onOpen,
                hint = "An agent waiting to start comes first, then priority, then what has waited longest. Open one to approve it or send it back.",
                empty = "Nothing waits for your approval.")
            section("todo", "Your to-dos", queue.todo, now, onOpen, hint = "Approved steps only a person can do.")
            section("agents", "Agents' work", queue.agents, now, onOpen)
            if (showDone) section("closed", "Done and not going ahead", queue.closed, now, onOpen)
            item {
                WebButton(if (showDone) "Hide done and rejected" else "Show done and rejected", { onShowDone(!showDone) }, kind = ButtonKind.Ghost)
            }
        }
    }
}

/** One group as one of the website's columns: a panel with its heading and count, the tickets inside as cards. */
private fun LazyListScope.section(
    key: String, title: String, group: List<Ticket>, now: Long, onOpen: (String) -> Unit, hint: String? = null, empty: String? = null,
) {
    if (group.isEmpty() && empty == null) return
    item(key = "s-$key") {
        WebPanel {
            PanelTitle(title, group.size)
            val note = if (group.isEmpty()) empty else hint
            if (note != null) Dim(note, Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = if (group.isEmpty()) 12.dp else 0.dp))
            if (group.isNotEmpty()) {
                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    group.forEach { t -> TicketCard(t, now) { onOpen(t.id) } }
                }
            }
        }
    }
}

/** The website's .ticket-card: the ID in green, the title, then a line of small facts. */
@Composable
private fun TicketCard(t: Ticket, now: Long, onOpen: () -> Unit) {
    WebCard(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t.id, color = ChamberColors.Accent, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.06.em)
            Text("● ${t.priority}", fontSize = 10.sp, color = priorityColor(t.priority))
            Spacer(Modifier.weight(1f))
            TicketQueue.waited(t.proposedAt, now)?.takeIf { t.status == "proposed" }?.let {
                Text(it, fontSize = 10.sp, color = ChamberColors.TextDim)
            }
        }
        Text(AskRules.visible(t.title, 200), fontSize = 12.sp, lineHeight = 17.sp, color = ChamberColors.Text,
            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
        TicketQueue.summary(t.body).takeIf { it.isNotEmpty() }?.let {
            Text(it, fontSize = 11.sp, color = ChamberColors.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 6.dp))
        }
        Text(listOfNotNull(
            when (t.doneBy) { "human" -> "for you to do"; "agent" -> "an agent does it"; else -> null },
            t.assignee?.let { "worked by $it" },
            if (t.status == "proposed") "from ${t.proposedBy}" else statusLabel(t.status),
        ).joinToString(" · "), fontSize = 10.sp, color = ChamberColors.TextDim)
    }
}

/** A diff in the website's colours: added lines green, removed red, hunk headers blue. */
private fun diffText(diff: String): AnnotatedString = buildAnnotatedString {
    diff.lineSequence().forEachIndexed { i, line ->
        if (i > 0) append("\n")
        val color = when {
            line.startsWith("+++") || line.startsWith("---") -> ChamberColors.TextDim
            line.startsWith("+") -> ChamberColors.DiffAdd
            line.startsWith("-") -> ChamberColors.DiffDel
            line.startsWith("@@") -> ChamberColors.DiffHunk
            else -> ChamberColors.Text
        }
        withStyle(SpanStyle(color = color)) { append(line) }
    }
}

@Composable
fun TicketScreen(view: TicketView, busy: Boolean, error: String?, notice: String?, onBack: () -> Unit, onApprove: () -> Unit, onReject: (String) -> Unit) {
    val t = view.ticket
    var rejecting by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().imePadding()) {
        WebHeader(t?.id ?: "Ticket", onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (t == null) { ErrorLine(error ?: "This ticket isn't loaded yet."); return@Column }
            WebPanel {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t.title, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
                    Dim("${statusLabel(t.status)} · proposed by ${t.proposedBy}" + (t.approvedBy?.let { " · approved by $it" } ?: ""))
                    Text(t.body, modifier = Modifier.padding(top = 4.dp))
                    t.rejectReason?.let { Text("Not going ahead: $it", color = ChamberColors.Danger) }
                }
            }

            val change = view.change
            if (!view.changeChecked) Dim("Loading the change…")
            if (change != null) {
                WebPanel {
                    PanelTitle("The change (version ${change.meta.version})")
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        change.meta.plain?.let { p ->
                            listOf("What it does" to p.what, "How to try it" to p.tryIt, "What could go wrong" to p.risk, "How to undo it" to p.undo)
                                .filter { it.second.isNotBlank() }
                                .forEach { (label, text) -> Text(label, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp)); Text(text) }
                        }
                        Dim("${change.meta.files.size} file(s), +${change.meta.added} −${change.meta.removed}", Modifier.padding(top = 4.dp))
                        Text(
                            diffText(change.diff.take(20_000)), fontSize = 12.sp, lineHeight = 17.sp, softWrap = false,
                            modifier = Modifier.padding(top = 4.dp).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(ChamberColors.Bg)
                                .border(1.dp, ChamberColors.Line, RoundedCornerShape(6.dp))
                                .horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            if (t.updates.isNotEmpty()) {
                WebPanel {
                    PanelTitle("Notes", t.updates.size)
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        t.updates.takeLast(10).forEach { u ->
                            Text(buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = ChamberColors.Accent)) { append(u.by) }
                                append(": " + u.note)
                            }, fontSize = 12.sp)
                        }
                    }
                }
            }

            ErrorLine(error)
            Notice(notice)
            if (t.status == "proposed") {
                if (!rejecting) {
                    WebButton("Approve", onApprove, kind = ButtonKind.Primary, wide = true, height = 38.dp, enabled = !busy && view.changeChecked)
                    WebButton("Reject…", { rejecting = true }, kind = ButtonKind.Danger, wide = true, enabled = !busy)
                    Dim("Approving asks for your fingerprint or phone PIN. Chamber's own rules on who may approve still apply.", size = 10)
                } else {
                    WebField(reason, { reason = it }, label = "Why not? (required)", singleLine = false, maxLines = 4)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WebButton("Reject", { onReject(reason.trim()); rejecting = false }, kind = ButtonKind.Danger, enabled = !busy && reason.isNotBlank())
                        WebButton("Cancel", { rejecting = false }, kind = ButtonKind.Ghost)
                    }
                }
            }
        }
    }
}

@Composable
fun QuestionsScreen(
    asks: List<Ask>, busy: Boolean, error: String?, notice: String?,
    onTab: (Tab) -> Unit, onLock: () -> Unit, onSettings: () -> Unit, onAllow: (Ask) -> Unit, onDeny: (Ask) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        WebHeader(null, onLock = onLock, onSettings = onSettings)
        TopTabs(Tab.Questions, asks.size, onTab)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (error != null || notice != null) item { Column { ErrorLine(error); Notice(notice) } }
            if (asks.isEmpty()) item { Dim("No agent is waiting for an answer.", Modifier.padding(8.dp), size = 12) }
            items(asks, key = { it.id }) { a ->
                val command = a.tool == "Bash"
                WebPanel {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${AskRules.visible(a.agent, 40)} asks: " + if (command) "may I run this command?" else "may I do this?", fontWeight = FontWeight.Bold)
                        Dim("${a.id}${a.ticket?.let { " · $it" } ?: ""} · no answer by ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(a.expiresAt))} means no", size = 10)
                        // The whole request, wrapped, never cut: the person reads everything they allow.
                        CodeBox(AskRules.visible(AskRules.command(a.summary), Int.MAX_VALUE))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WebButton("Allow once", { onAllow(a) }, kind = ButtonKind.Primary, enabled = !busy)
                            WebButton("Deny", { onDeny(a) }, kind = ButtonKind.Danger, enabled = !busy)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RecheckDialog(busy: Boolean, error: String?, onPassword: (String) -> Unit, onCancel: () -> Unit) {
    var password by remember { mutableStateOf("") }
    WebDialog(
        "Confirm it's you", onCancel,
        buttons = {
            WebButton("Cancel", onCancel, kind = ButtonKind.Ghost)
            WebButton("Confirm", { onPassword(password); password = "" }, kind = ButtonKind.Primary, busy = busy, enabled = password.isNotEmpty())
        },
    ) {
        Text(error ?: "Chamber wants your password again before this.")
        WebField(password, { password = it }, placeholder = "Password", password = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
    }
}
