package com.freedomfighter.readersdharma.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder

object Backup {
    fun export(settings: Map<String, Any>, store: UserStore): String {
        val root = JSONObject()
        root.put("format", "readers-dharma-backup")
        root.put("version", 1)
        root.put("settings", JSONObject().apply {
            settings.forEach { (k, v) -> put(k, v) }
        })
        root.put("user", store.toJson(includeLocalPaths = false))
        return root.toString(2)
    }

    data class Restored(val settings: Map<String, Any?>, val user: JSONObject)

    fun parse(text: String): Restored? = runCatching {
        val root = JSONObject(text)
        if (root.optString("format") != "readers-dharma-backup" && !root.has("user")) return null
        val sObj = root.optJSONObject("settings") ?: JSONObject()
        val sMap = HashMap<String, Any?>()
        sObj.keys().forEach { k -> sMap[k] = sObj.opt(k) }
        val userObj = root.optJSONObject("user") ?: root
        Restored(sMap, userObj)
    }.getOrNull()
}

/**
 * Lightweight, privacy-safe share payload for sending a single Collection or one's Favourites
 * to another Reader's Dharma user — either as a `readers-dharma-….json` file (saved locally then
 * shared, per Reader's apps convention) or as a human-readable message containing a compact
 * `https://dharmaseed.org/?rd_talks=…` link. Contains zero personal notes, positions, or paths.
 */
data class SharedSelection(
    val kind: String, // "collection" or "favourites"
    val name: String,
    val talkIds: List<Int>,
) {
    val isFavourites: Boolean get() = kind == KIND_FAVOURITES

    companion object {
        const val FORMAT = "readers-dharma-selection"
        const val KIND_COLLECTION = "collection"
        const val KIND_FAVOURITES = "favourites"

        fun fileName(kind: String, name: String): String {
            if (kind == KIND_FAVOURITES) return "readers-dharma-favourites.json"
            val slug = QueryParser.foldAscii(name)
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "-")
                .trim('-')
                .take(48)
                .ifBlank { "selection" }
            return "readers-dharma-collection-$slug.json"
        }

        fun exportJson(kind: String, name: String, talks: List<Talk>): String {
            val cleanIds = talks.map { it.id }.filter { it > 0 }.distinct()
            val root = JSONObject()
            root.put("format", FORMAT)
            root.put("version", 1)
            root.put("kind", kind)
            root.put("name", name.trim())
            root.put("talkIds", JSONArray().apply { cleanIds.forEach { put(it) } })
            root.put("talks", JSONArray().apply {
                talks.distinctBy { it.id }.forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id)
                        if (t.title.isNotBlank()) put("title", t.title)
                        if (t.teacherName.isNotBlank()) put("teacher", t.teacherName)
                        if (t.recDate.isNotBlank()) put("date", t.recDate)
                        put("url", "https://dharmaseed.org/talks/${t.id}/")
                    })
                }
            })
            return root.toString(2)
        }

        fun shareLink(kind: String, name: String, talkIds: List<Int>): String {
            val cleanIds = talkIds.filter { it > 0 }.distinct()
            val encKind = URLEncoder.encode(kind, "UTF-8")
            val encName = URLEncoder.encode(name.trim(), "UTF-8")
            return "https://dharmaseed.org/?rd_kind=$encKind&rd_name=$encName&rd_talks=${cleanIds.joinToString(",")}"
        }

        fun exportMessage(headerLine: String, importLinePrefix: String, kind: String, name: String, talks: List<Talk>): String {
            val unique = talks.distinctBy { it.id }
            val sb = StringBuilder()
            sb.appendLine(headerLine)
            sb.appendLine()
            val shown = unique.take(40)
            for (t in shown) {
                val label = listOf(t.teacherName, t.title).filter { it.isNotBlank() }.joinToString(" — ")
                sb.appendLine("• $label")
                sb.appendLine("  https://dharmaseed.org/talks/${t.id}/")
            }
            if (unique.size > shown.size) {
                sb.appendLine("• … (+${unique.size - shown.size})")
            }
            sb.appendLine()
            sb.append(importLinePrefix)
            sb.append(' ')
            sb.append(shareLink(kind, name, unique.map { it.id }))
            return sb.toString()
        }

        fun parseAny(raw: String): SharedSelection? {
            val text = raw.trim()
            if (text.isEmpty()) return null

            // 1. JSON selection file (or JSON pasted as text)
            if (text.startsWith("{")) {
                val parsedJson = runCatching {
                    val root = JSONObject(text)
                    when {
                        root.optString("format") == FORMAT || (root.has("talkIds") && root.has("name")) -> {
                            val ids = ArrayList<Int>()
                            val arr = root.optJSONArray("talkIds") ?: JSONArray()
                            for (i in 0 until arr.length()) {
                                val id = arr.optInt(i, 0)
                                if (id > 0) ids += id
                            }
                            if (ids.isEmpty()) {
                                val tArr = root.optJSONArray("talks") ?: JSONArray()
                                for (i in 0 until tArr.length()) {
                                    val id = tArr.optJSONObject(i)?.optInt("id", 0) ?: 0
                                    if (id > 0) ids += id
                                }
                            }
                            val kind = root.optString("kind", KIND_COLLECTION)
                                .takeIf { it == KIND_FAVOURITES || it == KIND_COLLECTION } ?: KIND_COLLECTION
                            val name = root.optString("name", "").trim()
                            if (ids.isNotEmpty()) SharedSelection(kind, name, ids.distinct()) else null
                        }
                        else -> null
                    }
                }.getOrNull()
                if (parsedJson != null) return parsedJson
            }

            // 2. Compact rd_talks=... link inside a URL or multi-line message
            val rdTalksMatch = Regex("""[?&]rd_talks=([0-9,%C2%A0,\s]+)""", RegexOption.IGNORE_CASE).find(text)
            if (rdTalksMatch != null) {
                val ids = rdTalksMatch.groupValues[1]
                    .split(',', ' ')
                    .mapNotNull { it.trim().toIntOrNull()?.takeIf { n -> n > 0 } }
                    .distinct()
                if (ids.isNotEmpty()) {
                    val kind = Regex("""[?&]rd_kind=([^&\s#]+)""", RegexOption.IGNORE_CASE)
                        .find(text)?.groupValues?.get(1)
                        ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                        ?.takeIf { it == KIND_FAVOURITES || it == KIND_COLLECTION }
                        ?: KIND_COLLECTION
                    val name = Regex("""[?&]rd_name=([^&\s#]+)""", RegexOption.IGNORE_CASE)
                        .find(text)?.groupValues?.get(1)
                        ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                        ?.trim()
                        .orEmpty()
                    return SharedSelection(kind, name, ids)
                }
            }

            // 3. Any pasted list containing 2 or more dharmaseed.org/talks/<id> links
            val multiLinks = Regex("""dharmaseed\.org/talks/(?:player/)?(\d+)""", RegexOption.IGNORE_CASE)
                .findAll(text)
                .mapNotNull { it.groupValues[1].toIntOrNull()?.takeIf { n -> n > 0 } }
                .distinct()
                .toList()
            if (multiLinks.size >= 2) {
                val titleGuess = Regex("""«\s*([^»\n]{1,70})\s*»""").find(text)?.groupValues?.get(1)?.trim().orEmpty()
                return SharedSelection(KIND_COLLECTION, titleGuess, multiLinks)
            }

            return null
        }
    }
}
