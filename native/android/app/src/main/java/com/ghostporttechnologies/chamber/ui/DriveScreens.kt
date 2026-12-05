package com.ghostporttechnologies.chamber.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostporttechnologies.chamber.BuildConfig
import com.ghostporttechnologies.chamber.drive.Detection
import com.ghostporttechnologies.chamber.drive.DriveState
import java.text.DateFormat
import java.util.Date

/**
 * Shown instead of everything else while driving (T-0321): nothing to read, nothing to approve, one way out for
 * passengers.
 */
@Composable
fun DrivingHold(onNotDriving: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("DRIVING MODE", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = ChamberColors.Accent, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Text("Chamber is holding everything until you stop.", fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(64.dp))
        WebButton("I'm not driving", onNotDriving)
        Spacer(Modifier.height(8.dp))
        Dim("For passengers. Asks for your fingerprint or PIN, then pauses driving mode for this trip only.", center = true)
    }
}

/** A line across the top of the screen, as the website's banners. */
@Composable
private fun Banner(text: String, color: androidx.compose.ui.graphics.Color = ChamberColors.Text) {
    Text(
        text, fontSize = 12.sp, color = color,
        modifier = Modifier.fillMaxWidth().background(ChamberColors.Surface2).bottomLine().padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** The reminder while a passenger has paused driving mode. */
@Composable
fun DrivingPausedBanner() = Banner("Driving mode is paused for this trip. Don't use Chamber while you drive.", ChamberColors.Warn)

/** No signal, or Chamber is restarting: say so, instead of letting old messages look current. */
@Composable
fun OfflineBanner() = Banner("No connection to Chamber. Showing what was loaded last; it reconnects by itself.")

private fun day(ms: Long) = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

/** A Settings group: one of the website's panels with its heading. */
@Composable
private fun SettingsPanel(title: String, content: @Composable ColumnScope.() -> Unit) {
    WebPanel {
        PanelTitle(title)
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

/** The only place for switches (CHAMBER-MOBILE-SOP). */
@Composable
fun SettingsScreen(
    me: String,
    drive: DriveState,
    detection: Detection,
    onBack: () -> Unit,
    onLock: () -> Unit,
    onAllowDetection: () -> Unit,
    onDrivingNow: () -> Unit,
    onTurnOff: () -> Unit,
    onTurnOn: () -> Unit,
    onSignOut: () -> Unit,
    onLicences: () -> Unit,
    notifications: @Composable () -> Unit = {},
) {
    Column(Modifier.fillMaxSize()) {
        WebHeader("Settings", onBack = onBack, onLock = onLock)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SettingsPanel("Driving mode") {
                if (drive.off) {
                    Text(
                        "Off. You turned it off on ${day(drive.offAt)} and accepted the risk. Chamber may ask you to read " +
                            "and approve things while you drive.",
                        color = ChamberColors.Danger,
                    )
                    WebButton("Turn driving mode back on", onTurnOn, kind = ButtonKind.Primary)
                } else {
                    Text(
                        "On. While you drive, Chamber shows nothing to read or tap and holds its notifications. When you stop, " +
                            "one notification says what waited. Agents' questions that time out meanwhile count as no.",
                    )
                    Dim(WHAT_CHAMBER_HEARS)
                    when (detection) {
                        Detection.On -> Dim("Notices driving by itself.")
                        Detection.NeedsPermission -> {
                            Text(
                                "To notice when you're driving, Chamber needs Android's activity detection (\"Physical activity\"). " +
                                    "Chamber uses it only for driving mode and doesn't send it anywhere.",
                            )
                            WebButton("Allow driving detection", onAllowDetection, kind = ButtonKind.Primary)
                        }
                        Detection.Unavailable -> Dim("This phone can't notice driving for Chamber (it needs Google Play services). Use \"I'm driving now\".")
                    }
                    WebButton("I'm driving now", onDrivingNow)
                    WebButton("Turn off driving mode…", onTurnOff, kind = ButtonKind.Ghost, enabled = !drive.inVehicle)
                    if (drive.inVehicle) Dim("The phone says you're in a vehicle. Stop first to change this.")
                }
            }
            SettingsPanel("Notifications") { notifications() }
            SettingsPanel("Account") {
                Dim("Signed in as $me", size = 12)
                WebButton("Sign out", onSignOut, kind = ButtonKind.Danger)
            }
            SettingsPanel("About") {
                Dim("Chamber for Android ${BuildConfig.VERSION_NAME}, build ${BuildConfig.VERSION_CODE}", size = 12)
                WebButton("Open-source licences", onLicences)
            }
        }
    }
}

/** What driving mode tells Chamber, and who sees it (T-0529): in Settings, and once when detection starts. */
const val WHAT_CHAMBER_HEARS = "Chamber is told when you start and stop driving, and from which device, so it holds your " +
    "alerts on every device. Your security log shows it, and agents who ask you something see that you're driving. Nothing " +
    "about where you are is sent."

/** Shown once, the first time this phone notices driving by itself (T-0529). */
@Composable
fun WhatChamberHearsDialog(onOk: () -> Unit) {
    WebDialog("Driving mode tells Chamber", onOk, buttons = { WebButton("OK", onOk, kind = ButtonKind.Primary) }) {
        Text(WHAT_CHAMBER_HEARS)
    }
}

/** Turning driving mode off completely: plain warning, a tick, then fingerprint or PIN (asked by the caller). */
@Composable
fun DrivingOffScreen(inVehicle: Boolean, onBack: () -> Unit, onLock: () -> Unit, onConfirm: () -> Unit) {
    var accepted by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        WebHeader("Turn off driving mode", onBack = onBack, onLock = onLock)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp)) {
            SettingsPanel("Before you turn it off") {
                Text(
                    "With driving mode off, Chamber may ask you to read and approve things while you're driving. Using your " +
                        "phone while driving is dangerous and may be illegal where you are. You take full responsibility.",
                    fontWeight = FontWeight.Bold,
                )
                Dim(
                    "Riding as a passenger? You don't need this. Tap \"I'm not driving\" when driving mode shows, and it pauses " +
                        "for that trip only.",
                    size = 12,
                )
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(value = accepted, onValueChange = { accepted = it }, role = Role.Checkbox),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = accepted, onCheckedChange = null,
                        colors = CheckboxDefaults.colors(
                            checkedColor = ChamberColors.Accent, uncheckedColor = ChamberColors.TextDim, checkmarkColor = ChamberColors.AccentInk,
                        ),
                    )
                    Text("I understand and accept the risk")
                }
                WebButton("Turn off driving mode", onConfirm, kind = ButtonKind.Danger, enabled = accepted && !inVehicle)
                if (inVehicle) Dim("The phone says you're in a vehicle. Stop first.")
            }
        }
    }
}
