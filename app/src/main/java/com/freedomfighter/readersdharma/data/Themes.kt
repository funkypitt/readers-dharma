package com.freedomfighter.readersdharma.data

import androidx.annotation.StringRes
import com.freedomfighter.readersdharma.R
import java.text.Normalizer

data class DhammaTheme(
    val key: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val ftsMatch: String = "",
    val recordingType: String = "",
)

object Themes {
    val ALL = listOf(
        DhammaTheme(
            key = "satipatthana",
            titleRes = R.string.theme_topic_satipatthana,
            subtitleRes = R.string.theme_topic_satipatthana_sub,
            ftsMatch = """satipatthana* OR "four foundations" OR kayagata* OR vedana*""",
        ),
        DhammaTheme(
            key = "metta",
            titleRes = R.string.theme_topic_metta,
            subtitleRes = R.string.theme_topic_metta_sub,
            ftsMatch = """metta* OR lovingkindness* OR "loving kindness" OR karuna OR compassion* OR mudita OR upekkha OR equanimity OR brahmavihara*""",
        ),
        DhammaTheme(
            key = "jhana",
            titleRes = R.string.theme_topic_jhana,
            subtitleRes = R.string.theme_topic_jhana_sub,
            ftsMatch = """jhana* OR samadhi OR absorption* OR samatha OR concentration""",
        ),
        DhammaTheme(
            key = "anapanasati",
            titleRes = R.string.theme_topic_breath,
            subtitleRes = R.string.theme_topic_breath_sub,
            ftsMatch = """anapanasati* OR "mindfulness of breathing" OR breath OR breathing""",
        ),
        DhammaTheme(
            key = "vipassana",
            titleRes = R.string.theme_topic_vipassana,
            subtitleRes = R.string.theme_topic_vipassana_sub,
            ftsMatch = """vipassana* OR impermanence OR anicca* OR dukkha* OR anatta* OR "not self" OR "non self" OR emptiness OR sunnata*""",
        ),
        DhammaTheme(
            key = "paticcasamuppada",
            titleRes = R.string.theme_topic_dependent,
            subtitleRes = R.string.theme_topic_dependent_sub,
            ftsMatch = """paticcasamuppada* OR "dependent origination" OR conditionality OR nidana*""",
        ),
        DhammaTheme(
            key = "noble_truths",
            titleRes = R.string.theme_topic_truths,
            subtitleRes = R.string.theme_topic_truths_sub,
            ftsMatch = """"four noble truths" OR "noble eightfold" OR "eightfold path" OR "right view" OR "right effort"""",
        ),
        DhammaTheme(
            key = "hindrances",
            titleRes = R.string.theme_topic_hindrances,
            subtitleRes = R.string.theme_topic_hindrances_sub,
            ftsMatch = """hindrance* OR nivarana* OR restlessness OR sloth OR torpor OR "ill will"""",
        ),
        DhammaTheme(
            key = "awakening_factors",
            titleRes = R.string.theme_topic_bojjhanga,
            subtitleRes = R.string.theme_topic_bojjhanga_sub,
            ftsMatch = """bojjhanga* OR "factors of awakening" OR "awakening factors" OR "seven factors"""",
        ),
        DhammaTheme(
            key = "aggregates",
            titleRes = R.string.theme_topic_aggregates,
            subtitleRes = R.string.theme_topic_aggregates_sub,
            ftsMatch = """aggregate* OR khandha* OR "five aggregates" OR "sense doors" OR ayatana*""",
        ),
        DhammaTheme(
            key = "suttas",
            titleRes = R.string.theme_topic_suttas,
            subtitleRes = R.string.theme_topic_suttas_sub,
            ftsMatch = """sutta* OR nikaya* OR majjhima OR samyutta OR digha OR anguttara OR dhammapada OR suttanipata""",
        ),
        DhammaTheme(
            key = "sila",
            titleRes = R.string.theme_topic_sila,
            subtitleRes = R.string.theme_topic_sila_sub,
            ftsMatch = """sila OR precept* OR ethics OR "right speech" OR generosity OR dana""",
        ),
        DhammaTheme(
            key = "emotions",
            titleRes = R.string.theme_topic_emotions,
            subtitleRes = R.string.theme_topic_emotions_sub,
            ftsMatch = """grief OR fear OR anxiety OR anger OR forgiveness OR trauma OR shame OR sorrow""",
        ),
        DhammaTheme(
            key = "daily_life",
            titleRes = R.string.theme_topic_daily,
            subtitleRes = R.string.theme_topic_daily_sub,
            ftsMatch = """"daily life" OR relationship* OR family OR work OR aging OR illness OR death""",
        ),
        DhammaTheme(
            key = "meditations",
            titleRes = R.string.theme_topic_meditations,
            subtitleRes = R.string.theme_topic_meditations_sub,
            recordingType = "Meditation",
        ),
        DhammaTheme(
            key = "qa",
            titleRes = R.string.theme_topic_qa,
            subtitleRes = R.string.theme_topic_qa_sub,
            recordingType = "Q & A",
        ),
    )

    fun byKey(key: String): DhammaTheme? = ALL.firstOrNull { it.key == key }
}

/**
 * Safe FTS4 query builder with multilingual + Pāli Dhamma synonym expansion.
 *
 * Strips diacritics (matching unicode61 remove_diacritics=1), neutralizes punctuation and
 * reserved FTS operators so no user input can ever cause an SQLiteException, and expands
 * common FR/DE/ES/PT/RU/Pāli Dhamma terms so searching in one's native language also discovers
 * the English/Pāli archive.
 */
