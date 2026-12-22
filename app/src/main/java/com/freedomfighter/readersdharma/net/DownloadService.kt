package com.freedomfighter.readersdharma.net

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.freedomfighter.readersdharma.App
import com.freedomfighter.readersdharma.CutShort
import com.freedomfighter.readersdharma.Errors
import com.freedomfighter.readersdharma.HttpStatus
import com.freedomfighter.readersdharma.MainActivity
import com.freedomfighter.readersdharma.R
import com.freedomfighter.readersdharma.data.Talk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

class DownloadService : Service() {
    private data class Job(val id: Int, val force: Boolean)

    private val queue = ConcurrentLinkedQueue<Job>()
    private val cancelled = AtomicBoolean(false)
    private var running = false
    private var lastStartId = 0
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val app get() = application as App

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        goForeground()
        when (intent?.action) {
            ACTION_CANCEL -> {
                cancelled.set(true)
                queue.clear()
                Live.waiting.clear()
                if (!running) finish()
                return START_NOT_STICKY
            }
            ACTION_CANCEL_ONE -> {
                val id = intent.getIntExtra(EXTRA_ID, 0)
                if (id > 0) {
                    queue.removeAll { it.id == id }
                    Live.waiting.remove(id)
                    if (Live.id == id) cancelled.set(true)
                }
                if (!running) finish()
                return START_NOT_STICKY
            }
            else -> {
                val id = intent?.getIntExtra(EXTRA_ID, 0) ?: 0
                if (id > 0 && id != Live.id && queue.none { it.id == id }) {
                    queue.add(Job(id, intent?.getBooleanExtra(EXTRA_FORCE, false) ?: false))
                    Live.waiting.add(id)
                }
            }
        }
        if (!running) {
            running = true
            cancelled.set(false)
            scope.launch { work(); finish() }
        }
        return START_NOT_STICKY
    }

    private suspend fun work() {
        val ticker = scope.launch {
            while (isActive) {
                pushNotification()
                delay(1500)
            }
        }
        try {
            while (true) {
                val job = queue.poll() ?: break
                cancelled.set(false)
                Live.waiting.remove(job.id)
                val talk = withContext(Dispatchers.IO) { app.catalog.talk(job.id) } ?: continue
                val state = app.store.stateOf(job.id)
                if (state.downloaded) continue
                if (app.prefs.settings.value.offlineOnly) {
                    Live.error = getString(R.string.offline_only_mode)
                    Live.errorId = job.id
                    continue
                }
                if (!job.force && app.prefs.settings.value.wifiOnly && !Net.unmetered(this)) {
                    Live.error = getString(R.string.wifi_only_waiting)
                    Live.errorId = job.id
                    continue
                }
                Live.id = job.id
                Live.percent = 0
                if (Live.errorId == job.id) {
                    Live.errorId = 0
                    Live.error = ""
                }
                try {
                    val file = withContext(Dispatchers.IO) { fetchOverHttp(talk) }
                    if (file != null) {
                        app.store.updateTalk(job.id) { it.copy(localPath = file.path, bytes = file.length()) }
                    }
                } catch (e: Exception) {
                    if (!cancelled.get()) {
                        Live.errorId = job.id
                        Live.error = Errors.describe(this@DownloadService, e, R.string.error_download).take(400)
                    }
                } finally {
                    Live.id = 0
                    Live.percent = 0
                }
            }
        } finally {
            ticker.cancel()
            Live.id = 0
            Live.percent = 0
            Live.waiting.clear()
            running = false
        }
    }

    private fun fetchOverHttp(talk: Talk): File? {
        val target = File(app.store.audioDir(), fileName(talk))
        val part = File(target.parentFile, target.name + ".part")
        var have = if (part.exists()) part.length() else 0L
        val c = Net.open(talk.mediaUrl, range = have)
        try {
            if (c.responseCode == 416 && have > 0L) {
                part.delete()
                return fetchOverHttp(talk)
            }
            if (c.responseCode >= 400) throw HttpStatus(c.responseCode)
            val resuming = c.responseCode == 206
            if (!resuming) have = 0L
            val total = c.contentLengthLong.let { if (it > 0) it + have else 0L }
            var done = have
            Net.body(c).use { input ->
                FileOutputStream(part, resuming).use { out ->
                    val buf = ByteArray(256 * 1024)
                    var last = -1
                    while (true) {
                        if (cancelled.get()) return null
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val pct = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
                        if (pct != last) {
                            last = pct
                            Live.percent = pct
                        }
                    }
                }
            }
            if (total > 0 && done < total) throw CutShort()
            if (!part.renameTo(target)) {
                target.delete()
                part.renameTo(target)
            }
            return target
        } finally {
            runCatching { c.disconnect() }
        }
    }

    private fun fileName(talk: Talk): String {
        val fromUrl = talk.mediaUrl.substringBefore('?').substringAfterLast('.').lowercase()
        val ext = if (fromUrl.length in 2..4 && fromUrl.all { it.isLetterOrDigit() }) fromUrl else "mp3"
        return "talk_${talk.id}.$ext"
    }

    private fun finish() {
        if (running) return
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelfResult(lastStartId)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun goForeground() {
        try {
            startForeground(NOTIF_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } catch (e: IllegalStateException) {
            giveUp(getString(R.string.error_download, getString(R.string.stopped_by_system)))
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        giveUp(getString(R.string.error_download, getString(R.string.stopped_by_system)))
    }

    private fun giveUp(reason: String) {
        cancelled.set(true)
        if (Live.id > 0) {
            Live.errorId = Live.id
            Live.error = reason
        }
        queue.clear()
        Live.waiting.clear()
        Live.id = 0
        Live.percent = 0
        scope.coroutineContext.cancelChildren()
        running = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun pushNotification() =
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIF_ID, buildNotification())

    private fun buildNotification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.channel_downloads), NotificationManager.IMPORTANCE_LOW)
                .apply { setSound(null, null); enableVibration(false) }
        )
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancel = PendingIntent.getService(
            this,
            1,
            Intent(this, DownloadService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = (if (Live.id > 0) runCatching { app.catalog.talk(Live.id)?.title }.getOrNull() else null)
            ?: getString(R.string.app_name)
        val waiting = Live.waiting.size
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(
                if (waiting > 0) getString(R.string.downloading_with_queue, Live.percent, waiting)
                else getString(R.string.downloading, Live.percent)
            )
            .setSmallIcon(R.drawable.ic_note)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setShowWhen(false)
            .setProgress(100, Live.percent, Live.id <= 0)
            .addAction(0, getString(R.string.stop), cancel)
            .build()
    }

    object Live {
        var id by mutableIntStateOf(0)
        var percent by mutableIntStateOf(0)
        var error by mutableStateOf("")
        var errorId by mutableIntStateOf(0)
        val waiting = mutableStateListOf<Int>()

        fun busy(which: Int) = which == id || which in waiting
    }

    companion object {
        const val ACTION_CANCEL = "com.freedomfighter.readersdharma.DOWNLOAD_CANCEL"
        const val ACTION_CANCEL_ONE = "com.freedomfighter.readersdharma.DOWNLOAD_CANCEL_ONE"
        const val EXTRA_ID = "id"
        const val EXTRA_FORCE = "force"
        private const val CHANNEL_ID = "downloads"
        private const val NOTIF_ID = 8

        fun start(ctx: Context, id: Int, force: Boolean = false) {
            runCatching {
                ContextCompat.startForegroundService(
                    ctx,
                    Intent(ctx, DownloadService::class.java).putExtra(EXTRA_ID, id).putExtra(EXTRA_FORCE, force),
                )
            }
        }

        fun cancel(ctx: Context, id: Int) {
            ContextCompat.startForegroundService(
                ctx,
                Intent(ctx, DownloadService::class.java).setAction(ACTION_CANCEL_ONE).putExtra(EXTRA_ID, id),
            )
        }
    }
}
