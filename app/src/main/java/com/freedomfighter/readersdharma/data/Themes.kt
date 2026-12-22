package com.freedomfighter.readersdharma.data

import androidx.annotation.StringRes
import com.freedomfighter.readersdharma.R
import java.text.Normalizer

enum class ThemeOrigin { CANON, EMERGENT }

data class DhammaTheme(
    val key: String,
    val origin: ThemeOrigin,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val ftsMatch: String = "",
    val recordingType: String = "",
)

/**
 * 30 rigorous Dhamma themes structured 50/50:
 * - 15 foundational themes from the Pāli Canon (including Nibbāna / the Unconditioned),
 * - 15 themes empirically emerging from corpus analysis of the 49,409 Dharma Seed talks.
 *
 * Every FTS4 query spans Pāli, English, French, German, Italian, Spanish, Portuguese and Russian
 * terms (diacritic-folded to match `unicode61 remove_diacritics=1`).
 */
object Themes {
    val CANONICAL = listOf(
        DhammaTheme(
            key = "noble_truths",
            origin = ThemeOrigin.CANON,
            titleRes = R.string.theme_topic_truths,
            subtitleRes = R.string.theme_topic_truths_sub,
            ftsMatch = """"four noble truths" OR "noble truth" OR "noble truths" OR "eightfold path" OR "noble eightfold" OR "right view" OR "wise view" OR "right intention" OR "wise intention" OR "right effort" OR "wise effort" OR "middle way" OR sacca* OR magga* OR "nobles verites" OR "quatre verites" OR "octuple sentier" OR "voie du milieu" OR "vue juste" OR "edle wahrheiten" OR "achtfache pfad" OR "achtfachen pfad" OR "nobili verita" OR "ottuplice sentiero" OR "nobles verdades" OR "nobres verdades"""",
        ),
        DhammaTheme(
            key = "satipatthana",
            origin = ThemeOrigin.CANON,
            titleRes = R.string.theme_topic_satipatthana,
            subtitleRes = R.string.theme_topic_satipatthana_sub,
            ftsMatch = """satipatthana* OR "four foundations" OR "foundations of mindfulness" OR "foundation of mindfulness" OR "feeling tone" OR "feeling tones" OR vedana* OR kayagata* OR cittanupassana* OR dhammanupassana* OR "quatre fondements" OR "fondements de l'attention" OR tonalite* OR ressenti* OR "vier grundlagen" OR gefuhlston* OR "quattro fondamenti" OR "cuatro fundamentos" OR "quatro fundamentos"""",
        ),
        DhammaTheme(
            key = "anapanasati",
            origin = ThemeOrigin.CANON,
            titleRes = R.string.theme_topic_breath,
            subtitleRes = R.string.theme_topic_breath_sub,
            ftsMatch = """anapanasati* OR "mindfulness of breathing" OR breath OR breathing OR souffle OR respiration OR respirer OR atem* OR atmung OR respiro OR respirazione OR respiracion OR respiracao""",
        ),
        DhammaTheme(
            key = "metta",
            origin = ThemeOrigin.CANON,
            titleRes = R.string.theme_topic_metta,
            subtitleRes = R.string.theme_topic_metta_sub,
            ftsMatch = """metta* OR lovingkindness* OR "loving kindness" OR brahmavihara* OR "brahma vihara" OR "brahma viharas" OR karuna* OR compassion* OR mudita* OR "appreciative joy" OR "sympathetic joy" OR upekkha* OR equanimity OR bienveillance OR bienveillant* OR equanimite OR "joie sympathique" OR "liebende gute" OR mitgefuhl OR mitfreude OR gleichmut OR compassione OR equanimita OR "amor bondadoso" OR compasion OR ecuanimidad OR compaixao""",
        ),
        DhammaTheme(
            key = "jhana",
            origin = ThemeOrigin.CANON,
            titleRes = R.string.theme_topic_jhana,
            subtitleRes = R.string.theme_topic_jhana_sub,
            ftsMatch = """jhana* OR dhyana* OR samadhi* OR samatha* OR absorption* OR concentration OR tranquillity OR unification OR "calme mental" OR recueillement OR sammlung OR vertiefung* OR geistesruhe OR concentrazione OR concentracion""",
        ),
        DhammaTheme(
            key = "vipassana",
            origin = ThemeOrigin.CANON,
            titleRes = R.string.theme_topic_vipassana,
            subtitleRes = R.string.theme_topic_vipassana_sub,
            ftsMatch = """vipassana* OR tilakkhana* OR "three characteristics" OR "three marks" OR impermanence OR anicca* OR dukkha* OR anatta* OR "not self" OR "non self" OR "no self" OR "non soi" OR "trois caracteristiques" OR impermanent* OR verganglichkeit OR "nicht selbst" OR "drei daseinsmerkmale" OR impermanenza OR impermanencia""",
        ),
        DhammaTheme(
            key = "aggregates",
            origin = ThemeOrigin.CANON,
            titleRes = R.string.theme_topic_aggregates,
            subtitleRes = R.string.theme_topic_aggregates_sub,
            ftsMatch = """aggregate* OR khandha* OR skandha* OR "five aggregates" OR "sense doors" OR "six senses" OR ayatana* OR salayatana* OR dhatu* OR "four elements" OR "nama rupa" OR namarupa OR agregat* OR "portes des sens" OR "quatre elements" OR daseinsgruppen OR sinnestore OR "vier elemente" OR aggregati OR agregados""",
        ),
        DhammaTheme(
            key = "paticcasamuppada",
            origin = ThemeOrigin.CANON,
            titleRes = R.string.theme_topic_dependent,
            subtitleRes = R.string.theme_topic_dependent_sub,
            ftsMatch = """paticcasamuppada* OR "dependent origination" OR "dependent arising" OR "conditioned arising" OR conditionality OR nidana* OR "twelve links" OR "coproduction conditionnee" OR "origine interdependante" OR conditionnalite OR "bedingtes entstehen" OR "originazione dipendente" OR "originacion dependiente" OR "originacao dependente"""",
        ),
        DhammaTheme(
            key = "sunnata",
            origin = ThemeOrigin.CANON,
            titleRes = R.string.theme_topic_sunnata,
            subtitleRes = R.string.theme_topic_sunnata_sub,
            ftsMatch = """emptiness OR sunnata* OR shunyata* OR signless OR animitta* OR wishless OR appanihita* OR fabricate* OR fabrication* OR sankhara* OR vacuite OR deconstruction OR leerheit OR vacuidade OR vacuidad""",
        ),
        DhammaTheme(
            key = "nibbana",
            origin = ThemeOrigin.CANON,
            titleRes = R.string.theme_topic_nibbana,
            subtitleRes = R.string.theme_topic_nibbana_sub,
            ftsMatch = """nibbana* OR nirvana* OR unconditioned OR deathless OR amata* OR nirodha* OR "end of suffering" OR "cessation of suffering" OR "stream entry" OR sotapanna* OR arahant* OR unbinding OR quenching OR inconditionne OR "sans mort" OR extinction OR delivrance OR "fin de la souffrance" OR erlosung OR todlose OR unbedingte OR illuminazione""",
        ),
        DhammaTheme(
            key = "hindrances",
            origin = ThemeOrigin.CANON,
            titleRes = R.string.theme_topic_hindrances,
            subtitleRes = R.string.theme_topic_hindrances_sub,
            ftsMatch = """hindrance* OR nivarana* OR sloth OR torpor OR restlessness OR "ill will" OR "sense desire" OR "five hindrances" OR empechement* OR torpeur OR hindernis* OR tragheit OR ostacoli OR obstaculos""",
        ),
        DhammaTheme(
            key = "awakening_factors",
            origin = ThemeOrigin.CANON,
            titleRes = R.string.theme_topic_bojjhanga,
            subtitleRes = R.string.theme_topic_bojjhanga_sub,
            ftsMatch = """bojjhanga* OR "factors of awakening" OR "awakening factors" OR "seven factors" OR "factors of enlightenment" OR passaddhi OR "dhamma vicaya" OR dhammavicaya OR "facteurs d'eveil" OR "sept facteurs" OR erwachensfaktoren OR "fattori di illuminazione" OR "sette fattori" OR "factores del despertar" OR "fatores do despertar"""",
        ),
        DhammaTheme(
            key = "indriya_parami",
            origin = ThemeOrigin.CANON,
            titleRes = R.string.theme_topic_indriya,
            subtitleRes = R.string.theme_topic_indriya_sub,
            ftsMatch = """"spiritual faculties" OR "five faculties" OR indriya* OR bala* OR "five powers" OR saddha* OR parami* OR paramita* OR "ten perfections" OR viriya* OR panna* OR prajna* OR "facultes spirituelles" OR confiance OR sagesse OR weisheit OR vertrauen OR "facolta spirituali"""",
        ),
        DhammaTheme(
            key = "sila",
            origin = ThemeOrigin.CANON,
            titleRes = R.string.theme_topic_sila,
            subtitleRes = R.string.theme_topic_sila_sub,
            ftsMatch = """sila* OR kamma* OR karma* OR khamma* OR precept* OR ethics OR "right speech" OR "wise speech" OR "right action" OR "right livelihood" OR harmlessness OR ahimsa OR dana OR generosity OR refuge OR refuges OR sangha OR ethique OR preceptes OR generosite OR "parole juste" OR "trois refuges" OR ethik OR grosszugigkeit OR "rechte rede" OR generosita""",
        ),
        DhammaTheme(
            key = "suttas",
            origin = ThemeOrigin.CANON,
            titleRes = R.string.theme_topic_suttas,
            subtitleRes = R.string.theme_topic_suttas_sub,
            ftsMatch = """sutta* OR nikaya* OR majjhima OR samyutta OR digha OR anguttara OR dhammapada OR suttanipata OR udana OR itivuttaka OR therigatha OR theragatha OR jataka* OR pali""",
        ),
    )

