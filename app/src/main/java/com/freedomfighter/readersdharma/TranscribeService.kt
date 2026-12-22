package com.freedomfighter.readersdharma

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.freedomfighter.readers.speech.summary.LlamaLib
import com.freedomfighter.readers.speech.summary.Summariser
import com.freedomfighter.readers.speech.summary.SummaryModel
import com.freedomfighter.readers.speech.translate.TranslateModel
import com.freedomfighter.readers.speech.translate.Translator
import com.freedomfighter.readers.speech.whisper.Models
import com.freedomfighter.readers.speech.whisper.Segment
import com.freedomfighter.readers.speech.whisper.WhisperLib
import com.freedomfighter.readersdharma.data.Line
import com.freedomfighter.readersdharma.data.Prefs
import com.freedomfighter.readersdharma.data.Transcripts
import com.freedomfighter.readersdharma.data.spoken
import com.freedomfighter.readersdharma.net.Net
import com.freedomfighter.readersdharma.net.Shelf
import com.freedomfighter.readersdharma.transcribe.LanguageDoubt
import com.freedomfighter.readersdharma.transcribe.Transcriber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

class TranscribeService : Service() {
    private data class Job(
        val id: Int,
        val language: String = "",
        val model: String = Models.DEFAULT,
        val withSummary: Boolean = false,
        val pointsOnly: Boolean = false,
        val translateTo: String = "",
        val sure: Boolean = false,
    )

