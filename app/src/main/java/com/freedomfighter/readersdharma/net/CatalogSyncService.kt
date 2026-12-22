package com.freedomfighter.readersdharma.net

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.sqlite.SQLiteDatabase
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.freedomfighter.readersdharma.App
import com.freedomfighter.readersdharma.Errors
import com.freedomfighter.readersdharma.HttpStatus
import com.freedomfighter.readersdharma.MainActivity
import com.freedomfighter.readersdharma.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/**
 * Incremental synchronisation of the Dharma Seed catalogue (`/api/1/`).
 *
 * Uses the stored `edition` timestamp per table so only new or modified items and `x_items`
 * deletions are transferred (a few kilobytes in 1–3 seconds). Can run either:
 * - silently in the background once every 24h on app launch ([syncSilentlyIfDue], no foreground
 *   notification, notifying only when new talks actually arrived), or
 * - interactively via this ForegroundService when the listener taps "Update Dharma Seed catalogue".
 */
class CatalogSyncService : Service() {
    private val cancelled = AtomicBoolean(false)
    private var running = false
    private var lastStartId = 0
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val app get() = application as App

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        goForeground()
        if (intent?.action == ACTION_CANCEL) {
            cancelled.set(true)
            if (!running) finish()
            return START_NOT_STICKY
        }
        if (!running) {
            running = true
            cancelled.set(false)
            scope.launch {
                runSync()
                finish()
            }
        }
        return START_NOT_STICKY
    }

    private class SyncCancelled : RuntimeException()

    private suspend fun runSync() {
        silentCancelled.set(true)
        Live.running = true
        Live.error = ""
        Live.summary = ""
        Live.percent = 0
        try {
            val addedTalks = syncMutex.withLock {
                if (cancelled.get()) 0
                else withContext(Dispatchers.IO) {
                    Engine(app, cancelled) { phaseRes, pct -> updateStatus(getString(phaseRes), pct) }.syncAll()
                }
            }
            if (!cancelled.get()) {
                app.catalog.notifyUpdated()
                Live.summary = if (addedTalks > 0) {
                    resources.getQuantityString(R.plurals.catalog_updated_new, addedTalks, addedTalks)
                } else {
                    getString(R.string.catalog_already_current)
                }
            }
        } catch (_: SyncCancelled) {
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!cancelled.get()) {
                Live.error = Errors.describe(this@CatalogSyncService, e, R.string.error_refresh).take(300)
            }
        } finally {
            Live.running = false
            Live.phase = ""
            Live.percent = 0
            running = false
        }
    }

    private class Engine(
        private val app: App,
        private val cancelled: AtomicBoolean,
        private val onStatus: (Int, Int) -> Unit = { _, _ -> },
    ) {
        private val http by lazy {
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(35, TimeUnit.SECONDS)
                .build()
        }

        private fun checkNotCancelled() {
            if (cancelled.get()) throw SyncCancelled()
        }

        fun syncAll(): Int {
        val db = app.catalog.db()
        var ftsNeedsRebuild = false

        // 1. Teachers
        onStatus(R.string.sync_phase_teachers, 10)
        val tDelta = fetchDelta("teachers", app.catalog.getMeta("edition_teachers"))
        checkNotCancelled()
        if (tDelta.ids.isNotEmpty() || tDelta.deletedIds.isNotEmpty()) {
            db.beginTransaction()
            try {
                deleteIds(db, "teachers", tDelta.deletedIds)
                fetchDetails("teachers", tDelta.ids) { _, obj ->
                    val name = obj.optString("name", "").trim()
                    if (name.isNotEmpty()) {
                        val cv = ContentValues().apply {
                            put("id", obj.getInt("id"))
                            put("name", name)
                            put("bio", obj.optString("bio", "").trim())
                            put("website", obj.optString("website", "").trim())
                            put("donation_url", obj.optString("donation_url", "").trim())
                            put("photo", obj.optString("photo", "").trim())
                            put("monastic", if (obj.optBoolean("monastic", false)) 1 else 0)
                            put("is_public", if (obj.optBoolean("public", true)) 1 else 0)
                        }
                        db.insertWithOnConflict("teachers", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                    }
                }
                checkNotCancelled()
                if (tDelta.edition.isNotBlank()) app.catalog.setMeta("edition_teachers", tDelta.edition)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } else if (tDelta.edition.isNotBlank()) {
            checkNotCancelled()
            app.catalog.setMeta("edition_teachers", tDelta.edition)
        }

        // 2. Venues
        onStatus(R.string.sync_phase_venues, 25)
        val vDelta = fetchDelta("venues", app.catalog.getMeta("edition_venues"))
        checkNotCancelled()
        if (vDelta.ids.isNotEmpty() || vDelta.deletedIds.isNotEmpty()) {
            db.beginTransaction()
            try {
                deleteIds(db, "venues", vDelta.deletedIds)
                fetchDetails("venues", vDelta.ids) { _, obj ->
                    val name = obj.optString("name", "").trim()
                    if (name.isNotEmpty()) {
                        val cv = ContentValues().apply {
                            put("id", obj.getInt("id"))
                            put("name", name)
                            put("code", obj.optString("venue_code", "").trim())
                            put("location", obj.optString("location", "").trim())
                            put("description", obj.optString("description", "").trim())
                            put("website", obj.optString("website", "").trim())
                            put("has_view", if (obj.optBoolean("has_venue_view", false)) 1 else 0)
                        }
                        db.insertWithOnConflict("venues", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                    }
                }
                checkNotCancelled()
                if (vDelta.edition.isNotBlank()) app.catalog.setMeta("edition_venues", vDelta.edition)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } else if (vDelta.edition.isNotBlank()) {
            checkNotCancelled()
            app.catalog.setMeta("edition_venues", vDelta.edition)
        }

        // 3. Retreats
        onStatus(R.string.sync_phase_retreats, 40)
        val rDelta = fetchDelta("retreats", app.catalog.getMeta("edition_retreats"))
        checkNotCancelled()
        if (rDelta.ids.isNotEmpty() || rDelta.deletedIds.isNotEmpty()) {
            db.beginTransaction()
            try {
                deleteIds(db, "retreats", rDelta.deletedIds)
                fetchDetails("retreats", rDelta.ids) { _, obj ->
                    val name = obj.optString("name", "").trim()
                    if (name.isNotEmpty()) {
                        val cv = ContentValues().apply {
                            put("id", obj.getInt("id"))
                            put("name", name)
                            put("description", obj.optString("description", "").trim())
                            put("venue_id", obj.optInt("venue_id", 0))
                            put("start_date", obj.optString("start_date", "").take(10))
                            put("end_date", obj.optString("end_date", "").take(10))
                        }
                        db.insertWithOnConflict("retreats", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                    }
                }
                checkNotCancelled()
                if (rDelta.edition.isNotBlank()) app.catalog.setMeta("edition_retreats", rDelta.edition)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } else if (rDelta.edition.isNotBlank()) {
            checkNotCancelled()
            app.catalog.setMeta("edition_retreats", rDelta.edition)
        }

        // 4. Talks
        onStatus(R.string.sync_phase_talks, 55)
        val tkDelta = fetchDelta("talks", app.catalog.getMeta("edition_talks"))
        checkNotCancelled()
        var newlyInserted = 0

        if (tkDelta.ids.isNotEmpty() || tkDelta.deletedIds.isNotEmpty()) {
            val teacherNames = loadNameMap(db, "teachers")
            val venueNames = loadNameMap(db, "venues")
            val retreatNames = loadNameMap(db, "retreats")
            val existingIds = HashSet<Int>()
            for (chunk in tkDelta.ids.chunked(400)) {
                db.rawQuery("SELECT id FROM talks WHERE id IN (${chunk.joinToString(",")})", null).use { c ->
                    while (c.moveToNext()) existingIds += c.getInt(0)
                }
            }
            if (tkDelta.deletedIds.isNotEmpty() || existingIds.isNotEmpty()) {
                ftsNeedsRebuild = true
            }

            val insertedIds = ArrayList<Int>()
            db.beginTransaction()
            try {
                if (tkDelta.deletedIds.isNotEmpty()) {
                    deleteIds(db, "talks", tkDelta.deletedIds)
                    for (chunk in tkDelta.deletedIds.chunked(400)) {
                        db.execSQL("DELETE FROM talk_teachers WHERE talk_id IN (${chunk.joinToString(",")})")
                    }
                }
                val totalBatches = ((tkDelta.ids.size + 499) / 500).coerceAtLeast(1)
                fetchDetails("talks", tkDelta.ids, onBatch = { idx ->
                    onStatus(R.string.sync_phase_talks, 55 + (idx * 35 / totalBatches))
                }) { _, obj ->
                    val id = obj.getInt("id")
                    val title = obj.optString("title", "").trim()
                    val audioUrl = obj.optString("audio_url", "").trim()
                    if (title.isNotEmpty() && audioUrl.isNotEmpty()) {
                        var primaryTid = obj.optInt("teacher_id", 0)
                        val allTids = ArrayList<Int>()
                        if (primaryTid > 0) allTids += primaryTid
                        val tArr = obj.optJSONArray("teachers")
                        if (tArr != null) {
                            for (k in 0 until tArr.length()) {
                                val x = tArr.optInt(k, 0)
                                if (x > 0 && x !in allTids) allTids += x
                            }
                        }
                        if (primaryTid == 0 && allTids.isNotEmpty()) primaryTid = allTids[0]
                        val displayTeachers = allTids.mapNotNull { teacherNames[it] }.joinToString(", ")
                            .ifBlank { teacherNames[primaryTid].orEmpty() }
                        val coTeachers = if (allTids.size > 1) allTids.drop(1).joinToString(",") else ""
                        val vid = obj.optInt("venue_id", 0)
                        val rid = obj.optInt("retreat_id", 0)
                        val durMin = obj.optDouble("duration_in_minutes", 0.0)
                        val durSec = if (durMin.isNaN() || durMin < 0.0) 0 else (durMin * 60.0).roundToInt()
                        val recDateRaw = obj.optString("rec_date", "").trim()
                        val recSec = parseRecSec(obj.optDouble("recording_date_in_seconds", 0.0), recDateRaw)

                        val cv = ContentValues().apply {
                            put("id", id)
                            put("title", title)
                            put("description", obj.optString("description", "").trim())
                            put("teacher_id", primaryTid)
                            put("teacher_name", displayTeachers)
                            put("co_teachers", coTeachers)
                            put("venue_id", vid)
                            put("venue_name", venueNames[vid].orEmpty())
                            put("retreat_id", rid)
                            put("retreat_name", retreatNames[rid].orEmpty())
                            put("language_id", obj.optInt("language_id", 1).let { if (it <= 0) 1 else it })
                            put("recording_type", obj.optString("recording_type", "Talk").ifBlank { "Talk" })
                            put("rec_date", recDateRaw.take(10))
                            put("rec_sec", recSec)
                            put("duration_sec", durSec)
                            put("audio_url", audioUrl)
                        }
                        db.insertWithOnConflict("talks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                        db.execSQL("DELETE FROM talk_teachers WHERE talk_id = ?", arrayOf(id))
                        for (tid in allTids) {
                            val tt = ContentValues().apply {
                                put("talk_id", id)
                                put("teacher_id", tid)
                            }
                            db.insertWithOnConflict("talk_teachers", null, tt, SQLiteDatabase.CONFLICT_IGNORE)
                        }
                        if (id !in existingIds) {
                            newlyInserted++
                            insertedIds += id
                        }
                    }
                }

                checkNotCancelled()
                onStatus(R.string.sync_phase_indexing, 92)
                if (ftsNeedsRebuild) {
                    db.execSQL("INSERT INTO talks_fts(talks_fts) VALUES('rebuild')")
                } else if (insertedIds.isNotEmpty()) {
                    for (chunk in insertedIds.chunked(400)) {
                        db.execSQL(
                            """
                            INSERT INTO talks_fts(docid, title, description, teacher_name, retreat_name)
                            SELECT id, title, description, teacher_name, retreat_name FROM talks
                            WHERE id IN (${chunk.joinToString(",")})
                            """.trimIndent()
                        )
                    }
                }

                db.execSQL(
                    """
                    UPDATE teachers SET
                        talk_count = COALESCE((SELECT COUNT(*) FROM talk_teachers tt WHERE tt.teacher_id = teachers.id), 0),
                        latest_rec_sec = COALESCE((
                            SELECT MAX(t.rec_sec) FROM talks t
                            JOIN talk_teachers tt ON tt.talk_id = t.id
                            WHERE tt.teacher_id = teachers.id
                        ), 0)
                    """.trimIndent()
                )
                db.execSQL("UPDATE venues SET talk_count = COALESCE((SELECT COUNT(*) FROM talks t WHERE t.venue_id = venues.id), 0)")
                db.execSQL("UPDATE retreats SET talk_count = COALESCE((SELECT COUNT(*) FROM talks t WHERE t.retreat_id = retreats.id), 0)")

                checkNotCancelled()
                if (tkDelta.edition.isNotBlank()) app.catalog.setMeta("edition_talks", tkDelta.edition)
                app.catalog.setMeta("last_sync_ms", System.currentTimeMillis().toString())
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } else {
            checkNotCancelled()
            if (tkDelta.edition.isNotBlank()) app.catalog.setMeta("edition_talks", tkDelta.edition)
            app.catalog.setMeta("last_sync_ms", System.currentTimeMillis().toString())
        }
        return newlyInserted
    }

    private data class Delta(val edition: String, val ids: List<Int>, val deletedIds: List<Int>)

    private fun fetchDelta(endpoint: String, edition: String): Delta {
        checkNotCancelled()
        val form = FormBody.Builder().add("detail", "0").apply {
            if (edition.isNotBlank()) add("edition", edition)
        }.build()
        val req = Request.Builder()
            .url("https://www.dharmaseed.org/api/1/$endpoint/")
            .header("User-Agent", Net.AGENT)
            .post(form)
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw HttpStatus(resp.code)
            val bodyStr = resp.body!!.string()
            checkNotCancelled()
            val json = JSONObject(bodyStr)
            val newEdition = json.optString("edition", edition)
            val itemsArr = json.optJSONArray("items")
            val ids = ArrayList<Int>()
            if (itemsArr != null) {
                for (i in 0 until itemsArr.length()) ids += itemsArr.getInt(i)
            }
            val delArr = json.optJSONArray("x_items")
            val del = ArrayList<Int>()
            if (delArr != null) {
                for (i in 0 until delArr.length()) del += delArr.getInt(i)
            }
            return Delta(newEdition, ids.sortedDescending(), del)
        }
    }

    private fun fetchDetails(
        endpoint: String,
        ids: List<Int>,
        onBatch: (Int) -> Unit = {},
        onItem: (Int, JSONObject) -> Unit,
    ) {
        if (ids.isEmpty()) return
        ids.chunked(500).forEachIndexed { idx, batch ->
            checkNotCancelled()
            onBatch(idx)
            val form = FormBody.Builder()
                .add("detail", "1")
                .add("items", batch.joinToString(","))
                .build()
            val req = Request.Builder()
                .url("https://www.dharmaseed.org/api/1/$endpoint/")
                .header("User-Agent", Net.AGENT)
                .post(form)
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw HttpStatus(resp.code)
                val bodyStr = resp.body!!.string()
                checkNotCancelled()
                val json = JSONObject(bodyStr)
                val itemsObj = json.optJSONObject("items") ?: return@use
                val keys = itemsObj.keys()
                while (keys.hasNext()) {
                    checkNotCancelled()
                    val k = keys.next()
                    val item = itemsObj.optJSONObject(k) ?: continue
                    onItem(k.toIntOrNull() ?: item.optInt("id"), item)
                }
            }
        }
        checkNotCancelled()
    }

    private fun loadNameMap(db: SQLiteDatabase, table: String): Map<Int, String> {
        val map = HashMap<Int, String>()
        db.rawQuery("SELECT id, name FROM $table", null).use { c ->
            while (c.moveToNext()) map[c.getInt(0)] = c.getString(1) ?: ""
        }
        return map
    }

    private fun deleteIds(db: SQLiteDatabase, table: String, ids: List<Int>) {
        for (chunk in ids.chunked(400)) {
            db.execSQL("DELETE FROM $table WHERE id IN (${chunk.joinToString(",")})")
        }
    }

    private fun parseRecSec(secField: Double, recDate: String): Long {
        if (!secField.isNaN() && secField > 0.0) return secField.toLong()
        if (recDate.length >= 10) {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            runCatching { return (fmt.parse(recDate.take(10))?.time ?: 0L) / 1000L }
        }
        return 0L
    }
    }

    private fun updateStatus(phase: String, percent: Int) {
        Live.phase = phase
        Live.percent = percent
        pushNotification()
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
            Live.error = getString(R.string.error_refresh, getString(R.string.stopped_by_system))
            Live.running = false
            running = false
            stopSelf()
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        cancelled.set(true)
        Live.error = getString(R.string.error_refresh, getString(R.string.stopped_by_system))
        Live.running = false
        running = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun pushNotification() =
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIF_ID, buildNotification())

    private fun buildNotification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.channel_catalog_sync), NotificationManager.IMPORTANCE_LOW)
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
            Intent(this, CatalogSyncService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.update_catalog))
            .setContentText(Live.phase.ifBlank { getString(R.string.sync_phase_talks) })
            .setSmallIcon(R.drawable.ic_note)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setShowWhen(false)
            .setProgress(100, Live.percent, Live.percent <= 0)
            .addAction(0, getString(R.string.stop), cancel)
            .build()
    }

    object Live {
        var running by mutableStateOf(false)
        var phase by mutableStateOf("")
        var percent by mutableIntStateOf(0)
        var summary by mutableStateOf("")
        var error by mutableStateOf("")
    }

    companion object {
        const val ACTION_CANCEL = "com.freedomfighter.readersdharma.SYNC_CANCEL"
        private const val CHANNEL_ID = "catalog_sync"
        private const val NOTIF_ID = 10
        private const val AUTO_SYNC_INTERVAL_MS = 20L * 3600_000L
        private val syncMutex = Mutex()
        private val silentCancelled = AtomicBoolean(false)

        fun start(ctx: Context) {
            if (!Live.running) {
                runCatching {
                    ContextCompat.startForegroundService(ctx, Intent(ctx, CatalogSyncService::class.java))
                }
            }
        }

        fun cancel(ctx: Context) {
            if (Live.running) {
                ContextCompat.startForegroundService(
                    ctx,
                    Intent(ctx, CatalogSyncService::class.java).setAction(ACTION_CANCEL),
                )
            }
        }

        /**
         * Quietly refreshes the Dharma Seed catalogue in the background at most once per day
         * when online, without posting a ForegroundService notification or bothering the listener
         * on offline/already-up-to-date runs.
         */
        suspend fun syncSilentlyIfDue(app: App) {
            val s = app.prefs.settings.value
            if (!s.autoUpdateCatalog || s.offlineOnly) return
            if (s.wifiOnly && !Net.unmetered(app)) return
            if (!Net.online(app) || Live.running) return
            val lastMs = withContext(Dispatchers.IO) {
                app.catalog.getMeta("last_sync_ms").toLongOrNull() ?: 0L
            }
            if (System.currentTimeMillis() - lastMs < AUTO_SYNC_INTERVAL_MS) return
            if (!syncMutex.tryLock()) return
            silentCancelled.set(false)
            try {
                val added = withContext(Dispatchers.IO) {
                    runCatching { Engine(app, silentCancelled).syncAll() }.getOrDefault(-1)
                }
                if (added > 0 && !silentCancelled.get()) {
                    app.catalog.notifyUpdated()
                    Live.summary = app.resources.getQuantityString(R.plurals.catalog_updated_new, added, added)
                }
            } finally {
                syncMutex.unlock()
            }
        }
    }
}