object QueryParser {
    private val SYNONYMS: Map<String, List<String>> = mapOf(
        "metta" to listOf("lovingkindness", "\"loving kindness\""),
        "lovingkindness" to listOf("metta", "\"loving kindness\""),
        "bienveillance" to listOf("metta", "lovingkindness", "\"loving kindness\""),
        "liebende" to listOf("metta", "lovingkindness"),
        "bondad" to listOf("metta", "lovingkindness"),
        "compassion" to listOf("karuna"),
        "karuna" to listOf("compassion"),
        "mitgefuhl" to listOf("karuna", "compassion"),
        "compasion" to listOf("karuna", "compassion"),
        "equanimite" to listOf("upekkha", "equanimity"),
        "equanimity" to listOf("upekkha"),
        "upekkha" to listOf("equanimity"),
        "gleichmut" to listOf("upekkha", "equanimity"),
        "ecuanimidad" to listOf("upekkha", "equanimity"),
        "joie" to listOf("mudita", "joy"),
        "mudita" to listOf("joy", "\"sympathetic joy\""),
        "souffle" to listOf("anapanasati", "breath", "breathing"),
        "respiration" to listOf("anapanasati", "breath", "breathing"),
        "atem" to listOf("anapanasati", "breath", "breathing"),
        "respiracion" to listOf("anapanasati", "breath", "breathing"),
        "anapanasati" to listOf("breath", "breathing"),
        "jhana" to listOf("jhanas", "absorption", "samadhi"),
        "jhanas" to listOf("jhana", "absorption", "samadhi"),
        "samadhi" to listOf("concentration", "jhana", "unification"),
        "concentration" to listOf("samadhi", "jhana"),
        "impermanence" to listOf("anicca"),
        "anicca" to listOf("impermanence"),
        "verganglichkeit" to listOf("anicca", "impermanence"),
        "souffrance" to listOf("dukkha", "suffering"),
        "dukkha" to listOf("suffering", "unsatisfactoriness"),
        "leiden" to listOf("dukkha", "suffering"),
        "anatta" to listOf("\"not self\"", "\"non self\"", "selflessness"),
        "vacuite" to listOf("emptiness", "sunnata"),
        "emptiness" to listOf("sunnata"),
        "sunnata" to listOf("emptiness"),
        "leerheit" to listOf("emptiness", "sunnata"),
        "coproduction" to listOf("paticcasamuppada", "\"dependent origination\""),
        "paticcasamuppada" to listOf("\"dependent origination\"", "conditionality"),
        "empechement" to listOf("hindrance", "hindrances", "nivarana"),
        "empechements" to listOf("hindrance", "hindrances", "nivarana"),
        "hindernisse" to listOf("hindrances", "nivarana"),
        "eveil" to listOf("awakening", "bojjhanga", "enlightenment", "nibbana"),
        "nibbana" to listOf("nirvana", "awakening", "liberation"),
        "nirvana" to listOf("nibbana", "awakening", "liberation"),
        "agregats" to listOf("aggregates", "khandha", "khandhas"),
        "khandha" to listOf("aggregates", "khandhas"),
        "ethique" to listOf("sila", "ethics", "precepts"),
        "sila" to listOf("ethics", "precepts", "virtue"),
        "deuil" to listOf("grief", "mourning", "loss"),
        "peur" to listOf("fear", "anxiety"),
        "colere" to listOf("anger", "aversion"),
        "pardon" to listOf("forgiveness"),
    )

    private val RESERVED = setOf("and", "or", "not", "near")

    fun foldAscii(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        val sb = StringBuilder(decomposed.length)
        for (c in decomposed) {
            if (Character.getType(c) != Character.NON_SPACING_MARK.toInt()) {
                sb.append(
                    when (c) {
                        'đ', 'Đ' -> 'd'
                        'ł', 'Ł' -> 'l'
                        'ß' -> "ss"
                        else -> c.lowercaseChar()
                    }
                )
            }
        }
        return sb.toString()
    }

    /**
     * Converts free-form user input into a list of flat FTS4 OR-clauses to be intersected.
     * Compatible with both standard and enhanced SQLite FTS4 query syntax.
     */
    fun toFtsClauses(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()

        val clauses = ArrayList<String>()
        val quoteRegex = Regex("\"([^\"]+)\"")
        for (m in quoteRegex.findAll(trimmed)) {
            val words = tokenizeWords(m.groupValues[1])
            if (words.isNotEmpty()) {
                clauses += "\"" + words.joinToString(" ") + "\""
            }
        }
        val rest = trimmed.replace(quoteRegex, " ")

        val words = tokenizeWords(rest).filter { it !in RESERVED }
        for (w in words) {
            val extras = SYNONYMS[w]
            if (extras != null && extras.isNotEmpty()) {
                val alts = (listOf("$w*") + extras).distinct()
                clauses += alts.joinToString(" OR ")
            } else if (w.all { it.isDigit() }) {
                clauses += w
            } else {
                clauses += "$w*"
            }
        }
        return clauses
    }

    fun toFtsMatch(raw: String): String = toFtsClauses(raw).joinToString(" ")

    private fun tokenizeWords(s: String): List<String> {
        val folded = foldAscii(s)
        return Regex("[\\p{L}\\p{N}]+").findAll(folded)
            .map { it.value }
            .filter { it.isNotEmpty() }
            .toList()
    }
}
