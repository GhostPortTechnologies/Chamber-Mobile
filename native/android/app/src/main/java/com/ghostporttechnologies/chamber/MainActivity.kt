package com.ghostporttechnologies.chamber

import com.ghostporttechnologies.chamber.push.AskRules
import com.ghostporttechnologies.chamber.push.Notifier
import com.ghostporttechnologies.chamber.push.Push
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.lifecycle.lifecycleScope
import com.ghostporttechnologies.chamber.drive.Drive
import com.ghostporttechnologies.chamber.drive.DriveRules
import com.ghostporttechnologies.chamber.ui.DrivingHold
import com.ghostporttechnologies.chamber.ui.DrivingOffScreen
import com.ghostporttechnologies.chamber.ui.DrivingPausedBanner
import com.ghostporttechnologies.chamber.ui.NotificationSettings
import com.ghostporttechnologies.chamber.ui.OfflineBanner
import com.ghostporttechnologies.chamber.ui.SettingsScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import android.net.Uri
import android.provider.Settings
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ghostporttechnologies.chamber.ui.ChamberTheme
import com.ghostporttechnologies.chamber.ui.ChatScreen
import com.ghostporttechnologies.chamber.ui.LockedScreen
import com.ghostporttechnologies.chamber.ui.ChatPlaces
import com.ghostporttechnologies.chamber.ui.GearMenu
import com.ghostporttechnologies.chamber.ui.RecheckDialog
import com.ghostporttechnologies.chamber.ui.Tab
import com.ghostporttechnologies.chamber.ui.TicketScreen
import com.ghostporttechnologies.chamber.ui.TicketsScreen
import com.ghostporttechnologies.chamber.ui.SignInScreen
import com.ghostporttechnologies.chamber.ui.StartingScreen
import com.ghostporttechnologies.chamber.ui.CrashDialog
import com.ghostporttechnologies.chamber.ui.LocalUserInput
import com.ghostporttechnologies.chamber.ui.WhatChamberHearsDialog
import com.ghostporttechnologies.chamber.drive.Detection
import com.ghostporttechnologies.chamber.data.LockRules
import com.ghostporttechnologies.chamber.data.Roles
import androidx.compose.runtime.CompositionLocalProvider
import com.ghostporttechnologies.chamber.ui.LicenceScreen
import com.ghostporttechnologies.chamber.ui.LicencesScreen
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf

class MainActivity : FragmentActivity() {

    private val state: AppState by viewModels()
    private var recheckTick by mutableIntStateOf(0) // re-reads detection after Android's permission dialog or settings
    private val askDetection = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val permission = Drive.PERMISSION
        if (granted) Drive.startDetection(this)
        else if (permission != null && !shouldShowRequestPermissionRationale(permission)) {
            // Asked before and refused: Android won't show its dialog again, so open Chamber's page in Android settings.
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
        recheckTick++
    }

