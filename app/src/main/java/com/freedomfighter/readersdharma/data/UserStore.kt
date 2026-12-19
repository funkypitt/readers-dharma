package com.freedomfighter.readersdharma.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * The listener's personal data — stars, listening positions, personal notes, collections,
 * followed teachers, saved keywords, downloaded files and transcripts — kept separately from
 * `dharmaseed.db` so catalogue refreshes or app updates never touch a single personal mark.
 */
class UserStore(private val context: Context) {
    private val stateFile = File(context.filesDir, "user_state.json")

    private val _states = MutableStateFlow<Map<Int, TalkState>>(emptyMap())
    val states: StateFlow<Map<Int, TalkState>> = _states

    private val _collections = MutableStateFlow<List<TalkCollection>>(emptyList())
    val collections: StateFlow<List<TalkCollection>> = _collections

    private val _followedTeachers = MutableStateFlow<Set<Int>>(emptySet())
    val followedTeachers: StateFlow<Set<Int>> = _followedTeachers

    private val _savedKeywords = MutableStateFlow<List<SavedKeyword>>(emptyList())
    val savedKeywords: StateFlow<List<SavedKeyword>> = _savedKeywords

    init {
        load()
    }

    fun audioDir(): File = File(context.filesDir, "audio").apply { mkdirs() }

    fun stateOf(talkId: Int): TalkState = _states.value[talkId] ?: TalkState(id = talkId)

    @Synchronized
    fun updateTalk(talkId: Int, transform: (TalkState) -> TalkState) {
        val current = _states.value[talkId] ?: TalkState(id = talkId)
        val next = transform(current)
        val map = HashMap(_states.value)
        if (isDefault(next)) map.remove(talkId) else map[talkId] = next
        _states.value = map
        save()
    }

    private fun isDefault(s: TalkState): Boolean =
        !s.starred &&
            s.state == PlayState.NEW &&
            s.positionMs == 0L &&
            s.lastPlayed == 0L &&
            s.localPath.isBlank() &&
            s.note.isBlank() &&
            !s.transcript &&
            s.translation.isBlank() &&
            !s.hasPoints &&
            s.readerCharOffset == 0 &&
            s.sent.isBlank()

    fun lastPlayedId(): Int? =
        _states.value.values.filter { it.lastPlayed > 0L }.maxByOrNull { it.lastPlayed }?.id

    fun inProgressIds(): List<Int> =
        _states.value.values
            .filter { it.state == PlayState.STARTED && it.positionMs > 15_000L }
            .sortedByDescending { it.lastPlayed }
            .map { it.id }

    fun favouriteIds(): List<Int> =
        _states.value.values
            .filter { it.starred }
            .sortedByDescending { maxOf(it.lastPlayed, it.noteUpdated, it.id.toLong()) }
            .map { it.id }

    fun downloadedIds(): List<Int> =
        _states.value.values
            .filter { it.downloaded }
            .sortedByDescending { maxOf(it.lastPlayed, it.id.toLong()) }
            .map { it.id }

    fun totalDownloadedBytes(): Long =
        _states.value.values
            .filter { it.downloaded }
            .sumOf { s -> s.bytes.takeIf { it > 0L } ?: runCatching { File(s.localPath).length() }.getOrDefault(0L) }

    fun transcribedIds(): List<Int> =
        _states.value.values
            .filter { it.transcript }
            .sortedByDescending { maxOf(it.lastPlayed, it.id.toLong()) }
            .map { it.id }

    fun notedIds(): List<Int> =
        _states.value.values
            .filter { it.note.isNotBlank() }
            .sortedByDescending { it.noteUpdated }
            .map { it.id }

    fun noteMatchIds(rawQuery: String): Set<Int> {
        val needle = QueryParser.foldAscii(rawQuery).trim()
        if (needle.length < 2) return emptySet()
        return _states.value.values
            .filter { it.note.isNotBlank() && QueryParser.foldAscii(it.note).contains(needle) }
            .map { it.id }
            .toSet()
    }

    @Synchronized
    fun deleteAudioFile(talkId: Int) {
        val cur = _states.value[talkId] ?: return
        if (cur.localPath.isNotBlank()) {
            runCatching { File(cur.localPath).delete() }
        }
        updateTalk(talkId) { it.copy(localPath = "", bytes = 0L) }
    }

    // ---- Collections ----

    fun collectionsContaining(talkId: Int): List<TalkCollection> =
        _collections.value.filter { talkId in it.talkIds }

    fun isInAnyCollection(talkId: Int): Boolean =
        _collections.value.any { talkId in it.talkIds }

