package com.freedomfighter.readersdharma.transcribe

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.freedomfighter.readers.speech.audio.Decode16k
import com.freedomfighter.readers.speech.whisper.Language
import com.freedomfighter.readers.speech.whisper.Models
import com.freedomfighter.readers.speech.whisper.Prompts
import com.freedomfighter.readers.speech.whisper.Segment
import com.freedomfighter.readers.speech.whisper.Vad
import com.freedomfighter.readers.speech.whisper.Voices
import com.freedomfighter.readers.speech.whisper.WhisperSession
import com.freedomfighter.readersdharma.App
import com.freedomfighter.readersdharma.CannotCreate
import com.freedomfighter.readersdharma.R
import com.freedomfighter.readersdharma.Shown
import com.freedomfighter.readersdharma.data.Line
import com.freedomfighter.readersdharma.data.Talk
import com.freedomfighter.readersdharma.data.TalkState
import com.freedomfighter.readersdharma.data.Transcripts
import com.freedomfighter.readersdharma.net.Net

class LanguageDoubt(val heard: String, val chosen: String) : Exception("language heard $heard, chosen $chosen")

object Transcriber {
    private const val CHUNK_SECONDS = 300
    const val FOLDER = "Transcriptions"

    fun source(state: TalkState): Uri? =
        state.localPath.takeIf { it.isNotBlank() && state.downloaded }?.let { Uri.parse("file://$it") }

    fun run(
        ctx: Context,
        talk: Talk,
        state: TalkState,
        language: String?,
        modelKey: String,
        check: Boolean,
        onProgress: (String, Int) -> Unit,
        cancelled: () -> Boolean,
    ): Pair<String, List<Line>>? {
        val model = Models.byKey(modelKey)
        if (!Models.isDownloaded(ctx, model)) {
            val s = (ctx.applicationContext as? App)?.prefs?.settings?.value
            if (s?.offlineOnly == true) throw Shown(ctx.getString(R.string.offline_only_mode))
            if (s?.wifiOnly == true && !Net.unmetered(ctx)) throw Shown(ctx.getString(R.string.wifi_only_waiting))
            onProgress("model", 0)
            Models.download(ctx, model, onProgress = { onProgress("model", it) }, cancelled = cancelled)
        }
        if (cancelled()) return null
        val uri = source(state) ?: throw Shown(ctx.getString(R.string.transcribe_needs_file))
        val handle = Models.open(ctx, model) ?: throw Shown(ctx.getString(R.string.model_not_here))
        val totalMs = durationMs(ctx, uri).takeIf { it > 0 } ?: state.durationMs.takeIf { it > 0 } ?: talk.durationMs.coerceAtLeast(1)
        val segments = ArrayList<Segment>()
        var spoken = language
        var aborted = false

        handle.use {
            WhisperSession(handle.path, Vad.modelPath(ctx), Voices.load(ctx)).use { session ->
                if (language == null || check) {
                    onProgress("language", 0)
                    val heard = runCatching {
                        Language.detect(session, totalMs * 16, Passages(ctx, uri)::read, cancelled) { onProgress("language", it) }
                    }.onFailure { android.util.Log.w("ReadersDharma", "language not found", it) }.getOrNull()
                    if (cancelled()) return null
                    if (language == null) spoken = heard?.language
                    else Language.suggest(language, heard)?.let { throw LanguageDoubt(it, language) }
                }
                onProgress("transcribe", 0)
                val told = spoken
                Decode16k.chunks(ctx, uri, CHUNK_SECONDS) { pcm, startMs ->
                    if (cancelled()) {
                        aborted = true
                        return@chunks false
                    }
                    val chunkMs = pcm.size / 16L
                    val prompt =
                        if (segments.isEmpty()) Prompts.style(told)
                        else Prompts.forPiece(told, segments.takeLast(12).joinToString(" ") { it.text })
                    val segs = session.run(
                        pcm,
                        told,
                        prompt,
                        cancelled,
                    ) { p ->
                        onProgress("transcribe", (((startMs + chunkMs * p / 100.0) / totalMs) * 100).toInt().coerceIn(0, 99))
                    }
                    if (segs == null) {
                        aborted = true
                        return@chunks false
                    }
                    if (spoken.isNullOrBlank()) spoken = runCatching { session.language() }.getOrNull()?.ifBlank { null }
                    segs.forEach { segments += it.copy(startMs = it.startMs + startMs, endMs = it.endMs + startMs) }
                    true
                }
            }
        }
        if (aborted || cancelled()) return null
        return spoken.orEmpty() to Transcripts.fromSegments(segments)
    }

    fun durationMs(ctx: Context, uri: Uri): Long = runCatching {
        MediaMetadataRetriever().use {
            it.setDataSource(ctx, uri)
            it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
        }
    }.getOrDefault(0L)

    fun renderTxt(ctx: Context, talk: Talk, body: String, points: String?): String = buildString {
        if (!points.isNullOrBlank()) {
            append(ctx.getString(R.string.points_heading).uppercase())
            append("\n\n")
            append(points.trim())
            append("\n\n\n")
        }
        append(body.trim())
    }

    fun exportMediaStore(ctx: Context, talk: Talk, existingUri: String, text: String): Uri {
        val cr = ctx.contentResolver
        val bytes = text.toByteArray(Charsets.UTF_8)
        existingUri.takeIf { it.isNotBlank() }?.let { existing ->
            val u = Uri.parse(existing)
            if (runCatching { cr.openOutputStream(u, "wt")!!.use { it.write(bytes) } }.isSuccess) return u
        }
        val base = listOf(talk.teacherName, talk.title).filter { it.isNotBlank() }.joinToString(" — ")
        val name = base.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), " ").trim().ifBlank { "transcript" }.take(110) + ".txt"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOCUMENTS + "/" + FOLDER)
        }
        val uri = cr.insert(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: throw CannotCreate(name)
        cr.openOutputStream(uri)!!.use { it.write(bytes) }
        return uri
    }
}
