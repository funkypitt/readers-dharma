package com.freedomfighter.readersdharma.data

import android.content.Context
import com.freedomfighter.readers.speech.whisper.Prompts
import com.freedomfighter.readersdharma.BuildConfig
import com.freedomfighter.readersdharma.R
import java.io.File

enum class PlayState { NEW, STARTED, PLAYED }

enum class SearchSort { RECENT, RELEVANCE, LONGEST }

enum class TeacherSort { TALKS, RECENT, NAME }

data class Talk(
    val id: Int,
    val title: String,
    val description: String = "",
    val teacherId: Int = 0,
    val teacherName: String = "",
    val coTeachers: String = "",
    val venueId: Int = 0,
    val venueName: String = "",
    val retreatId: Int = 0,
    val retreatName: String = "",
    val languageId: Int = 1,
    val recordingType: String = "Talk",
    val recDate: String = "",
    val recSec: Long = 0L,
    val durationSec: Int = 0,
    val audioUrl: String = "",
) {
    val durationMs: Long get() = durationSec * 1000L
    val recMs: Long get() = recSec * 1000L
    val mediaUrl: String
        get() = when {
            audioUrl.startsWith("http://") || audioUrl.startsWith("https://") -> audioUrl
            audioUrl.startsWith("/") -> "https://dharmaseed.org$audioUrl"
            else -> "https://dharmaseed.org/$audioUrl"
        }
    val webUrl: String get() = "https://dharmaseed.org/talks/$id/"
}

data class Teacher(
    val id: Int,
    val name: String,
    val bio: String = "",
    val website: String = "",
    val donationUrl: String = "",
    val photo: String = "",
    val monastic: Boolean = false,
    val isPublic: Boolean = true,
    val talkCount: Int = 0,
    val latestRecSec: Long = 0L,
) {
    val hasDirectDana: Boolean get() = donationUrl.isNotBlank()
    val effectiveDanaUrl: String get() = donationUrl.ifBlank { DHARMASEED_DONATION_URL }
    val webUrl: String get() = "https://dharmaseed.org/teacher/$id/"
    val hasPhoto: Boolean get() = photo.isNotBlank()
}

fun teacherInitials(name: String): String {
    val skip = setOf("ajahn", "ayya", "bhante", "bhikkhu", "bhikkhuni", "sayadaw", "ven", "ven.", "dr", "dr.", "u")
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return "•"
    val core = words.filter { it.lowercase() !in skip }.ifEmpty { words }
    return if (core.size == 1) {
        core[0].firstOrNull { it.isLetter() }?.uppercase() ?: "•"
    } else {
        val a = core.first().firstOrNull { it.isLetter() }?.uppercase().orEmpty()
        val b = core.last().firstOrNull { it.isLetter() }?.uppercase().orEmpty()
        (a + b).ifBlank { "•" }
    }
}

data class Venue(
    val id: Int,
    val name: String,
    val code: String = "",
    val location: String = "",
    val description: String = "",
    val website: String = "",
    val hasView: Boolean = false,
    val talkCount: Int = 0,
)

data class Retreat(
    val id: Int,
    val name: String,
    val description: String = "",
    val venueId: Int = 0,
    val venueName: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val talkCount: Int = 0,
)

data class TalkState(
    val id: Int,
    val starred: Boolean = false,
    val state: PlayState = PlayState.NEW,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val lastPlayed: Long = 0L,
    val localPath: String = "",
    val bytes: Long = 0L,
    val note: String = "",
    val noteUpdated: Long = 0L,
    val transcript: Boolean = false,
    val transcriptLanguage: String = "",
    val translation: String = "",
    val hasPoints: Boolean = false,
    val transcriptUri: String = "",
    val readerCharOffset: Int = 0,
    val sent: String = "",
) {
    val downloaded: Boolean get() = localPath.isNotBlank() && File(localPath).isFile
}

data class TalkCollection(
    val id: String,
    val name: String,
    val talkIds: List<Int> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
)

data class SavedKeyword(
    val query: String,
    val label: String = query,
    val createdAt: Long = System.currentTimeMillis(),
)

data class CatalogStats(
    val talks: Int,
    val teachers: Int,
    val retreats: Int,
    val venues: Int,
    val editionTalks: String,
    val lastSyncMs: Long,
)

val DHARMASEED_DONATION_URL: String =
    if (BuildConfig.PLAY_STORE) "https://donorbox.org/dharma-seed-support" else "https://dharmaseed.org/about/donation/"
const val SHORT_SEC = 10 * 60

/**
 * Dharma Seed API `language_id` filters, empirically verified against `/api/1/talks/` PKs
 * (which differ from legacy web `?language_filter=` indices) and grouping bilingual translated
 * sessions with their target language (e.g. 17 = English/French with 6 = Français,
 * 15 = English/German with 5 = Deutsch, 8 = English/Spanish with 2 = Español).
 */
