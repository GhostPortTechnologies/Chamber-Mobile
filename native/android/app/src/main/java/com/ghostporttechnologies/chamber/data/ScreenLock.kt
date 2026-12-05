package com.ghostporttechnologies.chamber.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

/** The rules of the phone's own lock (T-0527), apart from Android so they are unit tested. */
object LockRules {
    /** The unlock screen's line on why Chamber is locked. Chamber's own reasons are manual, idle and reopen. */
    fun why(reason: String?): String = when (reason) {
        "manual" -> "You locked it."
        "idle" -> "It locked after a while without use."
        "reopen" -> "It locked because Chamber was closed or in the background."
        else -> "Chamber locked it."
    }

    enum class Sent { Done, Retry, SignedOut }

    /**
     * Whether a hardware key counts as using Chamber: typing and moving the cursor do; volume, media, camera and power keys
     * don't, so a phone pressed in a pocket can't keep the idle lock from firing.
     */
    fun countsAsUse(keyCode: Int, printing: Boolean): Boolean = printing || keyCode in TYPING_KEYS

    private val TYPING_KEYS = setOf(
        android.view.KeyEvent.KEYCODE_DEL, android.view.KeyEvent.KEYCODE_FORWARD_DEL, android.view.KeyEvent.KEYCODE_ENTER,
        android.view.KeyEvent.KEYCODE_NUMPAD_ENTER, android.view.KeyEvent.KEYCODE_TAB, android.view.KeyEvent.KEYCODE_SPACE,
        android.view.KeyEvent.KEYCODE_DPAD_UP, android.view.KeyEvent.KEYCODE_DPAD_DOWN, android.view.KeyEvent.KEYCODE_DPAD_LEFT,
        android.view.KeyEvent.KEYCODE_DPAD_RIGHT, android.view.KeyEvent.KEYCODE_PAGE_UP, android.view.KeyEvent.KEYCODE_PAGE_DOWN,
        android.view.KeyEvent.KEYCODE_MOVE_HOME, android.view.KeyEvent.KEYCODE_MOVE_END,
    )

    /** What Chamber's answer to "lock this session" means for the lock waiting on the phone. [status] 0: no answer. */
    fun sent(status: Int): Sent = when {
        status in 200..299 || status == 423 -> Sent.Done // 423: locked already, by an earlier try or Chamber's own rules
        status == 401 -> Sent.SignedOut // no session left to lock: the app shows the sign-in next anyway
        else -> Sent.Retry // no signal, Chamber restarting, too many requests
    }
}

/**
 * T-0527: "Chamber is locked on this phone", kept on the phone. Lock now writes it before any network call, so the lock
 * holds with no signal and after Android closes the app: while it is there, Chamber opens only to the unlock screen.
 * Chamber is told by [LockWorker], which Android keeps retrying until it gets through, with the app closed too. Only an
 * unlock that Chamber accepted (the password) or signing out removes it.
 */
object ScreenLock {
    data class Mark(val reason: String, val username: String, val sent: Boolean)

    private const val WORK = "chamber-lock"

    /** A waiting lock and an unlock take turns: the lock reaches Chamber first, or after the unlock it is never sent. */
    private val turn = Mutex()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("lock", Context.MODE_PRIVATE)

    fun read(context: Context): Mark? = prefs(context).let { p ->
        if (!p.getBoolean("locked", false)) null
        else Mark(p.getString("reason", null) ?: "manual", p.getString("username", null).orEmpty(), p.getBoolean("sent", false))
    }

    /** Lock now: on disk at once (commit, not apply), then Chamber is told as soon as it can be. */
    fun lockHere(context: Context, username: String) {
        prefs(context).edit().putBoolean("locked", true).putString("reason", "manual").putString("username", username)
            .putBoolean("sent", false).commit()
        tellChamber(context)
    }

    /** Chamber locked this session itself (idle, reopened): kept too, so opening Chamber with no signal opens locked. */
    fun lockedByChamber(context: Context, reason: String?, username: String) {
        if (read(context) != null) return // the first reason stays, and a manual lock still waiting stays waiting
        prefs(context).edit().putBoolean("locked", true).putString("reason", reason ?: "chamber").putString("username", username)
            .putBoolean("sent", true).commit()
    }

    /** Asks Android to send a waiting lock as soon as there is a network, retrying with growing gaps. */
    fun tellChamber(context: Context) {
        val work = OneTimeWorkRequestBuilder<LockWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, work)
    }

    /** Sends the waiting lock, if one is waiting. */
    suspend fun sendWaiting(context: Context): LockRules.Sent = turn.withLock {
        val mark = read(context)
        if (mark == null || mark.sent) return@withLock LockRules.Sent.Done
        val status = try {
            Chamber.api(context).lockNow()
            200
        } catch (e: ChamberException) {
            e.status
        } catch (e: CancellationException) {
            throw e // forget() cancelled the job: stop, don't count it as a try
        } catch (e: Exception) {
            0 // anything else counts as no answer, so it is tried again rather than given up
        }
        LockRules.sent(status).also { if (it == LockRules.Sent.Done) prefs(context).edit().putBoolean("sent", true).commit() }
    }

    /**
     * Unlock: [askChamber] sends the password, and throws if Chamber refuses it or can't be reached, so a wrong password or
     * no signal leaves Chamber locked. Taken in turn with a waiting lock, which is then dropped.
     */
    suspend fun unlock(context: Context, askChamber: suspend () -> Unit) = turn.withLock {
        askChamber()
        forget(context)
    }

    /** After an unlock Chamber accepted, or signing out: nothing waits any more. */
    fun forget(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
        prefs(context).edit().clear().commit()
    }
}

/** Sends a waiting lock to Chamber; Android runs it when there is a network and again after each failure. */
class LockWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if (ScreenLock.sendWaiting(applicationContext) == LockRules.Sent.Retry) Result.retry() else Result.success()
}