    private val askFirstRun = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (Drive.PERMISSION?.let { result[it] } == true) Drive.startDetection(this)
        Push.start(this)
        recheckTick++
    }

    /** Once, after the first sign-in: notifications (Android 13+) and driving detection (Android 10+) in one request. */
    private fun askOnceAfterSignIn() {
        val prefs = getSharedPreferences("permissions", MODE_PRIVATE)
        if (prefs.getBoolean("asked", false)) return
        prefs.edit().putBoolean("asked", true).apply()
        val wanted = listOfNotNull(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS else null,
            Drive.PERMISSION,
        ).filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (wanted.isNotEmpty()) askFirstRun.launch(wanted.toTypedArray())
    }

    private fun changeDrive(change: (com.ghostporttechnologies.chamber.drive.DriveState) -> com.ghostporttechnologies.chamber.drive.DriveState) {
        lifecycleScope.launch { Drive.update(this@MainActivity, change) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Native screens keep themselves clear of the status bar, cutouts and gesture bar. Chamber is always dark, so the
        // bars' icons are always light, even when the phone is set to light mode.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        RecentApps.hide(this) // T-0528: before the first frame, so no chat is ever captured for the recent-apps view
        ShortcutActivity.publish(this) // T-0533: "Lock now" and "I'm driving now" on a long-press of the icon
        Drive.load(this) // before the first frame, so a drive in progress is never shown as "not driving"
        if (savedInstanceState == null) openFrom(intent)
        setContent {
            ChamberTheme {
                // T-0527: typing in any text box counts as using Chamber, whichever keyboard is used, as on the website.
                CompositionLocalProvider(LocalUserInput provides state::touched) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val ui by state.ui.collectAsStateWithLifecycle()
                    val signedIn = ui.screen !is Screen.SignIn && ui.screen != Screen.Starting
                    val drive by Drive.state.collectAsStateWithLifecycle()
                    val alerts by Push.status.collectAsStateWithLifecycle()
                    var crash by remember { mutableStateOf(CrashLog.read(this@MainActivity)) }
                    var clock by remember { mutableLongStateOf(System.currentTimeMillis()) }
                    LaunchedEffect(Unit) { while (true) { delay(30_000); clock = System.currentTimeMillis() } } // a trip pause runs out by time
                    val now = maxOf(clock, System.currentTimeMillis())
                    val driving = DriveRules.driving(drive, now)
                    val pausedInVehicle = drive.inVehicle && DriveRules.paused(drive, now) && !drive.off
                    LaunchedEffect(signedIn) {
                        if (signedIn) { Push.start(this@MainActivity); askOnceAfterSignIn() } // right after sign-in too
                    }
                    // T-0434: the website's tabs, across the top of each tab's screen.
                    val onTab: (Tab) -> Unit = { tab ->
                        when (tab) {
                            Tab.Chat -> state.openChat()
                            Tab.Tickets -> state.tab(Screen.Tickets)
                        }
                    }
                    // T-0444: the gear opens the website's menu. "I'm driving now" is in it too, so driving mode stays
                    // as close as it was (the owner's ask, 30 Nov: keep the lock and drive functions easily accessible).
                    val lock: () -> Unit = { lockNow() }
                    val gear = GearMenu(
                        onSettings = { state.tab(Screen.Settings) },
                        onLock = lock,
                        onSignOut = state::signOut,
                        onDrivingNow = if (drive.off) null else { { changeDrive(DriveRules::drivingByHand) } },
                    )
                    val chatPlaces = remember { ChatPlaces() } // each room's place, kept while the app runs
                    // The licences list keeps its filter and place while one licence is open (T-0425).
                    var licenceQuery by rememberSaveable { mutableStateOf("") }
                    val licenceList = rememberLazyListState()
                    val allow: (com.ghostporttechnologies.chamber.data.Ask) -> Unit = { ask ->
                        confirmItsYou("Allow ${AskRules.visible(ask.agent, 40)} once?", AskRules.visible(AskRules.command(ask.summary), 120)) { problem ->
                            if (problem == null) state.answer(ask, true) else state.say(problem)
                        }
                    }
                    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                    if (signedIn && pausedInVehicle) DrivingPausedBanner()
                    if (signedIn && ui.offline && !driving) OfflineBanner()
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        // Driving mode (T-0321) covers everything once signed in, the screen lock's password box included.
                        if (signedIn && driving) {
                            DrivingHold(onNotDriving = {
                                confirmItsYou("I'm not driving", "Pauses driving mode for this trip. Don't use Chamber while you drive.") { problem ->
                                    if (problem == null) changeDrive { DriveRules.notDriving(it, System.currentTimeMillis()) } else state.say(problem)
                                }
                            })
                        } else {
                        if (ui.recheck) RecheckDialog(ui.busy, ui.error, state::recheck, state::cancelRecheck)
                        // T-0529: once, when this phone first notices driving by itself, what Chamber is told and who sees it.
                        val detectionOn = recheckTick.let { Drive.detection(this@MainActivity) == Detection.On }
                        var toldWhatIsSent by remember { mutableStateOf(Drive.toldWhatIsSent(this@MainActivity)) }
                        if (signedIn && detectionOn && !toldWhatIsSent) WhatChamberHearsDialog {
                            Drive.sawWhatIsSent(this@MainActivity); toldWhatIsSent = true
                        }
                        crash?.let { report -> CrashDialog(report) { CrashLog.clear(this@MainActivity); crash = null } }
                        when (val screen = ui.screen) {
                            Screen.Starting -> StartingScreen(ui.busy, ui.error, state::retryStart, state::signOut)
                            is Screen.SignIn -> SignInScreen(screen.hint, ui.busy, ui.error, state::signIn, state::enterCode)
                            Screen.Settings -> {
                                BackHandler(onBack = state::back)
                                val detection = recheckTick.let { Drive.detection(this@MainActivity) } // updates after the dialog
                                SettingsScreen(ui.me, drive, detection, state::back, lock,
                                    onAllowDetection = { Drive.PERMISSION?.let { askDetection.launch(it) } ?: Drive.startDetection(this@MainActivity) },
                                    onDrivingNow = { changeDrive(DriveRules::drivingByHand) },
                                    onTurnOff = { state.tab(Screen.DrivingOff) },
                                    onTurnOn = { changeDrive(DriveRules::turnedOn) },
                                    onSignOut = state::signOut,
                                    onLicences = { state.tab(Screen.Licences) },
                                    notifications = {
                                        NotificationSettings(alerts,
                                            onChoose = { Push.choose(this@MainActivity, it) },
                                            onTest = { Push.sendTest(this@MainActivity) },
                                            onAndroidSettings = {
                                                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                                            })
                                    })
                            }
                            Screen.DrivingOff -> {
                                BackHandler(onBack = state::back)
                                DrivingOffScreen(drive.inVehicle, state::back, lock) {
                                    confirmItsYou("Turn off driving mode?", "You take full responsibility for using Chamber while you drive.") { problem ->
                                        if (problem == null) {
                                            changeDrive { DriveRules.turnedOff(it, System.currentTimeMillis()) }
                                            state.back()
                                        } else state.say(problem)
                                    }
                                }
                            }
                            Screen.Licences -> {
                                BackHandler(onBack = state::back)
                                LicencesScreen(licenceQuery, { licenceQuery = it }, licenceList, state::back, lock) { state.tab(Screen.LicenceOpen(it)) }
                            }
                            is Screen.LicenceOpen -> {
                                BackHandler(onBack = state::back)
                                LicenceScreen(screen.key, state::back, lock)
                            }
                            Screen.Tickets -> TicketsScreen(ui.tickets, ui.error, ui.notice, ui.closedShown, state::showClosed,
                                ui.asks.size, onTab, lock, gear, state::openTicket)
                            is Screen.TicketOpen -> {
                                BackHandler(onBack = state::back)
                                TicketScreen(ui.open, ui.busy, ui.error, ui.notice, state::back, lock, Roles.decideOff(ui.who, ui.account),
                                    onApprove = {
                                        ui.open.ticket?.let { t ->
                                            confirmItsYou("Approve ${t.id}?", t.title) { problem ->
                                                if (problem == null) state.decide(true, null) else state.say(problem)
                                            }
                                        }
                                    },
                                    onReject = { reason -> state.decide(false, reason) })
                            }
                            is Screen.Locked -> LockedScreen(ui.me, LockRules.why(screen.reason), ui.busy, ui.error, state::unlock, state::signOut)
                            // A tab, like Tickets: Back leaves Chamber (or closes the rooms panel).
                            is Screen.Chat -> ChatScreen(ui.me, ui.rooms, screen.room, ui.chat, ui.asks, ui.asksProblem, chatPlaces, ui.busy, ui.error, ui.notice,
                                onTab, state::openRoom, lock, gear, { id -> state.openTicket(id, screen.room) },
                                onAllow = allow, onDeny = { ask -> state.answer(ask, false) }, onSend = state::send)
                        }
                        }
                    }
                    }
                }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFrom(intent)
    }

    override fun onResume() {
        super.onResume()
        Push.start(this) // picks up a permission, token or push-app change; does nothing before sign-in
        Drive.startDetection(this) // does nothing without the permission or Play services
        recheckTick++
    }

    /**
     * Any app can start this activity, so all that is taken from the intent is one known word that opens a page
     * (EntryRules, T-0533). Lock, unlock, driving and answers never come in this way.
     */
    private fun openFrom(intent: Intent?) {
        when (EntryRules.page(intent?.action, intent?.getStringExtra(Notifier.EXTRA_OPEN))) {
            EntryRules.Page.Questions -> state.openQuestions()
            EntryRules.Page.Settings -> state.openSettings()
            null -> Unit
        }
    }

    /** Back from the Quick Settings panel (which doesn't stop the activity): a tile may have locked Chamber (T-0533). */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) state.recheckLock()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) state.touched()
        return super.dispatchTouchEvent(event)
    }

    /** A hardware keyboard counts as use too; the on-screen one is counted by the text boxes (LocalUserInput, T-0527). */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && LockRules.countsAsUse(event.keyCode, event.isPrintingKey)) state.touched()
        return super.dispatchKeyEvent(event)
    }

    /** Lock now, from any header or the gear menu: a short buzz says it happened (T-0527). */
    private fun lockNow() {
        window.decorView.performHapticFeedback(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS,
        )
        state.lockNow()
    }

    override fun onStart() {
        super.onStart()
        state.foreground(true)
    }

    override fun onStop() {
        state.foreground(false)
        super.onStop()
    }
}
