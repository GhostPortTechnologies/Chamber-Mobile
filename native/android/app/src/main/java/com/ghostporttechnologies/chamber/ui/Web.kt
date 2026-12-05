package com.ghostporttechnologies.chamber.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.ghostporttechnologies.chamber.data.CHAMBER_ORIGIN
import com.ghostporttechnologies.chamber.data.WebLook

/*
 * The Chamber website's pieces at phone width (public/index.html, T-0434): its header, tabs, buttons, input boxes,
 * panels, cards and avatars, drawn with the website's sizes and colours rather than Material's.
 */

private val R6 = RoundedCornerShape(6.dp) // --r
private val R10 = RoundedCornerShape(10.dp) // --r-lg

/** A 1dp line along the bottom (or top) edge, as the website's border-bottom / border-top. */
fun Modifier.bottomLine(color: Color = ChamberColors.Line, width: Dp = 1.dp) = drawBehind {
    val w = width.toPx()
    drawRect(color, topLeft = Offset(0f, size.height - w), size = Size(size.width, w))
}

fun Modifier.topLine(color: Color = ChamberColors.Line, width: Dp = 1.dp) = drawBehind {
    drawRect(color, size = Size(size.width, width.toPx()))
}

fun Modifier.rightLine(color: Color = ChamberColors.LineStrong, width: Dp = 1.dp) = drawBehind {
    val w = width.toPx()
    drawRect(color, topLeft = Offset(size.width - w, 0f), size = Size(w, size.height))
}

/** A bar down the left edge: the open room, and a message that mentions you. */
fun Modifier.leftBar(color: Color, width: Dp = 2.dp) = drawBehind {
    drawRect(color, size = Size(width.toPx(), size.height))
}

/** A 48dp tap target (Android's minimum, T-0528) around a small icon, as the website's ghost icon buttons. */
@Composable
fun WebIconButton(icon: ImageVector?, label: String, onClick: () -> Unit, glyph: String? = null) {
    Box(
        Modifier.size(48.dp).clip(R6).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = ChamberColors.TextDim, modifier = Modifier.size(18.dp))
        else if (glyph != null) Text(glyph, color = ChamberColors.TextDim, fontSize = 17.sp)
    }
}

/**
 * What the gear opens: the website's menu (T-0444). [onDrivingNow] is null while driving mode is switched off.
 * Lock now is in the menu as on the website, and Lock also stays one tap away in the header (the owner's ask, 30 Nov).
 */
class GearMenu(
    val onSettings: () -> Unit,
    val onLock: () -> Unit,
    val onSignOut: () -> Unit,
    val onDrivingNow: (() -> Unit)?,
)

/**
 * The website's header: 50 tall, #101412, a line under it. ☰ (or Back), "CHAMBER" in green, the room or page name,
 * then Lock and the gear.
 */
@Composable
fun WebHeader(
    title: String?,
    onMenu: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    onLock: (() -> Unit)? = null,
    gear: GearMenu? = null,
) {
    Row(
        Modifier.fillMaxWidth().height(50.dp).background(ChamberColors.Surface).bottomLine().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            onBack != null -> WebIconButton(ChamberIcons.Back, "Back", onBack)
            onMenu != null -> WebIconButton(null, "Rooms and people", onMenu, glyph = "☰")
            else -> Spacer(Modifier.width(6.dp))
        }
        Text(
            "CHAMBER", color = ChamberColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.12.em,
            maxLines = 1, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() },
        )
        Text(
            title.orEmpty(), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ChamberColors.Text, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 6.dp),
        )
        onLock?.let { WebIconButton(ChamberIcons.Lock, "Lock Chamber now", it) }
        gear?.let { GearButton(it) }
    }
}

/** The gear and the website's menu under it: 280 wide, #101412, a #303934 border, 10 corners. */
@Composable
private fun GearButton(menu: GearMenu) {
    var open by remember { mutableStateOf(false) }
    val links = LocalUriHandler.current
    Box {
        WebIconButton(ChamberIcons.Settings, "Settings and account", { open = true })
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.width(280.dp),
            shape = R10,
            containerColor = ChamberColors.Surface,
            tonalElevation = 0.dp,
            shadowElevation = 12.dp,
            border = BorderStroke(1.dp, ChamberColors.LineStrong),
        ) {
            MenuRow("Settings", "driving, notifications, account") { open = false; menu.onSettings() }
            menu.onDrivingNow?.let { driving -> MenuRow("I'm driving now", "holds everything until you stop") { open = false; driving() } }
            MenuRow("Help", "guide") { open = false; runCatching { links.openUri("$CHAMBER_ORIGIN/help") } }
            MenuLine()
            MenuRow("Lock now", "asks for your password") { open = false; menu.onLock() }
            MenuRow("Sign out", null) { open = false; menu.onSignOut() }
        }
    }
}