object DharmaLanguages {
    data class Filter(val id: Int, val name: String, val matchingIds: List<Int>)

    val FILTERS = listOf(
        Filter(0, "", emptyList()),
        Filter(6, "Français", listOf(6, 17)),
        Filter(1, "English", listOf(1, 8, 15, 16, 17, 18)),
        Filter(5, "Deutsch", listOf(5, 15)),
        Filter(9, "Schwyzerdütsch", listOf(9)),
        Filter(4, "Italiano", listOf(4)),
        Filter(2, "Español", listOf(2, 8)),
        Filter(7, "Česky", listOf(7)),
        Filter(20, "עִבְרִית", listOf(20)),
        Filter(16, "中文", listOf(16)),
        Filter(11, "မြန်မာ", listOf(11)),
        Filter(13, "Tiếng Việt", listOf(13, 18)),
        Filter(3, "ภาษาไทย", listOf(3)),
        Filter(14, "Pāli", listOf(14)),
    )

    fun sqlIds(filterId: Int): List<Int> = FILTERS.firstOrNull { it.id == filterId }?.matchingIds.orEmpty()

    fun labelOf(languageId: Int): String = when (languageId) {
        1 -> "English"
        2 -> "Español"
        3 -> "ภาษาไทย"
        4 -> "Italiano"
        5 -> "Deutsch"
        6 -> "Français"
        7 -> "Česky"
        8 -> "English · Español"
        9 -> "Schwyzerdütsch"
        11 -> "မြန်မာ"
        13 -> "Tiếng Việt"
        14 -> "Pāli"
        15 -> "English · Deutsch"
        16 -> "中文"
        17 -> "English · Français"
        18 -> "English · Tiếng Việt"
        20 -> "עִבְרִית"
        else -> ""
    }

    /** Two-letter Whisper code hinted by Dharma Seed's API language_id, when unambiguous. */
    fun whisperHint(languageId: Int): String? = when (languageId) {
        1 -> "en"
        2 -> "es"
        3 -> "th"
        4 -> "it"
        5 -> "de"
        6 -> "fr"
        7 -> "cs"
        11 -> "my"
        13 -> "vi"
        16 -> "zh"
        20 -> "he"
        else -> null
    }
}

data class Spoken(val hours: Int, val minutes: Int, val seconds: Int)

fun lengthOf(ms: Long): Spoken {
    if (ms < 60_000) return Spoken(0, 0, (ms.coerceAtLeast(0) / 1000).toInt())
    val min = (ms + 30_000) / 60_000
    return Spoken((min / 60).toInt(), (min % 60).toInt(), 0)
}

fun spoken(context: Context, ms: Long): String {
    val l = lengthOf(ms)
    return when {
        l.hours > 0 -> context.getString(R.string.duration_h, l.hours, l.minutes)
        l.minutes > 0 -> context.getString(R.string.duration_min, l.minutes)
        else -> context.getString(R.string.duration_s, l.seconds)
    }
}

fun clock(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60)
    else "%02d:%02d".format(s / 60, s % 60)
}

fun autoDeletable(state: TalkState, inAnyCollection: Boolean): Boolean =
    !state.starred && !state.transcript && state.note.isBlank() && !inAnyCollection

fun languageChoices(last: String?, device: String): List<String> =
    (listOf("") + listOfNotNull(last?.ifBlank { null }) + Prompts.choices(device)).distinct()

/** Extract talk / teacher / retreat id from a pasted or shared dharmaseed.org link. */
sealed class DharmaLink {
    data class TalkLink(val id: Int) : DharmaLink()
    data class TeacherLink(val id: Int) : DharmaLink()
    data class RetreatLink(val id: Int) : DharmaLink()
}

fun parseDharmaLink(raw: String): DharmaLink? {
    val text = raw.trim()
    Regex("""dharmaseed\.org/talks/(?:player/)?(\d+)""", RegexOption.IGNORE_CASE).find(text)
        ?.groupValues?.get(1)?.toIntOrNull()?.let { return DharmaLink.TalkLink(it) }
    Regex("""dharmaseed\.org/teacher/(\d+)""", RegexOption.IGNORE_CASE).find(text)
        ?.groupValues?.get(1)?.toIntOrNull()?.let { return DharmaLink.TeacherLink(it) }
    Regex("""dharmaseed\.org/retreats/(\d+)""", RegexOption.IGNORE_CASE).find(text)
        ?.groupValues?.get(1)?.toIntOrNull()?.let { return DharmaLink.RetreatLink(it) }
    return null
}
