package com.freedomfighter.readersdharma.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.FileOutputStream
import java.util.zip.GZIPInputStream

/**
 * The offline Dharma Seed catalogue (talks, teachers, retreats, venues + FTS4 index).
 *
 * Pre-seeded from `assets/dharmaseed.db.pack` on first open with zero network requests, and
 * updated incrementally only when the user asks for it via [com.freedomfighter.readersdharma.net.CatalogSyncService].
 */
class CatalogDb(private val context: Context) {
    private val dbFile: File = context.getDatabasePath(DB_NAME)
    private var database: SQLiteDatabase? = null

    private val _version = MutableStateFlow(0)
    /** Increments whenever an incremental sync mutates the catalogue, so Compose screens re-query. */
    val version: StateFlow<Int> = _version

    @Synchronized
    fun db(): SQLiteDatabase {
        database?.takeIf { it.isOpen }?.let { return it }
        ensureSeeded()
        val opened = SQLiteDatabase.openDatabase(
            dbFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        )
        database = opened
        return opened
    }

    @Synchronized
    private fun ensureSeeded() {
        if (dbFile.isFile && dbFile.length() > 1_000_000L) return
        dbFile.parentFile?.mkdirs()
        val tmp = File(dbFile.parentFile, "$DB_NAME.tmp")
        if (tmp.exists()) tmp.delete()
        GZIPInputStream(context.assets.open(ASSET_GZ)).use { input ->
            FileOutputStream(tmp).use { out ->
                val buf = ByteArray(128 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                }
                out.fd.sync()
            }
        }
        if (dbFile.exists()) dbFile.delete()
        if (!tmp.renameTo(dbFile)) {
            tmp.copyTo(dbFile, overwrite = true)
            tmp.delete()
        }
    }

    fun notifyUpdated() {
        _version.value = _version.value + 1
    }

    fun getMeta(key: String): String {
        db().rawQuery("SELECT value FROM meta WHERE key = ?", arrayOf(key)).use { c ->
            return if (c.moveToFirst()) c.getString(0) else ""
        }
    }

