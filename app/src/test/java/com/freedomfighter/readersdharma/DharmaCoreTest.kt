package com.freedomfighter.readersdharma

import com.freedomfighter.readersdharma.data.Backup
import com.freedomfighter.readersdharma.data.Chapters
import com.freedomfighter.readersdharma.data.DharmaLanguages
import com.freedomfighter.readersdharma.data.DharmaLink
import com.freedomfighter.readersdharma.data.Epub
import com.freedomfighter.readersdharma.data.Exports
import com.freedomfighter.readersdharma.data.QueryParser
import com.freedomfighter.readersdharma.data.SharedSelection
import com.freedomfighter.readersdharma.data.ShelfAccount
import com.freedomfighter.readersdharma.data.Talk
import com.freedomfighter.readersdharma.data.TalkState
import com.freedomfighter.readersdharma.data.Themes
import com.freedomfighter.readersdharma.data.autoDeletable
import com.freedomfighter.readersdharma.data.parseDharmaLink
import com.freedomfighter.readersdharma.data.teacherInitials
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class DharmaCoreTest {
    @Test
    fun queryParserHandlesDiacriticsQuotesOperatorsAndSynonyms() {
        assertEquals("satipatthana*", QueryParser.toFtsClauses("Satipaṭṭhāna!").single())
        assertEquals("samsara*", QueryParser.toFtsClauses("Saṃsāra").single())
        assertEquals("dao*", QueryParser.toFtsClauses("Đạo").single())
        // Non-Latin combining marks (Cyrillic й/ё, Thai/Burmese vowels, Hebrew) must never be stripped
        assertEquals("йога*", QueryParser.toFtsClauses("Йога").single())
        assertEquals("สติ*", QueryParser.toFtsClauses("สติ").single())
        assertEquals("မြန်မာ*", QueryParser.toFtsClauses("မြန်မာ").single())
        assertEquals("מדיטציה*", QueryParser.toFtsClauses("מדיטציה").single())
        val clauses = QueryParser.toFtsClauses("Rob Burbea \"four foundations\" AND bienveillance?")
        assertEquals(4, clauses.size)
        assertTrue(clauses.contains("\"four foundations\""))
        assertTrue(clauses.contains("rob*"))
        assertTrue(clauses.contains("burbea*"))
        val mettaClause = clauses.first { it.startsWith("bienveillance*") }
        assertTrue(mettaClause.contains("OR metta"))
        assertTrue(mettaClause.contains("OR lovingkindness"))
        assertTrue(QueryParser.toFtsClauses("   --- ???   ").isEmpty())
    }

    @Test
    fun dharmaLinkParsingRecognisesTalkTeacherAndRetreatUrls() {
        assertEquals(
            DharmaLink.TalkLink(101010),
            parseDharmaLink("https://dharmaseed.org/talks/101010/"),
        )
        assertEquals(
            DharmaLink.TalkLink(99571),
            parseDharmaLink("Check out https://www.dharmaseed.org/talks/player/99571.html"),
        )
        assertEquals(
            DharmaLink.TeacherLink(210),
            parseDharmaLink("https://dharmaseed.org/teacher/210/?search=jhana"),
        )
        assertEquals(
            DharmaLink.RetreatLink(5990),
            parseDharmaLink("https://www.dharmaseed.org/retreats/5990/"),
        )
        assertNull(parseDharmaLink("just some search words"))
    }

    @Test
    fun frenchAndGermanLanguageFiltersIncludeBilingualTranslatedSessions() {
        assertEquals(listOf(6, 17), DharmaLanguages.sqlIds(6))
        assertEquals(listOf(5, 15), DharmaLanguages.sqlIds(5))
        assertEquals("Français", DharmaLanguages.labelOf(6))
        assertEquals("Schwyzerdütsch", DharmaLanguages.labelOf(9))
        assertTrue(17 in DharmaLanguages.sqlIds(1))
    }

    @Test
    fun talkMediaUrlResolvesRelativeAndAbsolutePaths() {
        val rel = Talk(id = 42, title = "Metta", audioUrl = "/talks/42/test.mp3")
        assertEquals("https://dharmaseed.org/talks/42/test.mp3", rel.mediaUrl)
        assertEquals("https://dharmaseed.org/talks/42/", rel.webUrl)
    }

    @Test
    fun chaptersAndTimestampsRespectDuration() {
        val desc = """
            00:00 Arrival and posture
            12:30 Guided meditation on the breath
            38:15 Reflections & Q&A
        """.trimIndent()
        val ch = Chapters.parse(desc, durationMs = 50 * 60_000L)
        assertEquals(3, ch.size)
        assertEquals(12 * 60_000L + 30_000L, ch[1].startMs)

        val prose = "At 14:20 she quotes SN 56.11; the talk ended at 19:45 clock time."
        val times = Chapters.times(prose, durationMs = 15 * 60_000L)
        assertEquals(1, times.size)
        assertEquals(14 * 60_000L + 20_000L, times[0].second)
    }

    @Test
    fun autoDeletableSparesStarredNotedTranscribedAndCollectedTalks() {
        val plain = TalkState(id = 1, localPath = "/tmp/a.mp3")
        assertTrue(autoDeletable(plain, inAnyCollection = false))
        assertFalse(autoDeletable(plain.copy(starred = true), inAnyCollection = false))
        assertFalse(autoDeletable(plain.copy(note = "Great sutta quote"), inAnyCollection = false))
        assertFalse(autoDeletable(plain.copy(transcript = true), inAnyCollection = false))
        assertFalse(autoDeletable(plain, inAnyCollection = true))
    }

    @Test
    fun epubBuilderWritesStoredMimetypeFirstAndValidStructure() {
        val bytes = Epub.build(
            id = "101010",
            title = "Mindfulness & Mettā",
            author = "Rob Burbea",
            language = "en",
            source = "Rob Burbea · Gaia House · 2019-11-10",
            text = "First paragraph.\n\nSecond paragraph with <tags> & quotes.",
        )
        val entries = ArrayList<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                entries += e.name
            }
        }
        assertEquals("mimetype", entries.first())
        assertTrue("OEBPS/text.xhtml" in entries)
        assertTrue("OEBPS/content.opf" in entries)
    }

    @Test
    fun backupAndShelfCredentialsParseCleanly() {
        val creds = """{"format":"readers-credentials","readers-books":{"url":"https://dav.example.org/books","username":"pierre","password":"secret"}}"""
        val acc = ShelfAccount.read(creds)
        assertNotNull(acc)
        assertEquals("https://dav.example.org/books", acc!!.url)
        assertEquals("pierre", acc.username)

        val backupRaw = JSONObject()
            .put("format", "readers-dharma-backup")
            .put("settings", JSONObject().put("theme", "BODHI_NIGHT").put("speed", 1.25))
            .put("user", JSONObject().put("followedTeachers", org.json.JSONArray().put(210)))
            .toString()
        val parsed = Backup.parse(backupRaw)
        assertNotNull(parsed)
        assertEquals("BODHI_NIGHT", parsed!!.settings["theme"])
    }

    @Test
    fun teacherInitialsSkipsHonorificsCleanly() {
        assertEquals("PA", teacherInitials("Pascal Auclair"))
        assertEquals("RB", teacherInitials("Rob Burbea"))
        assertEquals("S", teacherInitials("Ajahn Sucitto"))
        assertEquals("T", teacherInitials("Sayadaw U Tejaniya"))
    }

    @Test
    fun thirtyThemesSplitEvenlyBetweenCanonAndEmergentIncludingNibbana() {
        assertEquals(15, Themes.CANONICAL.size)
        assertEquals(15, Themes.EMERGENT.size)
        assertEquals(30, Themes.ALL.size)
        val nibbana = Themes.byKey("nibbana")
        assertNotNull(nibbana)
        assertTrue(nibbana!!.ftsMatch.contains("nibbana*"))
        assertTrue(nibbana.ftsMatch.contains("inconditionne"))
    }

    @Test
    fun cleanHumanFileNamePreservesOrderedRetreatPlayerTitles() {
        val cleaned = Exports.cleanHumanFileName("01 - Pascal Auclair — Changement d'allégeance / conscience?")
        assertEquals("01 - Pascal Auclair — Changement d'allégeance conscience", cleaned)
    }

    @Test
    fun sharedSelectionRoundTripsJsonMessageLinkAndPlainUrls() {
        val talks = listOf(
            Talk(id = 68512, title = "Autour de Nibbana", teacherName = "Stephen Batchelor", recDate = "2021-10-13"),
            Talk(id = 91204, title = "Mettre fin à la confusion", teacherName = "Pascal Auclair", recDate = "2026-02-13"),
        )
        assertEquals(
            "readers-dharma-collection-retraite-nibbana.json",
            SharedSelection.fileName(SharedSelection.KIND_COLLECTION, "Retraite Nibbāna !"),
        )
        assertEquals(
            "readers-dharma-favourites.json",
            SharedSelection.fileName(SharedSelection.KIND_FAVOURITES, "Favoris"),
        )

        val json = SharedSelection.exportJson(SharedSelection.KIND_COLLECTION, "Retraite Nibbāna", talks)
        val fromJson = SharedSelection.parseAny(json)
        assertNotNull(fromJson)
        assertEquals("Retraite Nibbāna", fromJson!!.name)
        assertEquals(listOf(68512, 91204), fromJson.talkIds)
        assertFalse(fromJson.isFavourites)

        val msg = SharedSelection.exportMessage(
            headerLine = "Favoris partagés (2 causeries · Dharma Seed)",
            importLinePrefix = "Ouvrir dans Reader's Dharma :",
            kind = SharedSelection.KIND_FAVOURITES,
            name = "Favoris partagés",
            talks = talks,
        )
        val fromMsg = SharedSelection.parseAny(msg)
        assertNotNull(fromMsg)
        assertTrue(fromMsg!!.isFavourites)
        assertEquals("Favoris partagés", fromMsg.name)
        assertEquals(listOf(68512, 91204), fromMsg.talkIds)

        val rawList = "Voici « Assises d'hiver » :\nhttps://dharmaseed.org/talks/68512/\nhttps://dharmaseed.org/talks/91204/"
        val fromRaw = SharedSelection.parseAny(rawList)
        assertNotNull(fromRaw)
        assertEquals("Assises d'hiver", fromRaw!!.name)
        assertEquals(listOf(68512, 91204), fromRaw.talkIds)
    }
}