/**
 * One menu row as the website's .mi: 12 text, its note dimmed at the right. The label keeps its whole width and the note
 * takes what is left, wrapping by words as the website's does: a narrow phone or large text never splits a label.
 */
@Composable
private fun MenuRow(label: String, note: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 6.dp).clip(R6)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, fontSize = 12.sp, color = ChamberColors.Text)
        if (note != null) Text(note, fontSize = 11.sp, color = ChamberColors.TextDim, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun MenuLine() {
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(ChamberColors.Line))
}

enum class Tab(val label: String) { Chat("Chat"), Tickets("Tickets") } // T-0444: questions show in Chat, as on the website

/** The website's tabs, under the header: grey capitals, the chosen one green with a green line under it. */
@Composable
fun TopTabs(current: Tab?, onTab: (Tab) -> Unit, questions: Int = 0) {
    Row(
        Modifier.fillMaxWidth().background(ChamberColors.Surface).bottomLine()
            .horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp).selectableGroup(),
    ) {
        Tab.entries.forEach { tab ->
            val chosen = tab == current
            val count = if (tab == Tab.Chat) questions else 0 // agents' questions show in Chat; the count shows from any tab
            Row(
                Modifier.heightIn(min = 48.dp)
                    .selectable(selected = chosen, onClick = { onTab(tab) }, role = Role.Tab)
                    .then(if (chosen) Modifier.bottomLine(ChamberColors.Accent, 2.dp) else Modifier)
                    .semantics { if (count > 0) stateDescription = "$count agent questions waiting" }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    tab.label.uppercase(), fontSize = 11.sp, letterSpacing = 0.06.em, maxLines = 1,
                    color = if (chosen) ChamberColors.Accent else ChamberColors.TextDim,
                )
                if (count > 0) Pill("$count")
            }
        }
    }
}

/** A small rounded count: green on the green tint (tabs), or plain text on #161B18 (panel headings). */
@Composable
fun Pill(text: String, color: Color = ChamberColors.Accent, background: Color = ChamberColors.AccentSoft) {
    Text(
        text, color = color, fontSize = 10.sp, lineHeight = 16.sp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(background).padding(horizontal = 6.dp),
    )
}

enum class ButtonKind { Normal, Primary, Danger, Ghost }

/**
 * The website's .btn: 32 tall, 6 corners, #161B18 with a #303934 border; .btn-primary green with dark text;
 * .btn-danger a red outline; .btn-ghost plain. The tap area is at least 44 tall around it.
 */
@Composable
fun WebButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Normal,
    enabled: Boolean = true,
    busy: Boolean = false,
    wide: Boolean = false,
    height: Dp = 32.dp,
    small: Boolean = false,
) {
    val (bg, border, fg) = when (kind) {
        ButtonKind.Primary -> Triple(ChamberColors.Accent, ChamberColors.Accent, ChamberColors.AccentInk)
        ButtonKind.Danger -> Triple(Color.Transparent, ChamberColors.Danger.copy(alpha = 0.35f), ChamberColors.Danger)
        ButtonKind.Ghost -> Triple(Color.Transparent, Color.Transparent, ChamberColors.TextDim)
        ButtonKind.Normal -> Triple(ChamberColors.Surface2, ChamberColors.LineStrong, ChamberColors.Text)
    }
    Box(
        modifier.heightIn(min = 48.dp).clickable(enabled = enabled && !busy, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            (if (wide) Modifier.fillMaxWidth() else Modifier.widthIn(min = if (small) 48.dp else 64.dp)).height(if (small) 26.dp else height)
                .alpha(if (enabled) 1f else 0.45f).clip(R6).background(bg).border(1.dp, border, R6).padding(horizontal = if (small) 9.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(14.dp), color = fg, strokeWidth = 2.dp)
            else Text(text, color = fg, fontSize = if (small) 11.sp else 13.sp, maxLines = 1, fontWeight = if (kind == ButtonKind.Primary) FontWeight.Bold else FontWeight.Normal)
        }
    }
}

/**
 * The website's input box: #0A0C0B, a #303934 border, 6 corners, 16 text on phones; green border and a soft green ring
 * when focused. [label] is shown above it and read out by TalkBack.
 */
/**
 * Typing counts as using Chamber (T-0527), whichever keyboard is used: an on-screen keyboard's taps never reach the app as
 * touches, so without this the idle lock could fire while someone writes a message. MainActivity provides it.
 */