    val EMERGENT = listOf(
        DhammaTheme(
            key = "meditations",
            origin = ThemeOrigin.EMERGENT,
            titleRes = R.string.theme_topic_meditations,
            subtitleRes = R.string.theme_topic_meditations_sub,
            ftsMatch = """"guided meditation" OR "guided sit" OR "meditation guidee" OR "assise guidee" OR "gefuhrte meditation" OR "meditazione guidata" OR "meditacion guiada" OR "meditacao guiada"""",
            recordingType = "Meditation",
        ),
        DhammaTheme(
            key = "qa",
            origin = ThemeOrigin.EMERGENT,
            titleRes = R.string.theme_topic_qa,
            subtitleRes = R.string.theme_topic_qa_sub,
            ftsMatch = """"questions and answers" OR "question and answer" OR "questions reponses" OR "questions et reponses" OR "fragen und antworten" OR "domande e risposte" OR "preguntas y respuestas" OR "perguntas e respostas"""",
            recordingType = "Q & A",
        ),
        DhammaTheme(
            key = "open_awareness",
            origin = ThemeOrigin.EMERGENT,
            titleRes = R.string.theme_topic_open_awareness,
            subtitleRes = R.string.theme_topic_open_awareness_sub,
            ftsMatch = """"open awareness" OR "choiceless awareness" OR "natural awareness" OR "pure awareness" OR "effortless awareness" OR presence OR "resting in awareness" OR rigpa OR dzogchen OR mahamudra OR "pleine presence" OR "conscience ouverte" OR gewahrsein OR prasenz OR presenza OR presencia""",
        ),
        DhammaTheme(
            key = "embodiment",
            origin = ThemeOrigin.EMERGENT,
            titleRes = R.string.theme_topic_embodiment,
            subtitleRes = R.string.theme_topic_embodiment_sub,
            ftsMatch = """embodiment OR embodied OR somatic OR posture OR "body scan" OR "walking meditation" OR grounding OR "nervous system" OR corps OR "marche meditative" OR posture* OR ancrage OR korper OR gehmeditation OR camminata OR cuerpo OR corpo""",
        ),
        DhammaTheme(
            key = "thoughts_papanca",
            origin = ThemeOrigin.EMERGENT,
            titleRes = R.string.theme_topic_thoughts,
            subtitleRes = R.string.theme_topic_thoughts_sub,
            ftsMatch = """thinking OR thoughts OR stories OR narrative* OR proliferation OR papanca* OR rumination OR "monkey mind" OR perception* OR pensee* OR narration OR recit* OR rumination* OR gedanken OR pensieri OR pensamientos OR pensamentos""",
        ),
        DhammaTheme(
            key = "letting_go",
            origin = ThemeOrigin.EMERGENT,
            titleRes = R.string.theme_topic_letting_go,
            subtitleRes = R.string.theme_topic_letting_go_sub,
            ftsMatch = """"letting go" OR "let go" OR "non clinging" OR clinging OR attachment OR craving OR tanha* OR upadana* OR acceptance OR surrender OR allowing OR "lacher prise" OR attachement OR saisie OR acceptation OR loslassen OR anhaften OR attaccamento OR desapego""",
        ),
        DhammaTheme(
            key = "self_compassion",
            origin = ThemeOrigin.EMERGENT,
            titleRes = R.string.theme_topic_self_compassion,
            subtitleRes = R.string.theme_topic_self_compassion_sub,
            ftsMatch = """"self compassion" OR "inner critic" OR shame OR unworthiness OR guilt OR "self judgment" OR "self hatred" OR "loving ourselves" OR "metta for self" OR vulnerability OR "juge interieur" OR "auto compassion" OR culpabilite OR honte OR vulnerabilite OR selbstmitgefuhl OR scham""",
        ),
        DhammaTheme(
            key = "emotions",
            origin = ThemeOrigin.EMERGENT,
            titleRes = R.string.theme_topic_emotions,
            subtitleRes = R.string.theme_topic_emotions_sub,
            ftsMatch = """fear OR anxiety OR anger OR rage OR worry OR overwhelm OR reactivity OR "difficult emotions" OR aversion OR geistesgifte OR peur OR anxiete OR angoisse OR colere OR reactivite OR emotions OR angst OR wut OR arger OR paura OR rabbia OR miedo OR ira OR medo""",
        ),
        DhammaTheme(
            key = "grief_death",
            origin = ThemeOrigin.EMERGENT,
            titleRes = R.string.theme_topic_grief,
            subtitleRes = R.string.theme_topic_grief_sub,
            ftsMatch = """grief OR loss OR mourning OR sorrow OR illness OR sickness OR pain OR chronic OR aging OR ageing OR dying OR death OR mortality OR bereavement OR deuil OR perte OR chagrin OR maladie OR douleur OR vieillesse OR mort OR trauer OR krankheit OR schmerz OR tod OR malattia OR morte OR duelo OR muerte OR luto""",
        ),
        DhammaTheme(
            key = "forgiveness",
            origin = ThemeOrigin.EMERGENT,
            titleRes = R.string.theme_topic_forgiveness,
            subtitleRes = R.string.theme_topic_forgiveness_sub,
            ftsMatch = """forgiveness OR forgiving OR reconciliation OR healing OR trauma OR wounded OR resilience OR pardon* OR guerison OR blessure* OR vergebung OR heilung OR versohnung OR perdono OR guarigione OR perdon OR perdao""",
        ),
        DhammaTheme(
            key = "relationships",
            origin = ThemeOrigin.EMERGENT,
            titleRes = R.string.theme_topic_relationships,
            subtitleRes = R.string.theme_topic_relationships_sub,
            ftsMatch = """relationship* OR relational OR family OR parenting OR marriage OR intimacy OR "difficult person" OR "difficult people" OR communication OR listening OR loneliness OR community OR relation* OR lien OR famille OR couple OR ecoute OR solitude OR beziehung* OR familie OR einsamkeit OR relazioni OR relaciones OR relacoes""",
        ),
        DhammaTheme(
            key = "daily_life",
            origin = ThemeOrigin.EMERGENT,
            titleRes = R.string.theme_topic_daily,
            subtitleRes = R.string.theme_topic_daily_sub,
            ftsMatch = """"daily life" OR "everyday life" OR "off the cushion" OR work OR technology OR busyness OR "modern life" OR money OR livelihood OR habitudes OR quotidien* OR "vie quotidienne" OR travail OR alltag OR arbeit OR "vita quotidiana" OR "vida cotidiana" OR "vida quotidiana"""",
        ),
        DhammaTheme(
            key = "joy_gratitude",
            origin = ThemeOrigin.EMERGENT,
            titleRes = R.string.theme_topic_joy,
            subtitleRes = R.string.theme_topic_joy_sub,
            ftsMatch = """gratitude OR grateful* OR appreciation OR wonder OR awe OR delight OR happiness OR "well being" OR piti OR sukha OR contentment OR joie OR bonheur OR emerveillement OR contentement OR dankbarkeit OR freude OR gluck OR gioia OR gratitudine OR alegria OR gratidao""",
        ),
        DhammaTheme(
            key = "world_ecology",
            origin = ThemeOrigin.EMERGENT,
            titleRes = R.string.theme_topic_world,
            subtitleRes = R.string.theme_topic_world_sub,
            ftsMatch = """climate OR ecological OR ecology OR earth OR environment* OR anthropocene OR crisis OR injustice OR racism OR activism OR "engaged buddhism" OR society OR peace OR war OR ecologie OR climat* OR terre OR crise OR justice OR engagement OR paix OR umwelt OR klima OR frieden OR ecologia OR pace OR paz""",
        ),
        DhammaTheme(
            key = "creativity_chanting",
            origin = ThemeOrigin.EMERGENT,
            titleRes = R.string.theme_topic_creativity,
            subtitleRes = R.string.theme_topic_creativity_sub,
            ftsMatch = """soulmaking OR imaginal OR eros OR archetype* OR poetic OR poetry OR creativity OR creative OR beauty OR art OR music OR chanting OR chant* OR puja OR poesie OR beaute OR creativite OR rezitation""",
            recordingType = "Chanting",
        ),
    )

