package dev.binwalker.anyhato.forward

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import dev.binwalker.anyhato.AnyHato
import dev.binwalker.anyhato.R
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val EXTRA_JOB_ID = "job"

internal class DispatchQueue(private val app: AnyHato) {
    private val scheduler = checkNotNull(app.getSystemService(JobScheduler::class.java))
    private val pending = ConcurrentHashMap<Int, Job>()
    private val nextId = AtomicInteger()

    suspend fun enqueue(delivery: Delivery, deadline: Long) {
        val id = nextId.incrementAndGet()
        val started = CompletableDeferred<Unit>()
        // Share one coroutine so the job and fallback service cannot send twice
        val work =
            app.scope.launch(start = CoroutineStart.LAZY) {
                started.complete(Unit)
                try {
                    delivery.send(deadline - SystemClock.elapsedRealtime())
                } finally {
                    pending.remove(id)
                }
            }
        val lock =
            checkNotNull(app.getSystemService(PowerManager::class.java))
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AnyHato:Delivery")
        lock.setReferenceCounted(false)
        lock.acquire((deadline - SystemClock.elapsedRealtime() + 1000L).coerceAtLeast(1L))
        work.invokeOnCompletion { lock.release() }
        pending[id] = work
        val info =
            JobInfo.Builder(id, ComponentName(app, SendJob::class.java))
                .apply {
                    if (delivery.requiresNetwork) setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                }
                .setExpedited(true)
                .build()
        val queued =
            try {
                scheduler.schedule(info) == JobScheduler.RESULT_SUCCESS
            } catch (_: IllegalStateException) {
                false
            }
        if (queued && withTimeoutOrNull(2000) { started.await() } != null) return

        // Keep the fallback wait within the broadcast time limit
        val fallback = startService(id)
        work.start()
        if (queued) work.invokeOnCompletion { scheduler.cancel(id) }
        if (!fallback)
            withTimeoutOrNull(deadline - SystemClock.elapsedRealtime() - 22_000L) { work.join() }
    }

    fun startService(id: Int): Boolean {
        if (!pending.containsKey(id)) return false
        val service = Intent(app, SendService::class.java).putExtra(EXTRA_JOB_ID, id)
        return try {
            app.startForegroundService(service) != null
        } catch (_: IllegalStateException) {
            false
        }
    }

    fun attach(id: Int, finished: () -> Unit): Boolean {
        val job = pending[id] ?: return false
        job.invokeOnCompletion { finished() }
        job.start()
        return true
    }
}

class SendJob : JobService() {
    private val running = mutableSetOf<Int>()

    override fun onStartJob(params: JobParameters): Boolean {
        val attached =
            (application as AnyHato).queue.attach(params.jobId) {
                mainExecutor.execute {
                    if (running.remove(params.jobId)) jobFinished(params, false)
                }
            }
        if (attached) running.add(params.jobId)
        return attached
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running.remove(params.jobId)
        val reason = params.stopReason
        if (
            reason == JobParameters.STOP_REASON_CONSTRAINT_CONNECTIVITY ||
                reason == JobParameters.STOP_REASON_QUOTA ||
                reason == JobParameters.STOP_REASON_DEVICE_STATE ||
                reason == JobParameters.STOP_REASON_PREEMPT
        ) {
            (application as AnyHato).queue.startService(params.jobId)
        }
        return false
    }
}

class SendService : Service() {
    private var active = 0
    private var latestId = 0
    private val channel = "delivery"

    override fun onStartCommand(intent: Intent, flags: Int, startId: Int): Int {
        latestId = startId
        checkNotNull(getSystemService(NotificationManager::class.java))
            .createNotificationChannel(
                NotificationChannel(
                    channel,
                    getString(R.string.delivery_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        val notification =
            Notification.Builder(this, channel)
                .setSmallIcon(R.drawable.ic_mark_monochrome)
                .setContentTitle(getString(R.string.sending))
                .setOngoing(true)
                .build()
        try {
            startForeground(1, notification)
        } catch (_: IllegalStateException) {
            if (active == 0) stopSelf(startId)
            return START_NOT_STICKY
        }
        active++
        val attached =
            (application as AnyHato).queue.attach(intent.getIntExtra(EXTRA_JOB_ID, -1)) {
                mainExecutor.execute { done() }
            }
        if (!attached) done()
        return START_NOT_STICKY
    }

    private fun done() {
        active--
        if (active == 0) stopSelf(latestId)
    }

    override fun onTimeout(startId: Int) = stopSelf(startId)

    override fun onBind(intent: Intent): IBinder? = null
}