val LocalUserInput = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
fun WebField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    password: Boolean = false,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 5,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    var focused by remember { mutableStateOf(false) }
    val userInput = LocalUserInput.current
    Column(modifier) {
        if (label != null) Text(label, fontSize = 11.sp, color = ChamberColors.TextDim, modifier = Modifier.padding(bottom = 4.dp))
        BasicTextField(
            value = value,
            onValueChange = { userInput(); onChange(it) },
            singleLine = singleLine,
            maxLines = maxLines,
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 16.sp, lineHeight = 22.sp, color = ChamberColors.Text),
            cursorBrush = SolidColor(ChamberColors.Accent),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
                .semantics { (label ?: placeholder.ifEmpty { null })?.let { contentDescription = it } },
            decorationBox = { inner ->
                Box(
                    Modifier.fillMaxWidth()
                        .border(2.dp, if (focused) ChamberColors.AccentSoft else Color.Transparent, RoundedCornerShape(8.dp))
                        .padding(2.dp).clip(R6).background(ChamberColors.Bg)
                        .border(1.dp, if (focused) ChamberColors.Accent else ChamberColors.LineStrong, R6)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                ) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(placeholder, color = ChamberColors.TextFaint, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
            },
        )
    }
}

/** A heading in capitals over a group, as the website's sidebar and column headings. */
@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        title.uppercase(), fontSize = 10.sp, letterSpacing = 0.12.em, color = ChamberColors.TextDim,
        modifier = modifier.padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 6.dp).semantics { heading() },
    )
}

/** The website's .kanban-col / .bl-card: #101412, a thin line, 10 corners. */
@Composable
fun WebPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(R10).background(ChamberColors.Surface).border(1.dp, ChamberColors.Line, R10),
        content = content,
    )
}

/** A panel's heading: 10 capitals with a line under it, and a count. */
@Composable
fun PanelTitle(title: String, count: Int? = null) {
    Row(
        Modifier.fillMaxWidth().bottomLine().padding(horizontal = 12.dp, vertical = 9.dp).semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title.uppercase(), fontSize = 10.sp, letterSpacing = 0.12.em, color = ChamberColors.TextDim, modifier = Modifier.weight(1f))
        if (count != null) Pill("$count", color = ChamberColors.Text, background = ChamberColors.Surface2)
    }
}

/** The website's .ticket-card: #0A0C0B, a thin line, 6 corners. */
@Composable
fun WebCard(onClick: (() -> Unit)? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(R6).background(ChamberColors.Bg).border(1.dp, ChamberColors.Line, R6)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        content = content,
    )
}

/** A block of code or a command, as the website's pre.code: 12 monospace on a darker box. */
@Composable
fun CodeBox(text: String, modifier: Modifier = Modifier, background: Color = ChamberColors.Bg) {
    Text(
        text, fontSize = 12.sp, lineHeight = 17.sp, color = ChamberColors.Text,
        modifier = modifier.fillMaxWidth().clip(R6).background(background).border(1.dp, ChamberColors.Line, R6).padding(horizontal = 10.dp, vertical = 8.dp),
    )
}

/** The website's avatar: the first letter on a colour from the name; a rounded square for agents, a circle for people. */
@Composable
fun Avatar(name: String, human: Boolean, size: Dp = 28.dp) {
    val hue = WebLook.hueOf(name).toFloat()
    Box(
        Modifier.size(size).clip(if (human) CircleShape else RoundedCornerShape(7.dp)).background(Color.hsl(hue, 0.35f, 0.20f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(WebLook.initial(name), color = Color.hsl(hue, 0.85f, 0.72f), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** "TODAY" between two thin lines. */
@Composable
fun DayDivider(label: String) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.dp).background(ChamberColors.Line))
        Text(label.uppercase(), fontSize = 10.sp, letterSpacing = 0.1.em, color = ChamberColors.TextFaint, modifier = Modifier.padding(horizontal = 10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(ChamberColors.Line))
    }
}

/** Small grey text under something, and red for a problem. */
@Composable
fun Dim(text: String, modifier: Modifier = Modifier, size: Int = 11, center: Boolean = false, italic: Boolean = false) {
    Text(
        text, fontSize = size.sp, color = ChamberColors.TextDim, modifier = modifier,
        textAlign = if (center) TextAlign.Center else null, fontStyle = if (italic) FontStyle.Italic else null,
    )
}

/** The website's modal box: #101412, a #303934 border, 10 corners. Buttons go in [buttons], right-aligned. */
@Composable
fun WebDialog(title: String, onDismiss: () -> Unit, buttons: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(R10).background(ChamberColors.Surface).border(1.dp, ChamberColors.LineStrong, R10).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ChamberColors.Text, modifier = Modifier.semantics { heading() })
            content()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) { buttons() }
        }
    }
}