    @Synchronized
    fun createCollection(name: String, initialTalkId: Int? = null): TalkCollection {
        val clean = name.trim()
        val existing = _collections.value.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        if (existing != null) {
            if (initialTalkId != null && initialTalkId !in existing.talkIds) {
                toggleInCollection(existing.id, initialTalkId)
            }
            return existing
        }
        val created = TalkCollection(
            id = UUID.randomUUID().toString().take(12),
            name = clean,
            talkIds = if (initialTalkId != null) listOf(initialTalkId) else emptyList(),
        )
        _collections.value = _collections.value + created
        save()
        return created
    }

    @Synchronized
    fun renameCollection(collectionId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        _collections.value = _collections.value.map {
            if (it.id == collectionId) it.copy(name = clean) else it
        }
        save()
    }

    @Synchronized
    fun deleteCollection(collectionId: String) {
        _collections.value = _collections.value.filterNot { it.id == collectionId }
        save()
    }

    @Synchronized
    fun toggleInCollection(collectionId: String, talkId: Int) {
        _collections.value = _collections.value.map { col ->
            if (col.id != collectionId) col
            else if (talkId in col.talkIds) col.copy(talkIds = col.talkIds - talkId)
            else col.copy(talkIds = listOf(talkId) + col.talkIds)
        }
        save()
    }

    /**
     * Imports an ordered list of [talkIds] into a collection named [name] (creating it or merging
     * missing talks at the end of an existing collection with the same name) and returns it.
     */
    @Synchronized
    fun importCollection(name: String, talkIds: List<Int>): TalkCollection {
        val cleanName = name.trim().ifEmpty { "Collection" }
        val cleanIds = talkIds.filter { it > 0 }.distinct()
        val existing = _collections.value.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
        if (existing != null) {
            val merged = (existing.talkIds + cleanIds).distinct()
            val updated = existing.copy(talkIds = merged)
            _collections.value = _collections.value.map { if (it.id == existing.id) updated else it }
            save()
            return updated
        }
        val created = TalkCollection(
            id = UUID.randomUUID().toString().take(12),
            name = cleanName,
            talkIds = cleanIds,
        )
        _collections.value = listOf(created) + _collections.value
        save()
        return created
    }

    /** Stars all [talkIds] into the listener's own Favourites, returning how many were newly added. */
    @Synchronized
    fun importFavourites(talkIds: List<Int>): Int {
        val cleanIds = talkIds.filter { it > 0 }.distinct()
        if (cleanIds.isEmpty()) return 0
        val map = HashMap(_states.value)
        var added = 0
        for (id in cleanIds) {
            val cur = map[id] ?: TalkState(id = id)
            if (!cur.starred) {
                map[id] = cur.copy(starred = true)
                added++
            }
        }
        if (added > 0) {
            _states.value = map
            save()
        }
        return added
    }

    // ---- Followed teachers ----

    @Synchronized
    fun toggleFollowTeacher(teacherId: Int) {
        val cur = _followedTeachers.value
        _followedTeachers.value = if (teacherId in cur) cur - teacherId else cur + teacherId
        save()
    }

    // ---- Saved keywords ----

    @Synchronized
    fun saveKeyword(query: String, label: String = query) {
        val q = query.trim()
        if (q.isEmpty()) return
        if (_savedKeywords.value.any { it.query.equals(q, ignoreCase = true) }) return
        _savedKeywords.value = listOf(SavedKeyword(q, label.trim().ifEmpty { q })) + _savedKeywords.value
        save()
    }

    @Synchronized
    fun removeKeyword(query: String) {
        _savedKeywords.value = _savedKeywords.value.filterNot { it.query.equals(query.trim(), ignoreCase = true) }
        save()
    }

    /** Last language whisper heard among talks of this teacher, for the transcribe sheet shortcut. */
    fun lastLanguageForTeacher(catalog: CatalogDb, teacherId: Int): String? {
        if (teacherId <= 0) return null
        val transcribed = _states.value.values.filter { it.transcript && it.transcriptLanguage.isNotBlank() }
        if (transcribed.isEmpty()) return null
        val map = catalog.talksByIds(transcribed.map { it.id })
        return transcribed
            .filter { map[it.id]?.teacherId == teacherId }
            .maxByOrNull { it.lastPlayed }
            ?.transcriptLanguage
    }

    // ---- Persistence & Backup Merge ----

