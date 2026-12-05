package com.ghostporttechnologies.chamber

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.ghostporttechnologies.chamber.data.Ask
import com.ghostporttechnologies.chamber.data.Chamber
import com.ghostporttechnologies.chamber.data.ChamberException
import com.ghostporttechnologies.chamber.data.ScreenLock
import com.ghostporttechnologies.chamber.data.WebLook
import com.ghostporttechnologies.chamber.drive.Drive
import com.ghostporttechnologies.chamber.push.AskAnswerReceiver
import com.ghostporttechnologies.chamber.push.AskRules
import com.ghostporttechnologies.chamber.push.Notifier
import com.ghostporttechnologies.chamber.ui.ButtonKind
import com.ghostporttechnologies.chamber.ui.ChamberColors
import com.ghostporttechnologies.chamber.ui.ChamberTheme
import com.ghostporttechnologies.chamber.ui.CodeBox
import com.ghostporttechnologies.chamber.ui.Dim
import com.ghostporttechnologies.chamber.ui.WebButton
import com.ghostporttechnologies.chamber.ui.WebHeader
import com.ghostporttechnologies.chamber.ui.WebPanel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * T-0526: "Allow once" on a question's notification opens this instead of answering. It shows the agent and the whole
 * command, with hidden characters made visible, then asks for a fingerprint (or the phone's PIN) that names them. The
 * question is read again from Chamber before it is shown and again before the answer, so an Allow is only ever sent for
 * the very question the person read. Not exported: only Chamber's own notification can open it.
 */
class AskConfirmActivity : FragmentActivity() {

    /** What the screen shows: the question, or why it can't be answered here. */
    private sealed interface View {
        data object Loading : View
        data class Ready(val ask: Ask, val busy: Boolean = false, val problem: String? = null) : View
        data class Stop(val why: String, val openChamber: Boolean) : View
    }

    private var view by mutableStateOf<View>(View.Loading)
    private lateinit var id: String
    private lateinit var tag: String
    private lateinit var fingerprint: String

    /**
     * Allow on another question's notification while this screen is open: Android hands that question to this screen
     * (singleTop). Start again with it, so the screen always shows the question that was tapped, never the earlier one.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RecentApps.hide(this) // the command never shows in the recent-apps view (T-0528)
        val askId = intent.getStringExtra(AskAnswerReceiver.ID)
        val askTag = intent.getStringExtra(AskAnswerReceiver.TAG)
        val askFingerprint = intent.getStringExtra(AskAnswerReceiver.FINGERPRINT)
        if (!AskRules.validAskId(askId) || askTag == null || askFingerprint == null) return finish()
        id = askId!!; tag = askTag; fingerprint = askFingerprint
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            ChamberTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                        WebHeader("Allow once?", onBack = ::finish)
                        Screen(view)
                    }
                }
            }
        }
        lifecycleScope.launch { view = load() }
    }

    /** The question as Chamber has it now, or why it can't be answered from here. */
    private suspend fun load(): View {
        if (Drive.driving(this)) return View.Stop("Driving mode is on. Answer in Chamber once you've stopped.", openChamber = false)
        if (ScreenLock.read(this) != null) return View.Stop("Chamber is locked on this phone. Open Chamber to unlock it and answer.", true)
        val ask = try {
            Chamber.api(this).ask(id)
        } catch (e: ChamberException) {
            return View.Stop(why(e), openChamber = e.status != 0)
        }
        if (Notifier.fingerprint(ask) != fingerprint) {
            return View.Stop("That question is no longer the one on the notification. Open Chamber to check.", true)
        }
        if (ask.expiresAt <= System.currentTimeMillis()) return View.Stop("This question ran out of time, which counts as no.", false)
        return View.Ready(ask)
    }

    private fun allow(ask: Ask) {
        val agent = AskRules.visible(ask.agent.replace('\n', ' '), 40)
        val short = AskRules.visible(AskRules.command(ask.summary).replace('\n', ' '), 60) // Android cuts a long prompt line
        confirmItsYou("Allow $agent once?", short) { problem ->
            if (problem != null) view = View.Ready(ask, problem = problem) else lifecycleScope.launch { send(ask, allow = true) }
        }
    }

    private suspend fun send(ask: Ask, allow: Boolean) {
        view = View.Ready(ask, busy = true)
        val api = Chamber.api(this)
        try {
            // Read once more: what is allowed is exactly what was on screen, and still waiting.
            val now = api.ask(id)
            if (Notifier.fingerprint(now) != fingerprint || now.expiresAt <= System.currentTimeMillis()) {
                view = View.Stop("That question changed or ran out of time, so nothing was sent. Open Chamber to check.", true)
                return
            }
            api.answer(id, allow, fromNotification = true)
            Notifier.answered(this, tag, if (allow) "Allowed once" else "You said no",
                AskRules.visible(AskRules.command(ask.summary), AskRules.MAX_COMMAND))
            finish()
        } catch (e: ChamberException) {
            view = View.Stop(
                if (e.recheck) "Chamber wants your password again before an answer. Open Chamber, and answer there." else why(e),
                openChamber = true,
            )
        }
    }

    private fun why(e: ChamberException): String = when {
        e.status == 0 -> "Can't reach Chamber, so nothing was answered. Try again when you have a signal, or answer in Chamber."
        e.signedOut -> "You're signed out on this phone, so nothing was answered."
        e.locked -> "Chamber is locked. Open Chamber to unlock it and answer."
        else -> AskRules.visible(e.message, 200)
    }

    private fun openChamber() {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .setData(Uri.parse("chamber-open://" + Notifier.OPEN_QUESTIONS))
                .putExtra(Notifier.EXTRA_OPEN, Notifier.OPEN_QUESTIONS),
        )
        finish()
    }

    @Composable
    private fun Screen(view: View) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (view) {
                View.Loading -> Dim("Checking the question with Chamber…", Modifier.padding(8.dp), size = 13)
                is View.Stop -> WebPanel {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(view.why, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (view.openChamber) WebButton("Open Chamber", ::openChamber, kind = ButtonKind.Primary)
                            WebButton("Close", ::finish, kind = ButtonKind.Ghost)
                        }
                    }
                }
                is View.Ready -> Question(view)
            }
        }
    }

    @Composable
    private fun Question(view: View.Ready) {
        val ask = view.ask
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(ask.id) { while (true) { delay(1_000); now = System.currentTimeMillis() } }
        WebPanel {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    AskRules.visible(ask.agent.replace('\n', ' '), 40) +
                        if (ask.tool == "Bash") " asks to run this command:" else " asks to do this:",
                    fontSize = 13.sp, fontWeight = FontWeight.Bold,
                )
                // The whole request, wrapped, never cut: the person reads everything they allow.
                CodeBox(AskRules.visible(AskRules.command(ask.summary), Int.MAX_VALUE))
                Dim("${ask.id} · no answer in ${WebLook.askLeft(ask.expiresAt, now)} means no", size = 12)
                view.problem?.let { Text(it, color = ChamberColors.Danger, fontSize = 13.sp) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WebButton("Allow once", { allow(ask) }, kind = ButtonKind.Primary, busy = view.busy, enabled = ask.expiresAt > now)
                    WebButton("Deny", { lifecycleScope.launch { send(ask, allow = false) } }, kind = ButtonKind.Danger, enabled = !view.busy)
                    WebButton("Not now", ::finish, kind = ButtonKind.Ghost, enabled = !view.busy)
                }
                Dim("Allow asks for your fingerprint or PIN. \"Not now\" leaves the question waiting.", size = 11)
            }
        }
    }
}
