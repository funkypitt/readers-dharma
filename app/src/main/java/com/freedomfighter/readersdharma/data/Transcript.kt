package com.freedomfighter.readersdharma.data

import android.content.Context
import com.freedomfighter.readers.speech.whisper.Paragraphs
import com.freedomfighter.readers.speech.whisper.Segment
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Line(val startMs: Long, val endMs: Long, val text: String, val newVoice: Boolean = false)

object Transcripts {
    private fun dir(ctx: Context) = File(ctx.filesDir, "transcripts").apply { mkdirs() }

    fun file(ctx: Context, id: String) = File(dir(ctx), "$id.json")
    fun translationFile(ctx: Context, id: String, language: String) = File(dir(ctx), "$id.$language.json")
    fun pointsFile(ctx: Context, id: String) = File(dir(ctx), "$id.points.txt")

    fun has(ctx: Context, id: String) = file(ctx, id).isFile
    fun hasTranslation(ctx: Context, id: String, language: String) = translationFile(ctx, id, language).isFile
    fun hasPoints(ctx: Context, id: String) = pointsFile(ctx, id).isFile

    fun save(ctx: Context, id: String, language: String, lines: List<Line>) =
        write(file(ctx, id), language, lines)

    fun saveTranslation(ctx: Context, id: String, language: String, lines: List<Line>) =
        write(translationFile(ctx, id, language), language, lines)

    fun savePoints(ctx: Context, id: String, pointsText: String) =
        runCatching { pointsFile(ctx, id).writeText(pointsText.trim()) }

    fun load(ctx: Context, id: String): Pair<String, List<Line>>? = read(file(ctx, id))

    fun loadTranslation(ctx: Context, id: String, language: String): List<Line>? =
        read(translationFile(ctx, id, language))?.second

    fun loadPoints(ctx: Context, id: String): String? =
        pointsFile(ctx, id).takeIf { it.isFile }?.let { runCatching { it.readText().trim() }.getOrNull() }

    fun forget(ctx: Context, id: String) {
        dir(ctx).listFiles { f -> f.name.startsWith("$id.") || f.name == "$id.json" }?.forEach { it.delete() }
    }

    fun starts(lines: List<Line>): BooleanArray =
        Paragraphs.starts(lines.map { Segment(it.startMs, it.endMs, it.text, it.newVoice) })

    fun asText(lines: List<Line>): String {
        val kept = lines.filter { it.text.isNotBlank() }
        val starts = starts(kept)
        val out = StringBuilder()
        kept.forEachIndexed { i, line ->
            if (out.isEmpty()) out.append(line.text.trim())
            else if (starts[i]) out.append("\n\n").append(line.text.trim())
            else out.append(' ').append(line.text.trim())
        }
        return out.toString()
    }

    fun fromSegments(segments: List<Segment>): List<Line> =
        segments.map { Line(it.startMs, it.endMs, it.text.trim(), it.newVoice) }.filter { it.text.isNotEmpty() }

    private fun write(target: File, language: String, lines: List<Line>) {
        val root = JSONObject()
        root.put("language", language)
        val starts = starts(lines)
        root.put("lines", JSONArray().apply {
            lines.forEachIndexed { i, it ->
                put(JSONObject().apply {
                    put("a", it.startMs)
                    put("b", it.endMs)
                    put("t", it.text)
                    if (starts[i]) put("p", 1)
                    if (it.newVoice) put("v", 1)
                })
            }
        })
        runCatching { target.writeText(root.toString()) }
    }

    private fun read(source: File): Pair<String, List<Line>>? = runCatching {
        val root = JSONObject(source.readText())
        val arr = root.getJSONArray("lines")
        val lines = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Line(o.optLong("a"), o.optLong("b"), o.optString("t"), o.optInt("v") == 1)
        }
        root.optString("language") to lines
    }.getOrNull()
}