    private val queue = ConcurrentLinkedQueue<Job>()
    private val cancelled = AtomicBoolean(false)
    private var running = false
    private var lastStartId = 0
    private var lock: PowerManager.WakeLock? = null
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
                WhisperLib.cancel()
                LlamaLib.cancel()
                if (!running) finish()
                return START_NOT_STICKY
            }
            else -> {
                val id = intent?.getIntExtra(EXTRA_ID, 0) ?: 0
                if (id > 0) {
                    val target = intent?.getStringExtra(EXTRA_TRANSLATE_TO).orEmpty()
                    val pointsOnly = intent?.getBooleanExtra(EXTRA_POINTS_ONLY, false) ?: false
                    if (queue.none { it.id == id && it.translateTo == target && it.pointsOnly == pointsOnly } &&
                        !(Live.id == id && Live.phase.isNotBlank())
                    ) {
                        queue.add(
                            Job(
                                id = id,
                                language = intent?.getStringExtra(EXTRA_LANGUAGE).orEmpty(),
                                model = intent?.getStringExtra(EXTRA_MODEL) ?: Models.DEFAULT,
                                withSummary = intent?.getBooleanExtra(EXTRA_WITH_SUMMARY, false) ?: false,
                                pointsOnly = pointsOnly,
                                translateTo = target,
                                sure = intent?.getBooleanExtra(EXTRA_SURE, false) ?: false,
                            )
                        )
                        if (target.isBlank() && !pointsOnly) Live.doubts.remove(id)
                        Live.waiting.add(id)
                    }
                }
            }
        }
        if (!running) {
            running = true
            cancelled.set(false)
            scope.launch {
                work()
                finish()
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun work() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ReadersDharma:transcribe")
            .apply { setReferenceCounted(false); acquire(6 * 60 * 60 * 1000L) }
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
                Live.id = job.id
                if (Live.errorId == job.id) {
                    Live.errorId = 0
                    Live.error = ""
                }
                try {
                    when {
                        job.pointsOnly -> summarise(job)
                        job.translateTo.isNotBlank() -> translate(job)
                        else -> transcribe(job)
                    }
                } catch (e: Exception) {
                    if (!cancelled.get()) {
                        Live.error = Errors.describe(
                            this@TranscribeService,
                            e,
                            when {
                                job.pointsOnly -> R.string.error_summary
                                job.translateTo.isNotBlank() -> R.string.error_translation
                                else -> R.string.error_transcription
                            },
                        ).take(400)
                        Live.errorId = job.id
                    }
                } finally {
                    Live.id = 0
                    Live.phase = ""
                    Live.percent = 0
                }
            }
        } finally {
            ticker.cancel()
            Live.id = 0
            Live.phase = ""
            Live.percent = 0
            Live.waiting.clear()
            runCatching { if (lock?.isHeld == true) lock?.release() }
            running = false
        }
    }

    private suspend fun transcribe(job: Job) {
        val talk = withContext(Dispatchers.IO) { app.catalog.talk(job.id) } ?: return
        val st = app.store.stateOf(job.id)
        val result = withContext(Dispatchers.Default) {
            try {
                Transcriber.run(
                    this@TranscribeService,
                    talk,
                    st,
                    job.language.ifBlank { null },
                    job.model,
                    check = job.language.isNotBlank() && !job.sure,
                    onProgress = { phase, percent -> Live.phase = phase; Live.percent = percent },
                    cancelled = { cancelled.get() },
                )
            } catch (d: LanguageDoubt) {
                Live.doubts[job.id] = Doubt(d.heard, d.chosen, job.model, job.withSummary)
                null
            }
        } ?: return

        if (cancelled.get()) return
        Live.phase = PHASE_SAVE
        val (heard, lines) = result
        val idStr = job.id.toString()
        val body = Transcripts.asText(lines)
        withContext(Dispatchers.IO) {
            Transcripts.save(this@TranscribeService, idStr, heard, lines)
            val uri = runCatching {
                Transcriber.exportMediaStore(this@TranscribeService, talk, st.transcriptUri, body)
            }.getOrNull()
            app.store.updateTalk(job.id) {
                it.copy(
                    transcript = true,
                    transcriptLanguage = heard,
                    hasPoints = false,
                    transcriptUri = uri?.toString() ?: it.transcriptUri,
                )
            }
        }
        if (job.withSummary && !cancelled.get() && SummaryModel.phoneCanHoldIt(this)) {
            runCatching { summariseInternal(job.id, Prefs.deviceLanguage(), explicit = false) }
        }
        Shelf.send(app)
    }

    private suspend fun summarise(job: Job) {
        val lang = job.language.ifBlank { Prefs.deviceLanguage() }
        val ok = summariseInternal(job.id, lang, explicit = true)
        if (!ok && !cancelled.get()) {
            throw Shown(getString(R.string.summary_failed))
        }
    }

    private suspend fun summariseInternal(talkId: Int, language: String, explicit: Boolean = false): Boolean {
        val talk = withContext(Dispatchers.IO) { app.catalog.talk(talkId) } ?: return false
        val idStr = talkId.toString()
        val source = Transcripts.load(this, idStr) ?: return false
        if (!SummaryModel.isDownloaded(this)) {
            val s = app.prefs.settings.value
            if (s.offlineOnly) {
                if (explicit) throw Shown(getString(R.string.offline_only_mode))
                return false
            }
            if (s.wifiOnly && !Net.unmetered(this)) {
                if (explicit) throw Shown(getString(R.string.wifi_only_waiting))
                return false
            }
            Live.phase = PHASE_MODEL
            Live.percent = 0
            withContext(Dispatchers.IO) {
                SummaryModel.download(this@TranscribeService, { Live.percent = it }, { cancelled.get() })
            }
        }
        if (cancelled.get()) return false
        if (!SummaryModel.roomRightNow(this)) {
            if (explicit) throw Shown(getString(R.string.not_enough_free_memory))
            return false
        }
        val handle = SummaryModel.open(this) ?: throw Shown(getString(R.string.model_not_here))
        Live.phase = PHASE_SUMMARY
        Live.percent = 0
        val body = Transcripts.asText(source.second)
        val points = withContext(Dispatchers.Default) {
            handle.use {
                Summariser.summarise(it.path, body, language, { Live.percent = it }, { cancelled.get() })
            }
        } ?: return false
        if (cancelled.get()) return false
        Live.phase = PHASE_SAVE
        withContext(Dispatchers.IO) {
            Transcripts.savePoints(this@TranscribeService, idStr, points)
            val st = app.store.stateOf(talkId)
            val fullTxt = Transcriber.renderTxt(this@TranscribeService, talk, body, points)
            val uri = runCatching { Transcriber.exportMediaStore(this@TranscribeService, talk, st.transcriptUri, fullTxt) }.getOrNull()
            app.store.updateTalk(talkId) {
                it.copy(hasPoints = true, transcriptUri = uri?.toString() ?: it.transcriptUri)
            }
        }
        return true
    }

    private suspend fun translate(job: Job) {
        val idStr = job.id.toString()
        val source = Transcripts.load(this, idStr) ?: return
        if (!TranslateModel.isDownloaded(this)) {
            val s = app.prefs.settings.value
            if (s.offlineOnly) throw Shown(getString(R.string.offline_only_mode))
            if (s.wifiOnly && !Net.unmetered(this)) throw Shown(getString(R.string.wifi_only_waiting))
            Live.phase = PHASE_MODEL
            Live.percent = 0
            withContext(Dispatchers.IO) {
                TranslateModel.download(this@TranscribeService, { Live.percent = it }, { cancelled.get() })
            }
        }
        if (cancelled.get()) return
        if (!TranslateModel.roomRightNow(this)) {
            throw Shown(getString(R.string.not_enough_free_memory))
        }
        val handle = TranslateModel.open(this) ?: throw Shown(getString(R.string.model_not_here))
        Live.phase = PHASE_TRANSLATE
        Live.percent = 0
        val blocks = withContext(Dispatchers.Default) {
            handle.use {
                Translator.translate(
                    handle.path,
                    source.second.map { Segment(it.startMs, it.endMs, it.text) },
                    job.translateTo,
                    { Live.percent = it },
                    { cancelled.get() },
                    keepInRam = TranslateModel.canPinWeights(this@TranscribeService),
                )
            }
        } ?: return
        if (cancelled.get()) return
        Live.phase = PHASE_SAVE
        withContext(Dispatchers.IO) {
            Transcripts.saveTranslation(
                this@TranscribeService,
                idStr,
                job.translateTo,
                blocks.map { Line(it.startMs, it.endMs, it.text) },
            )
            app.store.updateTalk(job.id) { it.copy(translation = job.translateTo) }
        }
        Shelf.send(app)
    }

    private fun finish() {
        if (running) return
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelfResult(lastStartId)
    }

    override fun onDestroy() {
        scope.cancel()
        runCatching { if (lock?.isHeld == true) lock?.release() }
        super.onDestroy()
    }

    private fun goForeground() {
        try {
            startForeground(NOTIF_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } catch (e: IllegalStateException) {
            giveUp()
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        giveUp()
    }

    private fun giveUp() {
        cancelled.set(true)
        WhisperLib.cancel()
        LlamaLib.cancel()
        if (Live.id > 0) {
            Live.errorId = Live.id
            Live.error = getString(R.string.error_transcription, getString(R.string.stopped_by_system))
        }
        queue.clear()
        Live.waiting.clear()
        Live.id = 0
        Live.phase = ""
        Live.percent = 0
        scope.coroutineContext.cancelChildren()
        running = false
        runCatching { if (lock?.isHeld == true) lock?.release() }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun pushNotification() =
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIF_ID, buildNotification())

    private fun buildNotification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.channel_transcription), NotificationManager.IMPORTANCE_LOW)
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
            Intent(this, TranscribeService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = (if (Live.id > 0) runCatching { app.catalog.talk(Live.id)?.title }.getOrNull() else null)
            ?: getString(R.string.app_name)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(phaseLabel(this, Live.phase, Live.percent))
            .setSmallIcon(R.drawable.ic_note)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setShowWhen(false)
            .setProgress(100, Live.percent, Live.phase.isEmpty() || Live.phase == PHASE_SAVE)
            .addAction(0, getString(R.string.stop), cancel)
            .build()
    }

    object Live {
        var id by mutableIntStateOf(0)
        var phase by mutableStateOf("")
        var percent by mutableIntStateOf(0)
        var error by mutableStateOf("")
        var errorId by mutableIntStateOf(0)
        val waiting = mutableStateListOf<Int>()
        val doubts = mutableStateMapOf<Int, Doubt>()

        fun busy(which: Int) = which == id || which in waiting

        private var timed = ""
        private var since = 0L

        fun remaining(phase: String, percent: Int): Long {
            if (phase != timed) {
                timed = phase
                since = SystemClock.elapsedRealtime()
            }
            if (since == 0L || percent < 5 || percent >= 100) return -1
            val gone = SystemClock.elapsedRealtime() - since
            return if (gone < 30_000) -1 else gone * (100 - percent) / percent
        }
    }

    data class Doubt(val heard: String, val chosen: String, val model: String, val withSummary: Boolean)

    companion object {
        const val ACTION_CANCEL = "com.freedomfighter.readersdharma.TRANSCRIBE_CANCEL"
        const val EXTRA_ID = "id"
        const val EXTRA_LANGUAGE = "language"
        const val EXTRA_MODEL = "model"
        const val EXTRA_WITH_SUMMARY = "with_summary"
        const val EXTRA_POINTS_ONLY = "points_only"
        const val EXTRA_TRANSLATE_TO = "translate_to"
        const val EXTRA_SURE = "sure"
        const val PHASE_MODEL = "model"
        const val PHASE_LANGUAGE = "language"
        const val PHASE_TRANSCRIBE = "transcribe"
        const val PHASE_SUMMARY = "summary"
        const val PHASE_TRANSLATE = "translate"
        const val PHASE_SAVE = "save"
        private const val CHANNEL_ID = "transcription"
        private const val NOTIF_ID = 9

        fun phaseLabel(ctx: Context, phase: String, percent: Int): String {
            val label = when (phase) {
                PHASE_MODEL -> ctx.getString(R.string.phase_model, percent)
                PHASE_LANGUAGE -> ctx.getString(R.string.phase_language)
                PHASE_TRANSCRIBE -> ctx.getString(R.string.phase_transcribe, percent)
                PHASE_SUMMARY -> ctx.getString(R.string.phase_summary, percent)
                PHASE_TRANSLATE -> ctx.getString(R.string.phase_translate, percent)
                PHASE_SAVE -> ctx.getString(R.string.phase_save)
                else -> ctx.getString(R.string.phase_waiting)
            }
            val rest = Live.remaining(phase, percent)
            return if (rest < 0) label else label + " · " + ctx.getString(R.string.still, spoken(ctx, rest))
        }

        fun transcribe(
            ctx: Context,
            id: Int,
            language: String,
            model: String,
            withSummary: Boolean = false,
            sure: Boolean = false,
        ) {
            ContextCompat.startForegroundService(
                ctx,
                Intent(ctx, TranscribeService::class.java)
                    .putExtra(EXTRA_ID, id)
                    .putExtra(EXTRA_LANGUAGE, language)
                    .putExtra(EXTRA_MODEL, model)
                    .putExtra(EXTRA_WITH_SUMMARY, withSummary)
                    .putExtra(EXTRA_SURE, sure),
            )
        }

        fun points(ctx: Context, id: Int, language: String = "") {
            ContextCompat.startForegroundService(
                ctx,
                Intent(ctx, TranscribeService::class.java)
                    .putExtra(EXTRA_ID, id)
                    .putExtra(EXTRA_LANGUAGE, language)
                    .putExtra(EXTRA_POINTS_ONLY, true),
            )
        }

        fun translate(ctx: Context, id: Int, target: String) {
            ContextCompat.startForegroundService(
                ctx,
                Intent(ctx, TranscribeService::class.java)
                    .putExtra(EXTRA_ID, id)
                    .putExtra(EXTRA_TRANSLATE_TO, target),
            )
        }

        fun cancel(ctx: Context) {
            if (Live.id > 0 || Live.waiting.isNotEmpty()) {
                ContextCompat.startForegroundService(
                    ctx,
                    Intent(ctx, TranscribeService::class.java).setAction(ACTION_CANCEL),
                )
            }
        }
    }
}
