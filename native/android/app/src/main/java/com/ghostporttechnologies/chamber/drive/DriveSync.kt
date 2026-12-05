package com.ghostporttechnologies.chamber.drive

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ghostporttechnologies.chamber.data.Chamber
import com.ghostporttechnologies.chamber.data.ChamberException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

/** What Chamber is told about driving (T-0529), apart from Android so it is unit tested. */
object DriveSyncRules {
    /** One thing for Chamber to hear: [driving] for a trip, [mode] ("on" or "off") for the setting. Null: not sent. */
    data class Change(val driving: Boolean? = null, val mode: String? = null)

    /** What a change of the phone's state means for Chamber: null when it changes nothing Chamber knows. */
    fun change(before: DriveState, after: DriveState, now: Long): Change? {
        val wasDriving = DriveRules.driving(before, now)
        val driving = DriveRules.driving(after, now)
        val mode = if (before.off != after.off) (if (after.off) "off" else "on") else null
        val trip = if (wasDriving != driving) driving else null
        return if (mode == null && trip == null) null else Change(trip, mode)
    }

    /** A change still waiting and a newer one: Chamber needs only the newest of each, so it hears each once. */
    fun merge(waiting: Change?, newer: Change): Change = Change(newer.driving ?: waiting?.driving, newer.mode ?: waiting?.mode)

    enum class Outcome { Sent, AfterUnlock, Retry, Drop }

    /** What Chamber's answer means for the change waiting. [status] 0: no answer. */
    fun outcome(status: Int): Outcome = when {
        status in 200..299 -> Outcome.Sent
        status == 423 -> Outcome.AfterUnlock // Chamber is locked: it is sent once the person unlocks
        status == 401 -> Outcome.Drop // signed out: no account to tell
        status == 400 -> Outcome.Drop // Chamber says the call itself is wrong: the same call again won't help
        else -> Outcome.Retry // no signal, Chamber restarting, too many requests
    }
}

/**
 * T-0529: driving mode tells Chamber, so it holds alerts on every device and agents see that the person is driving.
 * The phone's own hold never waits for this. A change is kept on the phone and sent by Android as soon as there is a
 * network; Chamber refuses it while Chamber is locked (423), so then it waits for the unlock.
 */
object DriveSync {
    private const val WORK = "chamber-driving"
    private val turn = Mutex()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("drive-sync", Context.MODE_PRIVATE)

    private fun read(context: Context): DriveSyncRules.Change? = prefs(context).let { p ->
        val driving = if (p.contains("driving")) p.getBoolean("driving", false) else null
        val mode = p.getString("mode", null)
        if (driving == null && mode == null) null else DriveSyncRules.Change(driving, mode)
    }

    private fun write(context: Context, c: DriveSyncRules.Change?) {
        val e = prefs(context).edit().clear()
        c?.driving?.let { e.putBoolean("driving", it) }
        c?.mode?.let { e.putString("mode", it) }
        e.commit()
    }

    /** Drive.update calls this for every change of the phone's state that Chamber should hear. */
    fun queue(context: Context, change: DriveSyncRules.Change) {
        synchronized(this) { write(context, DriveSyncRules.merge(read(context), change)) }
        send(context)
    }

    /** After an accepted unlock: what Chamber refused while locked goes now. */
    fun afterUnlock(context: Context) {
        if (read(context) != null) send(context)
    }

    /** Signing out: no account left to tell. */
    fun forget(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
        synchronized(this) { write(context, null) }
    }

    private fun send(context: Context) {
        val work = OneTimeWorkRequestBuilder<DriveSyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()
        // APPEND_OR_REPLACE: a change made while a send runs goes out in a run after it, never dropped by KEEP.
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, work)
    }

    /** Sends what is waiting, newest first merged, until nothing waits or Chamber can't take it now. */
    suspend fun sendWaiting(context: Context): DriveSyncRules.Outcome = turn.withLock {
        var outcome = DriveSyncRules.Outcome.Sent
        while (outcome == DriveSyncRules.Outcome.Sent || outcome == DriveSyncRules.Outcome.Drop) {
            val waiting = read(context) ?: break
            val status = try {
                Chamber.api(context).driving(waiting.driving, waiting.mode)
                200
            } catch (e: ChamberException) {
                e.status
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                0
            }
            outcome = DriveSyncRules.outcome(status)
            // Sent, or never sendable: remove it, unless a newer change came in meanwhile (then that one goes next).
            if (outcome == DriveSyncRules.Outcome.Sent || outcome == DriveSyncRules.Outcome.Drop) {
                synchronized(this@DriveSync) { if (read(context) == waiting) write(context, null) }
            }
        }
        outcome
    }
}

/** Sends the waiting driving change; Android runs it when there is a network and again after each failure. */
class DriveSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if (DriveSync.sendWaiting(applicationContext) == DriveSyncRules.Outcome.Retry) Result.retry() else Result.success()
}