    val ALL: List<DhammaTheme> = CANONICAL + EMERGENT

    fun byKey(key: String): DhammaTheme? = ALL.firstOrNull { it.key == key }
}

/**
 * Safe FTS4 query builder with multilingual + Pāli Dhamma synonym expansion.
 */
object QueryParser {
    private val SYNONYMS: Map<String, List<String>> = mapOf(
        "metta" to listOf("lovingkindness", "\"loving kindness\"", "bienveillance"),
        "lovingkindness" to listOf("metta", "\"loving kindness\"", "bienveillance"),
        "bienveillance" to listOf("metta", "lovingkindness", "\"loving kindness\""),
        "liebende" to listOf("metta", "lovingkindness"),
        "bondad" to listOf("metta", "lovingkindness"),
        "compassion" to listOf("karuna", "compassione", "mitgefuhl"),
        "karuna" to listOf("compassion", "compassione", "mitgefuhl"),
        "mitgefuhl" to listOf("karuna", "compassion"),
        "compassione" to listOf("karuna", "compassion"),
        "compasion" to listOf("karuna", "compassion"),
        "compaixao" to listOf("karuna", "compassion"),
        "equanimite" to listOf("upekkha", "equanimity", "gleichmut"),
        "equanimity" to listOf("upekkha", "equanimite"),
        "upekkha" to listOf("equanimity", "equanimite"),
        "gleichmut" to listOf("upekkha", "equanimity"),
        "ecuanimidad" to listOf("upekkha", "equanimity"),
        "joie" to listOf("mudita", "joy", "freude", "gioia"),
        "mudita" to listOf("joy", "\"sympathetic joy\"", "joie"),
        "souffle" to listOf("anapanasati", "breath", "breathing", "respiration"),
        "respiration" to listOf("anapanasati", "breath", "breathing", "souffle"),
        "atem" to listOf("anapanasati", "breath", "breathing"),
        "respiro" to listOf("anapanasati", "breath", "breathing"),
        "respiracion" to listOf("anapanasati", "breath", "breathing"),
        "anapanasati" to listOf("breath", "breathing", "souffle"),
        "jhana" to listOf("jhanas", "absorption", "samadhi"),
        "jhanas" to listOf("jhana", "absorption", "samadhi"),
        "samadhi" to listOf("concentration", "jhana", "unification", "sammlung"),
        "concentration" to listOf("samadhi", "jhana"),
        "impermanence" to listOf("anicca", "verganglichkeit", "impermanenza"),
        "anicca" to listOf("impermanence", "verganglichkeit", "impermanenza"),
        "verganglichkeit" to listOf("anicca", "impermanence"),
        "souffrance" to listOf("dukkha", "suffering", "leiden"),
        "dukkha" to listOf("suffering", "unsatisfactoriness", "leiden"),
        "leiden" to listOf("dukkha", "suffering"),
        "anatta" to listOf("\"not self\"", "\"non self\"", "\"non soi\""),
        "vacuite" to listOf("emptiness", "sunnata", "leerheit"),
        "emptiness" to listOf("sunnata", "vacuite", "leerheit"),
        "sunnata" to listOf("emptiness", "vacuite", "leerheit"),
        "leerheit" to listOf("emptiness", "sunnata", "vacuite"),
        "coproduction" to listOf("paticcasamuppada", "\"dependent origination\""),
        "paticcasamuppada" to listOf("\"dependent origination\"", "conditionality", "\"originazione dipendente\""),
        "empechement" to listOf("hindrance", "hindrances", "nivarana", "ostacoli"),
        "empechements" to listOf("hindrance", "hindrances", "nivarana", "ostacoli"),
        "hindernisse" to listOf("hindrances", "nivarana"),
        "ostacoli" to listOf("hindrances", "nivarana"),
        "eveil" to listOf("awakening", "bojjhanga", "enlightenment", "nibbana"),
        "nibbana" to listOf("nirvana", "unconditioned", "deathless", "nirodha", "inconditionne", "erlosung", "illuminazione"),
        "nirvana" to listOf("nibbana", "unconditioned", "deathless", "nirodha", "inconditionne", "erlosung"),
        "inconditionne" to listOf("nibbana", "nirvana", "unconditioned", "deathless"),
        "agregats" to listOf("aggregates", "khandha", "khandhas"),
        "khandha" to listOf("aggregates", "khandhas", "agregats"),
        "ethique" to listOf("sila", "ethics", "precepts"),
        "sila" to listOf("ethics", "precepts", "virtue", "ethique"),
        "deuil" to listOf("grief", "mourning", "loss", "trauer"),
        "peur" to listOf("fear", "anxiety", "angst", "paura"),
        "colere" to listOf("anger", "aversion", "wut"),
        "pardon" to listOf("forgiveness", "vergebung", "perdono"),
        "gratitude" to listOf("grateful", "appreciation", "dankbarkeit"),
    )

    private val RESERVED = setOf("and", "or", "not", "near")

    fun foldAscii(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        val sb = StringBuilder(decomposed.length)
        var lastWasLatin = false
        for (c in decomposed) {
            if (Character.getType(c) == Character.NON_SPACING_MARK.toInt()) {
                if (!lastWasLatin) sb.append(c)
            } else {
                lastWasLatin = Character.UnicodeScript.of(c.code) == Character.UnicodeScript.LATIN
                when (c) {
                    'đ', 'Đ' -> sb.append('d')
                    'ł', 'Ł' -> sb.append('l')
                    'ß', 'ẞ' -> sb.append("ss")
                    else -> sb.append(c.lowercaseChar())
                }
            }
        }
        return Normalizer.normalize(sb.toString(), Normalizer.Form.NFC)
    }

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
        return Regex("[\\p{L}\\p{M}\\p{N}]+").findAll(folded)
            .map { it.value }
            .filter { it.isNotEmpty() }
            .toList()
    }
}