    @Synchronized
    private fun load() {
        if (!stateFile.isFile) return
        val root = runCatching { JSONObject(stateFile.readText()) }.getOrNull() ?: return

        val map = HashMap<Int, TalkState>()
        val statesArr = root.optJSONArray("states") ?: JSONArray()
        for (i in 0 until statesArr.length()) {
            val o = statesArr.optJSONObject(i) ?: continue
            val id = o.optInt("id", 0)
            if (id <= 0) continue
            val path = o.optString("localPath", "")
            val realPath = if (path.isNotBlank() && File(path).isFile) path else ""
            val idStr = id.toString()
            val hasT = o.optBoolean("transcript", false) && Transcripts.has(context, idStr)
            val trans = o.optString("translation", "").let {
                if (it.isNotBlank() && Transcripts.hasTranslation(context, idStr, it)) it else ""
            }
            val hasP = o.optBoolean("hasPoints", false) && Transcripts.hasPoints(context, idStr)
            val st = TalkState(
                id = id,
                starred = o.optBoolean("starred", false),
                state = runCatching { PlayState.valueOf(o.optString("state", "NEW")) }.getOrDefault(PlayState.NEW),
                positionMs = o.optLong("positionMs", 0L),
                durationMs = o.optLong("durationMs", 0L),
                lastPlayed = o.optLong("lastPlayed", 0L),
                localPath = realPath,
                bytes = if (realPath.isNotBlank()) File(realPath).length() else 0L,
                note = o.optString("note", ""),
                noteUpdated = o.optLong("noteUpdated", 0L),
                transcript = hasT,
                transcriptLanguage = o.optString("transcriptLanguage", ""),
                translation = trans,
                hasPoints = hasP,
                transcriptUri = o.optString("transcriptUri", ""),
                readerCharOffset = o.optInt("readerCharOffset", 0),
                sent = o.optString("sent", ""),
            )
            if (!isDefault(st)) map[id] = st
        }
        _states.value = map

        val cols = ArrayList<TalkCollection>()
        val colsArr = root.optJSONArray("collections") ?: JSONArray()
        for (i in 0 until colsArr.length()) {
            val o = colsArr.optJSONObject(i) ?: continue
            val name = o.optString("name", "").trim()
            if (name.isEmpty()) continue
            val ids = ArrayList<Int>()
            val arr = o.optJSONArray("talkIds") ?: JSONArray()
            for (k in 0 until arr.length()) {
                val tid = arr.optInt(k, 0)
                if (tid > 0) ids += tid
            }
            cols += TalkCollection(
                id = o.optString("id", UUID.randomUUID().toString().take(12)),
                name = name,
                talkIds = ids.distinct(),
                createdAt = o.optLong("createdAt", 0L),
            )
        }
        _collections.value = cols

        val followed = HashSet<Int>()
        val folArr = root.optJSONArray("followedTeachers") ?: JSONArray()
        for (i in 0 until folArr.length()) {
            val tid = folArr.optInt(i, 0)
            if (tid > 0) followed += tid
        }
        _followedTeachers.value = followed

        val kws = ArrayList<SavedKeyword>()
        val kwArr = root.optJSONArray("savedKeywords") ?: JSONArray()
        for (i in 0 until kwArr.length()) {
            val o = kwArr.optJSONObject(i) ?: continue
            val q = o.optString("query", "").trim()
            if (q.isNotEmpty()) {
                kws += SavedKeyword(q, o.optString("label", q).ifBlank { q }, o.optLong("createdAt", 0L))
            }
        }
        _savedKeywords.value = kws
    }

    @Synchronized
    private fun save() {
        val root = toJson(includeLocalPaths = true)
        val tmp = File(stateFile.parentFile, "user_state.json.tmp")
        runCatching {
            tmp.writeText(root.toString())
            if (!tmp.renameTo(stateFile)) {
                stateFile.delete()
                tmp.renameTo(stateFile)
            }
        }
    }

