package com.freedomfighter.readersdharma.net

import com.freedomfighter.readersdharma.App
import com.freedomfighter.readersdharma.data.Epub
import com.freedomfighter.readersdharma.data.Settings
import com.freedomfighter.readersdharma.data.TalkState
import com.freedomfighter.readersdharma.data.Transcripts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Sends transcripts as small EPUBs to `<Reader's Books WebDAV>/transcriptions/<Teacher>/<Title>.epub`.
 * Never overwrites an EPUB already on the drive, so highlights made in Reader's Books stay intact.
 */
object Shelf {
    const val FOLDER = "transcriptions"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    }

    @Volatile private var running = false
    @Volatile private var again = false

    class Refused : IOException("wrong login")

    fun configured(s: Settings) = s.shelfUrl.isNotBlank() && s.shelfUsername.isNotBlank() && s.shelfPassword.isNotEmpty()

    fun wanted(st: TalkState): String =
        if (!st.transcript) "" else if (st.translation.isBlank()) "t" else "t+" + st.translation

    fun pending(app: App): List<TalkState> =
        app.store.states.value.values.filter { it.transcript && it.sent != wanted(it) }

    fun send(app: App, manual: Boolean = false, after: ((String) -> Unit)? = null) {
        val s = app.prefs.settings.value
        if (!configured(s)) return
        if (s.offlineOnly) return
        if (!manual && s.wifiOnly && !Net.unmetered(app)) return
        if (!manual && after == null && pending(app).isEmpty()) return
        if (running) {
            again = true
            return
        }
        running = true
        scope.launch {
            var failure = ""
            try {
                for (st in pending(app)) {
                    try {
                        one(app, s, st)
                    } catch (x: Refused) {
                        failure = "login"
                        break
                    } catch (x: Exception) {
                        failure = x.message ?: x.javaClass.simpleName
                    }
                }
            } finally {
                running = false
                app.prefs.setShelfError(failure)
                after?.let { tell -> launch(Dispatchers.Main) { tell(failure) } }
                if (again) {
                    again = false
                    send(app)
                }
            }
        }
    }

    private fun enc(segment: String) = URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

    private fun check(code: Int) {
        if (code == 401 || code == 403) throw Refused()
        if (code !in 200..299) throw IOException("HTTP $code")
    }

    private fun folder(url: String, auth: String) {
        http.newCall(Request.Builder().url(url).method("MKCOL", null).header("Authorization", auth).build()).execute()
            .use { if (it.code != 201 && it.code != 405 && it.code != 301) check(it.code) }
    }

    private fun there(url: String, auth: String): Boolean =
        http.newCall(Request.Builder().url(url).head().header("Authorization", auth).build()).execute().use {
            if (it.code == 401 || it.code == 403) throw Refused()
            it.code == 200
        }

    private fun put(url: String, auth: String, body: ByteArray) {
        http.newCall(
            Request.Builder()
                .url(url)
                .put(body.toRequestBody("application/epub+zip".toMediaType()))
                .header("Authorization", auth)
                .build()
        ).execute().use { check(it.code) }
    }

    private fun one(app: App, s: Settings, st: TalkState) {
        val talk = app.catalog.talk(st.id) ?: return
        val idStr = st.id.toString()
        val auth = Credentials.basic(s.shelfUsername.trim(), s.shelfPassword, Charsets.UTF_8)
        val author = talk.teacherName.ifBlank { "Dharma Seed" }
        val base = s.shelfUrl.trim().trimEnd('/') + "/" + enc(FOLDER) + "/"
        val place = base + enc(Epub.fileName(author)) + "/"
        val name = Epub.fileName(talk.title)
        val source = listOf(author, talk.venueName, talk.recDate).filter { it.isNotBlank() }.joinToString(" · ")
        var made = false
        fun folders() {
            if (!made) {
                folder(base, auth)
                folder(place, auth)
                made = true
            }
        }
        if (!st.sent.startsWith("t")) {
            val (language, lines) = Transcripts.load(app, idStr) ?: return
            val target = place + enc("$name.epub")
            if (!there(target, auth)) {
                folders()
                put(target, auth, Epub.build(idStr, talk.title, author, language, source, Transcripts.asText(lines)))
            }
            app.store.updateTalk(st.id) { it.copy(sent = "t") }
        }
        if (st.translation.isNotBlank() && st.sent != wanted(st)) {
            val lines = Transcripts.loadTranslation(app, idStr, st.translation) ?: return
            val target = place + enc("$name · ${st.translation}.epub")
            if (!there(target, auth)) {
                folders()
                put(
                    target,
                    auth,
                    Epub.build(
                        "$idStr.${st.translation}",
                        "${talk.title} · ${st.translation}",
                        author,
                        st.translation,
                        source,
                        Transcripts.asText(lines),
                    ),
                )
            }
            app.store.updateTalk(st.id) { it.copy(sent = wanted(it)) }
        }
    }
}