    fun setMeta(key: String, value: String) {
        val cv = ContentValues().apply {
            put("key", key)
            put("value", value)
        }
        db().insertWithOnConflict("meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun stats(): CatalogStats {
        val d = db()
        fun count(table: String): Int =
            d.rawQuery("SELECT COUNT(*) FROM $table", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        return CatalogStats(
            talks = count("talks"),
            teachers = count("teachers"),
            retreats = count("retreats"),
            venues = count("venues"),
            editionTalks = getMeta("edition_talks"),
            lastSyncMs = getMeta("last_sync_ms").toLongOrNull() ?: 0L,
        )
    }

    fun talk(id: Int): Talk? {
        db().rawQuery("SELECT $TALK_COLS FROM talks WHERE id = ?", arrayOf(id.toString())).use { c ->
            return if (c.moveToFirst()) readTalk(c) else null
        }
    }

    fun talksByIds(ids: Collection<Int>): Map<Int, Talk> {
        if (ids.isEmpty()) return emptyMap()
        val out = HashMap<Int, Talk>(ids.size)
        val d = db()
        for (chunk in ids.distinct().chunked(400)) {
            val placeholders = chunk.joinToString(",") { "?" }
            val args = chunk.map { it.toString() }.toTypedArray()
            d.rawQuery("SELECT $TALK_COLS FROM talks WHERE id IN ($placeholders)", args).use { c ->
                while (c.moveToNext()) {
                    val t = readTalk(c)
                    out[t.id] = t
                }
            }
        }
        return out
    }

    fun latestTalks(
        langFilter: Int = 0,
        typeFilter: String = "",
        hideShort: Boolean = false,
        limit: Int = 250,
    ): List<Talk> {
        val where = ArrayList<String>()
        val args = ArrayList<String>()
        appendFilters(where, args, langFilter, typeFilter, hideShort)
        val whereSql = if (where.isEmpty()) "" else "WHERE " + where.joinToString(" AND ")
        val sql = "SELECT $TALK_COLS FROM talks $whereSql ORDER BY rec_sec DESC, id DESC LIMIT $limit"
        return queryTalks(sql, args.toTypedArray())
    }

    fun searchTalks(
        rawQuery: String,
        langFilter: Int = 0,
        typeFilter: String = "",
        sort: SearchSort = SearchSort.RECENT,
        hideShort: Boolean = false,
        noteMatchIds: Set<Int> = emptySet(),
        limit: Int = 300,
    ): List<Talk> {
        val clauses = QueryParser.toFtsClauses(rawQuery)
        if (clauses.isEmpty() && noteMatchIds.isEmpty()) return emptyList()

        val where = ArrayList<String>()
        val args = ArrayList<String>()

        if (clauses.isNotEmpty()) {
            val ftsSubquery = clauses.joinToString(" INTERSECT ") {
                "SELECT docid FROM talks_fts WHERE talks_fts MATCH ?"
            }
            args.addAll(clauses)
            if (noteMatchIds.isNotEmpty()) {
                val noteList = noteMatchIds.take(200).joinToString(",")
                where += "(id IN ($ftsSubquery) OR id IN ($noteList))"
            } else {
                where += "id IN ($ftsSubquery)"
            }
        } else {
            val noteList = noteMatchIds.take(200).joinToString(",")
            where += "id IN ($noteList)"
        }

        appendFilters(where, args, langFilter, typeFilter, hideShort)
        val whereSql = "WHERE " + where.joinToString(" AND ")
        val foldedNeedle = QueryParser.foldAscii(rawQuery).trim()
        val orderSql = when (sort) {
            SearchSort.LONGEST -> "ORDER BY duration_sec DESC, rec_sec DESC"
            SearchSort.RECENT -> "ORDER BY rec_sec DESC, id DESC"
            SearchSort.RELEVANCE -> "ORDER BY rec_sec DESC, id DESC"
        }
        val results = queryTalks("SELECT $TALK_COLS FROM talks $whereSql $orderSql LIMIT ${if (sort == SearchSort.RELEVANCE) limit * 2 else limit}", args.toTypedArray())
        if (sort != SearchSort.RELEVANCE || foldedNeedle.isEmpty()) return results.take(limit)

        val words = foldedNeedle.split(Regex("\\s+")).filter { it.isNotBlank() }
        return results.sortedWith(
            compareByDescending<Talk> { t ->
                val ft = QueryParser.foldAscii(t.title)
                val fn = QueryParser.foldAscii(t.teacherName)
                var score = 0
                if (ft.contains(foldedNeedle)) score += 30
                if (fn.contains(foldedNeedle)) score += 20
                words.forEach { w ->
                    if (ft.contains(w)) score += 10
                    if (fn.contains(w)) score += 8
                }
                if (t.id in noteMatchIds) score += 25
                score
            }.thenByDescending { it.recSec }
        ).take(limit)
    }

    fun languageFilterCounts(): Map<Int, Int> {
        val raw = HashMap<Int, Int>()
        var total = 0
        db().rawQuery("SELECT language_id, COUNT(*) FROM talks GROUP BY language_id", null).use { c ->
            while (c.moveToNext()) {
                val lid = c.getInt(0)
                val cnt = c.getInt(1)
                raw[lid] = cnt
                total += cnt
            }
        }
        val out = HashMap<Int, Int>()
        out[0] = total
        for (f in DharmaLanguages.FILTERS) {
            if (f.id != 0) {
                out[f.id] = f.matchingIds.sumOf { raw[it] ?: 0 }
            }
        }
        return out
    }

    fun teacherLanguageCounts(teacherId: Int): Map<Int, Int> {
        val raw = HashMap<Int, Int>()
        var total = 0
        db().rawQuery(
            "SELECT language_id, COUNT(*) FROM talks WHERE id IN (SELECT talk_id FROM talk_teachers WHERE teacher_id = ?) GROUP BY language_id",
            arrayOf(teacherId.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val lid = c.getInt(0)
                val cnt = c.getInt(1)
                raw[lid] = cnt
                total += cnt
            }
        }
        val out = LinkedHashMap<Int, Int>()
        out[0] = total
        for (f in DharmaLanguages.FILTERS) {
            if (f.id != 0) {
                val sum = f.matchingIds.sumOf { raw[it] ?: 0 }
                if (sum > 0) out[f.id] = sum
            }
        }
        return out
    }

    fun themeTalks(
        theme: DhammaTheme,
        langFilter: Int = 0,
        sort: SearchSort = SearchSort.RECENT,
        hideShort: Boolean = false,
        limit: Int = 300,
    ): List<Talk> {
        val where = ArrayList<String>()
        val args = ArrayList<String>()
        when {
            theme.recordingType.isNotBlank() && theme.ftsMatch.isNotBlank() -> {
                where += "(recording_type = ? OR id IN (SELECT docid FROM talks_fts WHERE talks_fts MATCH ?))"
                args += theme.recordingType
                args += theme.ftsMatch
            }
            theme.ftsMatch.isNotBlank() -> {
                where += "id IN (SELECT docid FROM talks_fts WHERE talks_fts MATCH ?)"
                args += theme.ftsMatch
            }
            theme.recordingType.isNotBlank() -> {
                where += "recording_type = ?"
                args += theme.recordingType
            }
        }
        appendFilters(
            where = where,
            args = args,
            langFilter = langFilter,
            typeFilter = "",
            hideShort = hideShort,
        )
        val whereSql = if (where.isEmpty()) "" else "WHERE " + where.joinToString(" AND ")
        val orderSql = when (sort) {
            SearchSort.LONGEST -> "ORDER BY duration_sec DESC, rec_sec DESC"
            else -> "ORDER BY rec_sec DESC, id DESC"
        }
        return queryTalks("SELECT $TALK_COLS FROM talks $whereSql $orderSql LIMIT $limit", args.toTypedArray())
    }

    fun randomTalk(langFilter: Int = 0, typeFilter: String = "", hideShort: Boolean = true): Talk? {
        val where = ArrayList<String>()
        val args = ArrayList<String>()
        appendFilters(where, args, langFilter, typeFilter, hideShort)
        val whereSql = if (where.isEmpty()) "" else "WHERE " + where.joinToString(" AND ")
        val list = queryTalks("SELECT $TALK_COLS FROM talks $whereSql ORDER BY RANDOM() LIMIT 1", args.toTypedArray())
        return list.firstOrNull()
    }

    fun teachers(
        query: String = "",
        sort: TeacherSort = TeacherSort.TALKS,
        followedIds: Set<Int> = emptySet(),
        langFilter: Int = 0,
    ): List<Teacher> {
        val needle = QueryParser.foldAscii(query).trim()
        val langIds = if (langFilter > 0) DharmaLanguages.sqlIds(langFilter) else emptyList()
        val langStats: Map<Int, Pair<Int, Long>>? = if (langIds.isNotEmpty()) {
            val map = HashMap<Int, Pair<Int, Long>>()
            val inList = langIds.joinToString(",")
            db().rawQuery(
                "SELECT tt.teacher_id, COUNT(*), COALESCE(MAX(tk.rec_sec), 0) FROM talk_teachers tt JOIN talks tk ON tk.id = tt.talk_id WHERE tk.language_id IN ($inList) GROUP BY tt.teacher_id",
                null,
            ).use { c ->
                while (c.moveToNext()) {
                    map[c.getInt(0)] = c.getInt(1) to c.getLong(2)
                }
            }
            map
        } else null

        val out = ArrayList<Teacher>()
        db().rawQuery(
            "SELECT id, name, bio, website, donation_url, photo, monastic, is_public, talk_count, latest_rec_sec FROM teachers WHERE talk_count > 0",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val rawT = readTeacher(c)
                val t = if (langStats != null) {
                    val st = langStats[rawT.id] ?: continue
                    rawT.copy(talkCount = st.first, latestRecSec = st.second)
                } else rawT
                if (needle.isEmpty() || QueryParser.foldAscii(t.name).contains(needle)) {
                    out += t
                }
            }
        }
        val baseComparator = when (sort) {
            TeacherSort.TALKS -> compareByDescending<Teacher> { it.talkCount }.thenBy { it.name.lowercase() }
            TeacherSort.RECENT -> compareByDescending<Teacher> { it.latestRecSec }.thenBy { it.name.lowercase() }
            TeacherSort.NAME -> compareBy<Teacher> { it.name.lowercase() }
        }
        return out.sortedWith(
            compareByDescending<Teacher> { it.id in followedIds }.then(baseComparator)
        )
    }

    fun teacher(id: Int): Teacher? {
        db().rawQuery(
            "SELECT id, name, bio, website, donation_url, photo, monastic, is_public, talk_count, latest_rec_sec FROM teachers WHERE id = ?",
            arrayOf(id.toString()),
        ).use { c ->
            return if (c.moveToFirst()) readTeacher(c) else null
        }
    }

    fun talksOfTeacher(teacherId: Int, query: String = "", hideShort: Boolean = false, langFilter: Int = 0): List<Talk> {
        val where = ArrayList<String>()
        val args = ArrayList<String>()
        where += "id IN (SELECT talk_id FROM talk_teachers WHERE teacher_id = ?)"
        args += teacherId.toString()

        val clauses = QueryParser.toFtsClauses(query)
        if (clauses.isNotEmpty()) {
            val ftsSubquery = clauses.joinToString(" INTERSECT ") {
                "SELECT docid FROM talks_fts WHERE talks_fts MATCH ?"
            }
            where += "id IN ($ftsSubquery)"
            args.addAll(clauses)
        }
        appendFilters(where, args, langFilter = langFilter, typeFilter = "", hideShort = hideShort)
        return queryTalks(
            "SELECT $TALK_COLS FROM talks WHERE ${where.joinToString(" AND ")} ORDER BY rec_sec DESC, id DESC",
            args.toTypedArray(),
        )
    }

    fun retreats(query: String = "", langFilter: Int = 0, limit: Int = 300): List<Retreat> {
        val needle = QueryParser.foldAscii(query).trim()
        val langIds = if (langFilter > 0) DharmaLanguages.sqlIds(langFilter) else emptyList()
        val langCounts: Map<Int, Int>? = if (langIds.isNotEmpty()) {
            val map = HashMap<Int, Int>()
            val inList = langIds.joinToString(",")
            db().rawQuery(
                "SELECT retreat_id, COUNT(*) FROM talks WHERE retreat_id > 1 AND language_id IN ($inList) GROUP BY retreat_id",
                null,
            ).use { c ->
                while (c.moveToNext()) map[c.getInt(0)] = c.getInt(1)
            }
            map
        } else null

        val sql = """
            SELECT r.id, r.name, r.description, r.venue_id, COALESCE(v.name, ''), r.start_date, r.end_date, r.talk_count
            FROM retreats r
            LEFT JOIN venues v ON v.id = r.venue_id
            WHERE r.talk_count > 0
            ORDER BY r.start_date DESC, r.id DESC
        """.trimIndent()
        val out = ArrayList<Retreat>()
        db().rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                val rawR = readRetreat(c)
                val r = if (langCounts != null) {
                    val cnt = langCounts[rawR.id] ?: continue
                    rawR.copy(talkCount = cnt)
                } else rawR
                if (needle.isEmpty() ||
                    QueryParser.foldAscii(r.name).contains(needle) ||
                    QueryParser.foldAscii(r.venueName).contains(needle) ||
                    r.startDate.contains(needle)
                ) {
                    out += r
                    if (out.size >= limit) break
                }
            }
        }
        return out
    }

    fun retreat(id: Int): Retreat? {
        val sql = """
            SELECT r.id, r.name, r.description, r.venue_id, COALESCE(v.name, ''), r.start_date, r.end_date, r.talk_count
            FROM retreats r
            LEFT JOIN venues v ON v.id = r.venue_id
            WHERE r.id = ?
        """.trimIndent()
        db().rawQuery(sql, arrayOf(id.toString())).use { c ->
            return if (c.moveToFirst()) readRetreat(c) else null
        }
    }

    /** Talks of a retreat in chronological order (first day to last day). */
    fun talksOfRetreat(retreatId: Int): List<Talk> = queryTalks(
        "SELECT $TALK_COLS FROM talks WHERE retreat_id = ? ORDER BY rec_sec ASC, id ASC",
        arrayOf(retreatId.toString()),
    )

    fun venues(query: String = ""): List<Venue> {
        val needle = QueryParser.foldAscii(query).trim()
        val out = ArrayList<Venue>()
        db().rawQuery(
            "SELECT id, name, code, location, description, website, has_view, talk_count FROM venues WHERE talk_count > 0 ORDER BY talk_count DESC, name ASC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val v = readVenue(c)
                if (needle.isEmpty() ||
                    QueryParser.foldAscii(v.name).contains(needle) ||
                    QueryParser.foldAscii(v.location).contains(needle) ||
                    QueryParser.foldAscii(v.code).contains(needle)
                ) {
                    out += v
                }
            }
        }
        return out
    }

    fun venue(id: Int): Venue? {
        db().rawQuery(
            "SELECT id, name, code, location, description, website, has_view, talk_count FROM venues WHERE id = ?",
            arrayOf(id.toString()),
        ).use { c ->
            return if (c.moveToFirst()) readVenue(c) else null
        }
    }

    fun retreatsOfVenue(venueId: Int, limit: Int = 150): List<Retreat> {
        val sql = """
            SELECT r.id, r.name, r.description, r.venue_id, COALESCE(v.name, ''), r.start_date, r.end_date, r.talk_count
            FROM retreats r
            LEFT JOIN venues v ON v.id = r.venue_id
            WHERE r.venue_id = ? AND r.talk_count > 0
            ORDER BY r.start_date DESC, r.id DESC
            LIMIT $limit
        """.trimIndent()
        val out = ArrayList<Retreat>()
        db().rawQuery(sql, arrayOf(venueId.toString())).use { c ->
            while (c.moveToNext()) out += readRetreat(c)
        }
        return out
    }

    fun talksOfVenue(venueId: Int, limit: Int = 250): List<Talk> = queryTalks(
        "SELECT $TALK_COLS FROM talks WHERE venue_id = ? ORDER BY rec_sec DESC, id DESC LIMIT $limit",
        arrayOf(venueId.toString()),
    )

    private fun appendFilters(
        where: MutableList<String>,
        args: MutableList<String>,
        langFilter: Int,
        typeFilter: String,
        hideShort: Boolean,
    ) {
        if (langFilter > 0) {
            val ids = DharmaLanguages.sqlIds(langFilter)
            if (ids.isNotEmpty()) {
                where += "language_id IN (${ids.joinToString(",")})"
            }
        }
        if (typeFilter.isNotBlank()) {
            where += "recording_type = ?"
            args += typeFilter
        }
        if (hideShort) {
            where += "(duration_sec <= 0 OR duration_sec >= $SHORT_SEC)"
        }
    }

    private fun queryTalks(sql: String, args: Array<String>): List<Talk> {
        val out = ArrayList<Talk>()
        runCatching {
            db().rawQuery(sql, args).use { c ->
                while (c.moveToNext()) out += readTalk(c)
            }
        }
        return out
    }

    private fun readTalk(c: Cursor) = Talk(
        id = c.getInt(0),
        title = c.getString(1) ?: "",
        description = c.getString(2) ?: "",
        teacherId = c.getInt(3),
        teacherName = c.getString(4) ?: "",
        coTeachers = c.getString(5) ?: "",
        venueId = c.getInt(6),
        venueName = c.getString(7) ?: "",
        retreatId = c.getInt(8),
        retreatName = c.getString(9) ?: "",
        languageId = c.getInt(10),
        recordingType = c.getString(11) ?: "Talk",
        recDate = c.getString(12) ?: "",
        recSec = c.getLong(13),
        durationSec = c.getInt(14),
        audioUrl = c.getString(15) ?: "",
    )

    private fun readTeacher(c: Cursor) = Teacher(
        id = c.getInt(0),
        name = c.getString(1) ?: "",
        bio = c.getString(2) ?: "",
        website = c.getString(3) ?: "",
        donationUrl = c.getString(4) ?: "",
        photo = c.getString(5) ?: "",
        monastic = c.getInt(6) != 0,
        isPublic = c.getInt(7) != 0,
        talkCount = c.getInt(8),
        latestRecSec = c.getLong(9),
    )

    private fun readRetreat(c: Cursor) = Retreat(
        id = c.getInt(0),
        name = c.getString(1) ?: "",
        description = c.getString(2) ?: "",
        venueId = c.getInt(3),
        venueName = c.getString(4) ?: "",
        startDate = c.getString(5) ?: "",
        endDate = c.getString(6) ?: "",
        talkCount = c.getInt(7),
    )

    private fun readVenue(c: Cursor) = Venue(
        id = c.getInt(0),
        name = c.getString(1) ?: "",
        code = c.getString(2) ?: "",
        location = c.getString(3) ?: "",
        description = c.getString(4) ?: "",
        website = c.getString(5) ?: "",
        hasView = c.getInt(6) != 0,
        talkCount = c.getInt(7),
    )

    companion object {
        const val DB_NAME = "dharmaseed.db"
        const val ASSET_GZ = "dharmaseed.db.pack"
        private const val TALK_COLS =
            "id, title, description, teacher_id, teacher_name, co_teachers, venue_id, venue_name, retreat_id, retreat_name, language_id, recording_type, rec_date, rec_sec, duration_sec, audio_url"
    }
}