    fun toJson(includeLocalPaths: Boolean): JSONObject {
        val root = JSONObject()
        root.put("version", 1)
        root.put("states", JSONArray().apply {
            _states.value.values.sortedBy { it.id }.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id)
                    if (s.starred) put("starred", true)
                    if (s.state != PlayState.NEW) put("state", s.state.name)
                    if (s.positionMs > 0) put("positionMs", s.positionMs)
                    if (s.durationMs > 0) put("durationMs", s.durationMs)
                    if (s.lastPlayed > 0) put("lastPlayed", s.lastPlayed)
                    if (s.note.isNotBlank()) {
                        put("note", s.note)
                        put("noteUpdated", s.noteUpdated)
                    }
                    if (s.readerCharOffset > 0) put("readerCharOffset", s.readerCharOffset)
                    if (includeLocalPaths) {
                        if (s.localPath.isNotBlank()) put("localPath", s.localPath)
                        if (s.bytes > 0) put("bytes", s.bytes)
                        if (s.transcript) put("transcript", true)
                        if (s.transcriptLanguage.isNotBlank()) put("transcriptLanguage", s.transcriptLanguage)
                        if (s.translation.isNotBlank()) put("translation", s.translation)
                        if (s.hasPoints) put("hasPoints", true)
                        if (s.transcriptUri.isNotBlank()) put("transcriptUri", s.transcriptUri)
                        if (s.sent.isNotBlank()) put("sent", s.sent)
                    }
                })
            }
        })
        root.put("collections", JSONArray().apply {
            _collections.value.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("createdAt", c.createdAt)
                    put("talkIds", JSONArray().apply { c.talkIds.forEach { put(it) } })
                })
            }
        })
        root.put("followedTeachers", JSONArray().apply { _followedTeachers.value.sorted().forEach { put(it) } })
        root.put("savedKeywords", JSONArray().apply {
            _savedKeywords.value.forEach { k ->
                put(JSONObject().apply {
                    put("query", k.query)
                    put("label", k.label)
                    put("createdAt", k.createdAt)
                })
            }
        })
        return root
    }

    @Synchronized
    fun mergeFromBackup(userJson: JSONObject) {
        val map = HashMap(_states.value)
        val statesArr = userJson.optJSONArray("states") ?: JSONArray()
        for (i in 0 until statesArr.length()) {
            val o = statesArr.optJSONObject(i) ?: continue
            val id = o.optInt("id", 0)
            if (id <= 0) continue
            val cur = map[id] ?: TalkState(id = id)
            val incPlayed = o.optLong("lastPlayed", 0L)
            val incNoteUpd = o.optLong("noteUpdated", 0L)
            val incNote = o.optString("note", "")
            val incState = runCatching { PlayState.valueOf(o.optString("state", "NEW")) }.getOrDefault(PlayState.NEW)

            val merged = cur.copy(
                starred = cur.starred || o.optBoolean("starred", false),
                positionMs = if (incPlayed >= cur.lastPlayed) o.optLong("positionMs", cur.positionMs) else cur.positionMs,
                state = if (incPlayed >= cur.lastPlayed && incState != PlayState.NEW) incState else cur.state,
                lastPlayed = maxOf(cur.lastPlayed, incPlayed),
                note = if (incNote.isNotBlank() && incNoteUpd >= cur.noteUpdated) incNote else cur.note,
                noteUpdated = maxOf(cur.noteUpdated, incNoteUpd),
                readerCharOffset = maxOf(cur.readerCharOffset, o.optInt("readerCharOffset", 0)),
            )
            if (!isDefault(merged)) map[id] = merged
        }
        _states.value = map

        val curCols = _collections.value.associateBy { it.name.lowercase() }.toMutableMap()
        val colsArr = userJson.optJSONArray("collections") ?: JSONArray()
        for (i in 0 until colsArr.length()) {
            val o = colsArr.optJSONObject(i) ?: continue
            val name = o.optString("name", "").trim()
            if (name.isEmpty()) continue
            val ids = ArrayList<Int>()
            val arr = o.optJSONArray("talkIds") ?: JSONArray()
            for (k in 0 until arr.length()) {
                val tid = arr.optInt(k, 0)
                if (tid > 0) ids += tid
            }
            val key = name.lowercase()
            val existing = curCols[key]
            curCols[key] = if (existing != null) {
                existing.copy(talkIds = (existing.talkIds + ids).distinct())
            } else {
                TalkCollection(
                    id = o.optString("id", UUID.randomUUID().toString().take(12)),
                    name = name,
                    talkIds = ids.distinct(),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                )
            }
        }
        _collections.value = curCols.values.toList()

        val fol = _followedTeachers.value.toMutableSet()
        val folArr = userJson.optJSONArray("followedTeachers") ?: JSONArray()
        for (i in 0 until folArr.length()) {
            val tid = folArr.optInt(i, 0)
            if (tid > 0) fol += tid
        }
        _followedTeachers.value = fol

        val curKws = _savedKeywords.value.toMutableList()
        val kwArr = userJson.optJSONArray("savedKeywords") ?: JSONArray()
        for (i in 0 until kwArr.length()) {
            val o = kwArr.optJSONObject(i) ?: continue
            val q = o.optString("query", "").trim()
            if (q.isNotEmpty() && curKws.none { it.query.equals(q, ignoreCase = true) }) {
                curKws += SavedKeyword(q, o.optString("label", q).ifBlank { q }, o.optLong("createdAt", 0L))
            }
        }
        _savedKeywords.value = curKws
        save()
    }
}
