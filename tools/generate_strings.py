#!/usr/bin/env python3
"""
Generate complete strings.xml for all six Reader's languages:
en (values/), fr, de, es, pt, ru — with strict verification that every key is translated.
"""

from pathlib import Path
import re

LANGS = ("en", "fr", "de", "es", "pt", "ru")

# key -> {lang: text} (or single string if identical across all 6 languages)
STRINGS: dict[str, dict[str, str] | str] = {
    "app_name": "Reader's Dharma",
    "back5": "−5 s",
    "fwd10": "+10 s",
    "fwd30": "+30 s",
    "action_ok": {
        "en": "ok", "fr": "ok", "de": "ok", "es": "ok", "pt": "ok", "ru": "ок",
    },
    "action_start": {
        "en": "start", "fr": "commencer", "de": "starten", "es": "empezar", "pt": "começar", "ru": "начать",
    },
    "action_cancel": {
        "en": "cancel", "fr": "annuler", "de": "abbrechen", "es": "cancelar", "pt": "cancelar", "ru": "отмена",
    },
    "play": {
        "en": "play", "fr": "écouter", "de": "abspielen", "es": "reproducir", "pt": "ouvir", "ru": "слушать",
    },
    "stop": {
        "en": "stop", "fr": "arrêter", "de": "stoppen", "es": "detener", "pt": "parar", "ru": "стоп",
    },
    "setting_line": {
        "en": "%1$s: %2$s", "fr": "%1$s : %2$s", "de": "%1$s: %2$s", "es": "%1$s: %2$s", "pt": "%1$s: %2$s", "ru": "%1$s: %2$s",
    },
    "duration_s": {
        "en": "%d s", "fr": "%d s", "de": "%d Sek.", "es": "%d s", "pt": "%d s", "ru": "%d с",
    },
    "duration_min": {
        "en": "%d min", "fr": "%d min", "de": "%d Min.", "es": "%d min", "pt": "%d min", "ru": "%d мин",
    },
    "duration_h": {
        "en": "%1$d h %2$02d", "fr": "%1$d h %2$02d", "de": "%1$d Std. %2$02d", "es": "%1$d h %2$02d", "pt": "%1$d h %2$02d", "ru": "%1$d ч %2$02d",
    },
    "size_mb": {
        "en": "%1$d MB", "fr": "%1$d Mo", "de": "%1$d MB", "es": "%1$d MB", "pt": "%1$d MB", "ru": "%1$d МБ",
    },
    "today": {
        "en": "today", "fr": "aujourd'hui", "de": "heute", "es": "hoy", "pt": "hoje", "ru": "сегодня",
    },
    "yesterday": {
        "en": "yesterday", "fr": "hier", "de": "gestern", "es": "ayer", "pt": "ontem", "ru": "вчера",
    },
    "on": {
        "en": "on", "fr": "actif", "de": "an", "es": "activo", "pt": "ativo", "ru": "вкл.",
    },
    "off": {
        "en": "off", "fr": "inactif", "de": "aus", "es": "inactivo", "pt": "inativo", "ru": "выкл.",
    },
    "copied": {
        "en": "copied", "fr": "copié", "de": "kopiert", "es": "copiado", "pt": "copiado", "ru": "скопировано",
    },
    "offline": {
        "en": "no connection", "fr": "pas de connexion", "de": "keine Verbindung", "es": "sin conexión", "pt": "sem ligação", "ru": "нет сети",
    },
    # Views
    "view_discover": {
        "en": "discover", "fr": "découvrir", "de": "entdecken", "es": "descubrir", "pt": "descobrir", "ru": "обзор",
    },
    "view_latest": {
        "en": "latest talks", "fr": "récentes", "de": "neueste", "es": "recientes", "pt": "recentes", "ru": "новые",
    },
    "view_teachers": {
        "en": "teachers", "fr": "enseignants", "de": "Lehrende", "es": "maestros", "pt": "professores", "ru": "учителя",
    },
    "view_retreats": {
        "en": "retreats & centers", "fr": "retraites & centres", "de": "Retreats & Zentren", "es": "retiros y centros", "pt": "retiros e centros", "ru": "ретриты и центры",
    },
    "view_favourites": {
        "en": "favourites", "fr": "favoris", "de": "Favoriten", "es": "favoritos", "pt": "favoritos", "ru": "избранное",
    },
    "view_collections": {
        "en": "collections", "fr": "collections", "de": "Sammlungen", "es": "colecciones", "pt": "coleções", "ru": "подборки",
    },
    "view_downloaded": {
        "en": "offline", "fr": "hors ligne", "de": "Offline", "es": "sin conexión", "pt": "offline", "ru": "офлайн",
    },
    "tab_offline_short": {
        "en": "offline", "fr": "hors ligne", "de": "Offline", "es": "sin red", "pt": "offline", "ru": "офлайн",
    },
    "offline_audio_tab": {
        "en": "offline (%1$d)", "fr": "hors ligne (%1$d)", "de": "Offline (%1$d)", "es": "sin red (%1$d)", "pt": "offline (%1$d)", "ru": "офлайн (%1$d)",
    },
    "offline_transcribed_tab": {
        "en": "transcribed (%1$d)", "fr": "transcrites (%1$d)", "de": "Texte (%1$d)", "es": "transcritas (%1$d)", "pt": "transcritas (%1$d)", "ru": "тексты (%1$d)",
    },
    "offline_only_mode": {
        "en": "offline-only mode",
        "fr": "mode hors ligne uniquement",
        "de": "nur Offline-Vorträge",
        "es": "modo solo sin conexión",
        "pt": "modo apenas offline",
        "ru": "только скачанные",
    },
    "offline_only_hint": {
        "en": "tap ↓ on any talk to listen without internet",
        "fr": "touchez ↓ sur une causerie pour l'écouter sans réseau",
        "de": "↓ bei einem Vortrag tippen, um offline zu hören",
        "es": "toca ↓ en cualquier charla para escuchar sin red",
        "pt": "toque ↓ numa palestra para ouvir sem rede",
        "ru": "нажмите ↓ у беседы для прослушивания без сети",
    },
    "offline_mode_banner": {
        "en": "offline-only mode · tap to show all",
        "fr": "mode hors ligne actif · toucher pour tout afficher",
        "de": "Offline-Filter aktiv · tippen für alle",
        "es": "filtro sin conexión · tocar para ver todo",
        "pt": "filtro offline ativo · tocar para ver tudo",
        "ru": "офлайн-фильтр активен · показать все",
    },
    "download_all_offline": {
        "en": "download for offline listening",
        "fr": "télécharger pour écoute hors ligne",
        "de": "für Offline-Hören herunterladen",
        "es": "descargar para escuchar sin conexión",
        "pt": "transferir para escuta offline",
        "ru": "скачать для прослушивания офлайн",
    },
    "all_ready_offline": {
        "en": "available offline",
        "fr": "disponible hors ligne",
        "de": "offline verfügbar",
        "es": "disponible sin conexión",
        "pt": "disponível offline",
        "ru": "доступно офлайн",
    },
    "teacher_photos_setting": {
        "en": "teacher portraits",
        "fr": "portraits des enseignants",
        "de": "Porträts der Lehrenden",
        "es": "retratos de los maestros",
        "pt": "retratos dos professores",
        "ru": "портреты учителей",
    },
    "tab_retreats": {
        "en": "retreats", "fr": "retraites", "de": "Retreats", "es": "retiros", "pt": "retiros", "ru": "ретриты",
    },
    "tab_centers": {
        "en": "centers", "fr": "centres", "de": "Zentren", "es": "centros", "pt": "centros", "ru": "центры",
    },
    # Discover & search
    "hero_archive_title": {
        "en": "Dharma Seed Archive",
        "fr": "Archives Dharma Seed",
        "de": "Dharma-Seed-Archiv",
        "es": "Archivo Dharma Seed",
        "pt": "Arquivo Dharma Seed",
        "ru": "Архив Dharma Seed",
    },
    "hero_archive_sub": {
        "en": "%1$d talks · %2$d teachers · offline",
        "fr": "%1$d causeries · %2$d enseignants · hors ligne",
        "de": "%1$d Vorträge · %2$d Lehrende · offline",
        "es": "%1$d charlas · %2$d maestros · sin conexión",
        "pt": "%1$d palestras · %2$d professores · offline",
        "ru": "бесед: %1$d · учителей: %2$d · офлайн",
    },
    "continue_listening": {
        "en": "continue listening", "fr": "reprendre l'écoute", "de": "weiterhören", "es": "seguir escuchando", "pt": "continuar a ouvir", "ru": "продолжить слушать",
    },
    "discover_by_themes": {
        "en": "explore by Dhamma themes", "fr": "explorer par thèmes du Dhamma", "de": "nach Dhamma-Themen entdecken", "es": "explorar por temas del Dhamma", "pt": "explorar por temas do Dhamma", "ru": "темы Дхаммы",
    },
    "discover_themes_canon": {
        "en": "from the Pāli Canon (%1$d)",
        "fr": "enseignements du Canon (%1$d)",
        "de": "aus dem Pāli-Kanon (%1$d)",
        "es": "enseñanzas del Canon (%1$d)",
        "pt": "ensinamentos do Cânone (%1$d)",
        "ru": "учения Палийского канона (%1$d)",
    },
    "discover_themes_emergent": {
        "en": "emerging from the talks (%1$d)",
        "fr": "sujets émergeant des causeries (%1$d)",
        "de": "Themen aus den Vorträgen (%1$d)",
        "es": "temas que emergen de las charlas (%1$d)",
        "pt": "temas que emergem das palestras (%1$d)",
        "ru": "темы из живых бесед (%1$d)",
    },
    "surprise_talk": {
        "en": "random talk", "fr": "au hasard", "de": "Zufallsvortrag", "es": "charla al azar", "pt": "palestra ao acaso", "ru": "случайная беседа",
    },
    "surprise_talk_hint": {
        "en": "one talk from the archive", "fr": "une causerie tirée des archives", "de": "ein Vortrag aus dem Archiv", "es": "una charla del archivo", "pt": "uma palestra do arquivo", "ru": "одна беседа из архива",
    },
    "search": {
        "en": "search", "fr": "chercher", "de": "suchen", "es": "buscar", "pt": "procurar", "ru": "поиск",
    },
    "search_short_hint": {
        "en": "keywords, teacher, sutta…", "fr": "mots-clés, enseignant, sutta…", "de": "Stichwort, Lehrende, Sutta…", "es": "palabras, maestro, sutta…", "pt": "palavras, professor, sutta…", "ru": "слова, учитель, сутта…",
    },
    "search_hint": {
        "en": "topic, teacher, retreat, sutta, note…", "fr": "sujet, enseignant, retraite, sutta, note…", "de": "Thema, Lehrende, Retreat, Sutta, Notiz…", "es": "tema, maestro, retiro, sutta, nota…", "pt": "tema, professor, retiro, sutta, nota…", "ru": "тема, учитель, ретрит, сутта, заметка…",
    },
    "search_explain": {
        "en": "Search instant offline across all 49,000+ Dharma Seed talks, teachers, retreats and your personal notes — in English, Pāli or your own language.",
        "fr": "Recherche hors ligne instantanée parmi plus de 49 000 causeries Dharma Seed, enseignants, retraites et vos notes personnelles — en français, en pāli ou en anglais.",
        "de": "Sofortige Offline-Suche in über 49.000 Dharma-Seed-Vorträgen, Lehrenden, Retreats und eigenen Notizen — auf Deutsch, Pāli oder Englisch.",
        "es": "Búsqueda instantánea sin conexión entre más de 49 000 charlas de Dharma Seed, maestros, retiros y tus notas personales — en español, pāli o inglés.",
        "pt": "Pesquisa instantânea offline em mais de 49 000 palestras do Dharma Seed, professores, retiros e notas pessoais — em português, pāli ou inglês.",
        "ru": "Мгновенный офлайн-поиск по более чем 49 000 бесед Dharma Seed, учителям, ретритам и вашим заметкам — на русском, пали или английском.",
    },
    "search_nothing": {
        "en": "no talk matches this search", "fr": "aucune causerie trouvée", "de": "kein passender Vortrag gefunden", "es": "ninguna charla coincide", "pt": "nenhuma palestra encontrada", "ru": "ничего не найдено",
    },
    "search_in_teacher_hint": {
        "en": "filter this teacher's talks…", "fr": "chercher chez cet enseignant…", "de": "Vorträge dieser Person filtern…", "es": "filtrar charlas de este maestro…", "pt": "filtrar palestras deste professor…", "ru": "искать у этого учителя…",
    },
    "filter_teachers_hint": {
        "en": "find a teacher…", "fr": "filtrer les enseignants…", "de": "Lehrende suchen…", "es": "filtrar maestros…", "pt": "filtrar professores…", "ru": "найти учителя…",
    },
    "filter_retreats_hint": {
        "en": "find a retreat, year or center…", "fr": "filtrer les retraites, l'année ou le lieu…", "de": "Retreat, Jahr oder Zentrum…", "es": "filtrar retiros, año o centro…", "pt": "filtrar retiros, ano ou centro…", "ru": "найти ретрит, год или центр…",
    },
    "filter_centers_hint": {
        "en": "find a center or city…", "fr": "filtrer les centres ou villes…", "de": "Zentrum oder Ort suchen…", "es": "filtrar centros o ciudades…", "pt": "filtrar centros ou cidades…", "ru": "найти центр или город…",
    },
    "open_dharma_link": {
        "en": "open this Dharma Seed link", "fr": "ouvrir ce lien Dharma Seed", "de": "diesen Dharma-Seed-Link öffnen", "es": "abrir este enlace de Dharma Seed", "pt": "abrir esta ligação do Dharma Seed", "ru": "открыть ссылку Dharma Seed",
    },
    "saved_keywords": {
        "en": "saved keywords", "fr": "mots-clés gardés", "de": "gespeicherte Stichwörter", "es": "palabras guardadas", "pt": "palavras guardadas", "ru": "сохранённые запросы",
    },
    "saved_keyword_sub": {
        "en": "tap to explore · hold to remove", "fr": "toucher pour ouvrir · appui long pour retirer", "de": "tippen zum Öffnen · halten zum Entfernen", "es": "tocar para abrir · mantener para quitar", "pt": "tocar para abrir · manter para remover", "ru": "нажмите для открытия · удерживайте для удаления",
    },
    "save_keyword": {
        "en": "pin keyword \"%1$s\"", "fr": "garder le mot-clé « %1$s »", "de": "Stichwort „%1$s“ merken", "es": "guardar palabra «%1$s»", "pt": "guardar palavra «%1$s»", "ru": "сохранить запрос «%1$s»",
    },
    "keyword_saved": {
        "en": "keyword pinned to Discover", "fr": "mot-clé ajouté à Découvrir", "de": "Stichwort unter Entdecken gespeichert", "es": "palabra añadida a Descubrir", "pt": "palavra adicionada a Descobrir", "ru": "запрос добавлен в Обзор",
    },
    "remove_keyword": {
        "en": "remove this saved keyword", "fr": "retirer ce mot-clé", "de": "Stichwort entfernen", "es": "quitar esta palabra", "pt": "remover esta palavra", "ru": "удалить запрос",
    },
    # Filters & sorting
    "filter_language": {
        "en": "language", "fr": "langue", "de": "Sprache", "es": "idioma", "pt": "idioma", "ru": "язык",
    },
    "filter_format": {
        "en": "format", "fr": "format", "de": "Format", "es": "formato", "pt": "formato", "ru": "формат",
    },
    "filter_sort": {
        "en": "order", "fr": "tri", "de": "Sortierung", "es": "orden", "pt": "ordem", "ru": "порядок",
    },
    "lang_all": {
        "en": "all languages", "fr": "toutes langues", "de": "alle Sprachen", "es": "todos los idiomas", "pt": "todos os idiomas", "ru": "все языки",
    },
    "type_all": {
        "en": "all formats", "fr": "tout", "de": "alle", "es": "todo", "pt": "tudo", "ru": "все",
    },
    "type_talk": {
        "en": "talks", "fr": "causeries", "de": "Vorträge", "es": "charlas", "pt": "palestras", "ru": "беседы",
    },
    "type_meditation": {
        "en": "meditations", "fr": "méditations", "de": "Meditationen", "es": "meditaciones", "pt": "meditações", "ru": "медитации",
    },
    "type_qa": {
        "en": "Q & A", "fr": "questions-réponses", "de": "Fragen & Antworten", "es": "preguntas y respuestas", "pt": "perguntas e respostas", "ru": "вопросы и ответы",
    },
    "type_chanting": {
        "en": "chanting", "fr": "chants", "de": "Rezitation", "es": "cánticos", "pt": "cânticos", "ru": "песнопения",
    },
    "sort_recent": {
        "en": "newest", "fr": "plus récentes", "de": "neueste", "es": "más recientes", "pt": "mais recentes", "ru": "сначала новые",
    },
    "sort_relevance": {
        "en": "best match", "fr": "pertinence", "de": "Relevanz", "es": "relevancia", "pt": "relevância", "ru": "по совпадению",
    },
    "sort_longest": {
        "en": "longest", "fr": "plus longues", "de": "längste", "es": "más largas", "pt": "mais longas", "ru": "самые длинные",
    },
    "sort_most_talks": {
        "en": "most talks", "fr": "nombre de causeries", "de": "meiste Vorträge", "es": "más charlas", "pt": "mais palestras", "ru": "больше бесед",
    },
    "sort_az": {
        "en": "A–Z", "fr": "A–Z", "de": "A–Z", "es": "A–Z", "pt": "A–Z", "ru": "А–Я",
    },
    "presentation": {
        "en": "grouped", "fr": "présentation", "de": "Ansicht", "es": "vista", "pt": "apresentação", "ru": "вид",
    },
    "by_retreat": {
        "en": "by retreat", "fr": "par retraite", "de": "nach Retreat", "es": "por retiro", "pt": "por retiro", "ru": "по ретритам",
    },
    "by_date": {
        "en": "by date", "fr": "par date", "de": "nach Datum", "es": "por fecha", "pt": "por data", "ru": "по дате",
    },
    "standalone_talks": {
        "en": "individual talks", "fr": "autres causeries", "de": "einzelne Vorträge", "es": "otras charlas", "pt": "outras palestras", "ru": "отдельные беседы",
    },
    # Curated Dhamma Themes (16)
    "theme_topic_satipatthana": {
        "en": "Satipaṭṭhāna · four foundations",
        "fr": "Satipaṭṭhāna · quatre fondements",
        "de": "Satipaṭṭhāna · vier Grundlagen",
        "es": "Satipaṭṭhāna · cuatro fundamentos",
        "pt": "Satipaṭṭhāna · quatro fundamentos",
        "ru": "Сатипаттхана · четыре основы",
    },
    "theme_topic_satipatthana_sub": {
        "en": "body, feeling tones, mind and dhammas",
        "fr": "corps, tonalités de ressenti, esprit et phénomènes",
        "de": "Körper, Gefühlstöne, Geist und Dhammas",
        "es": "cuerpo, tonos de sensación, mente y dhammas",
        "pt": "corpo, tonalidades sensoriais, mente e dhammas",
        "ru": "тело, чувства, ум и феномены",
    },
    "theme_topic_metta": {
        "en": "Mettā & Brahmavihāras",
        "fr": "Mettā & Brahmavihāras",
        "de": "Mettā & Brahmavihāras",
        "es": "Mettā y Brahmavihāras",
        "pt": "Mettā e Brahmavihāras",
        "ru": "Метта и Брахмавихары",
    },
    "theme_topic_metta_sub": {
        "en": "loving-kindness, compassion, appreciative joy, equanimity",
        "fr": "bienveillance, compassion, joie sympathique, équanimité",
        "de": "liebende Güte, Mitgefühl, Mitfreude, Gleichmut",
        "es": "bondad amorosa, compasión, alegría empática, ecuanimidad",
        "pt": "bondade amorosa, compaixão, alegria altruísta, equanimidade",
        "ru": "любящая доброта, сострадание, сорадование, невозмутимость",
    },
    "theme_topic_jhana": {
        "en": "Jhānas & Samādhi",
        "fr": "Jhānas & Samādhi",
        "de": "Jhānas & Samādhi",
        "es": "Jhānas y Samādhi",
        "pt": "Jhānas e Samādhi",
        "ru": "Джханы и Самадхи",
    },
    "theme_topic_jhana_sub": {
        "en": "unification, tranquillity, meditative absorptions",
        "fr": "unification, calme mental, absorptions méditatives",
        "de": "Sammlung, Ruhe, meditative Vertiefungen",
        "es": "unificación, calma, absorciones meditativas",
        "pt": "unificação, serenidade, absorções meditativas",
        "ru": "собранность, покой, медитативные погружения",
    },
    "theme_topic_breath": {
        "en": "Ānāpānasati · mindfulness of breathing",
        "fr": "Ānāpānasati · attention au souffle",
        "de": "Ānāpānasati · Achtsamkeit auf den Atem",
        "es": "Ānāpānasati · atención a la respiración",
        "pt": "Ānāpānasati · atenção à respiração",
        "ru": "Анапанасати · осознанность к дыханию",
    },
    "theme_topic_breath_sub": {
        "en": "the breath as anchor and path to insight",
        "fr": "la respiration comme ancrage et voie de vision pénétrante",
        "de": "der Atem als Anker und Weg zur Einsicht",
        "es": "la respiración como ancla y vía de comprensión",
        "pt": "a respiração como âncora e caminho de visão clara",
        "ru": "дыхание как опора и путь прозрения",
    },
    "theme_topic_vipassana": {
        "en": "Vipassanā · three characteristics",
        "fr": "Vipassanā · trois caractéristiques",
        "de": "Vipassanā · drei Daseinsmerkmale",
        "es": "Vipassanā · tres características",
        "pt": "Vipassanā · três características",
        "ru": "Випассана · три характеристики",
    },
    "theme_topic_vipassana_sub": {
        "en": "impermanence (anicca), dukkha and not-self (anattā)",
        "fr": "impermanence (anicca), dukkha et non-soi (anattā)",
        "de": "Vergänglichkeit (anicca), Dukkha und Nicht-Selbst (anattā)",
        "es": "impermanencia (anicca), dukkha y no-yo (anattā)",
        "pt": "impermanência (anicca), dukkha e não-eu (anattā)",
        "ru": "непостоянство (аничча), дуккха и безличность (анатта)",
    },
    "theme_topic_sunnata": {
        "en": "Suññatā · emptiness & fabrication",
        "fr": "Suññatā · vacuité & fabrication",
        "de": "Suññatā · Leerheit & Bedingtheit",
        "es": "Suññatā · vacuidad y fabricación",
        "pt": "Suññatā · vacuidade e fabricação",
        "ru": "Суньята · пустотность и конструирование",
    },
    "theme_topic_sunnata_sub": {
        "en": "perception, signless liberation and ways of looking that free",
        "fr": "perception, déconstruction et regards qui libèrent",
        "de": "Wahrnehmung, Zeichenlosigkeit und befreiende Sichtweisen",
        "es": "percepción, liberación sin signos y miradas que liberan",
        "pt": "perceção, libertação sem sinais e olhares que libertam",
        "ru": "восприятие, беспризнаковое освобождение и освобождающий взгляд",
    },
    "theme_topic_nibbana": {
        "en": "Nibbāna, the Unconditioned & cessation",
        "fr": "Nibbāna, l'inconditionné & la cessation",
        "de": "Nibbāna, das Unbedingte & das Erlöschen",
        "es": "Nibbāna, lo incondicionado y el cese",
        "pt": "Nibbāna, o incondicionado e a cessação",
        "ru": "Ниббана, необусловленное и прекращение",
    },
    "theme_topic_nibbana_sub": {
        "en": "unbinding, the deathless (amata), nirodha and stream-entry",
        "fr": "l'extinction de la soif, le sans-mort (amata), nirodha et l'entrée dans le courant",
        "de": "Erlöschen des Durstes, das Todlose (amata), Nirodha und Stromeintritt",
        "es": "extinción de la sed, lo inmortal (amata), nirodha y entrada en la corriente",
        "pt": "extinção da sede, o imortal (amata), nirodha e entrada na corrente",
        "ru": "угасание жажды, бессмертное (амата), ниродха и вступление в поток",
    },
    "theme_topic_dependent": {
        "en": "Paṭiccasamuppāda · dependent origination",
        "fr": "Paṭiccasamuppāda · coproduction conditionnée",
        "de": "Paṭiccasamuppāda · bedingtes Entstehen",
        "es": "Paṭiccasamuppāda · originación dependiente",
        "pt": "Paṭiccasamuppāda · originação dependente",
        "ru": "Патиччасамуппада · взаимозависимое возникновение",
    },
    "theme_topic_dependent_sub": {
        "en": "conditionality, the twelve links and liberation from craving",
        "fr": "conditionnalité, les douze liens et la fin de la saisie",
        "de": "Bedingtheit, die zwölf Glieder und das Ende des Anhaftens",
        "es": "condicionalidad, los doce eslabones y el cese del apego",
        "pt": "condicionalidade, os doze elos e a libertação do apego",
        "ru": "обусловленность, двенадцать звеньев и освобождение от жажды",
    },
    "theme_topic_truths": {
        "en": "Four Noble Truths & Eightfold Path",
        "fr": "Quatre nobles vérités & Octuple sentier",
        "de": "Vier Edle Wahrheiten & Achtfacher Pfad",
        "es": "Cuatro Nobles Verdades y Óctuple Sendero",
        "pt": "Quatro Nobres Verdades e Caminho Óctuplo",
        "ru": "Четыре благородные истины и Восьмеричный путь",
    },
    "theme_topic_truths_sub": {
        "en": "right view, wise intention, right effort and freedom",
        "fr": "vue juste, intention juste, effort juste et délivrance",
        "de": "rechte Sicht, rechte Absicht, rechtes Bemühen und Befreiung",
        "es": "visión recta, intención sabia, esfuerzo recto y liberación",
        "pt": "visão correta, intenção sábia, esforço correto e libertação",
        "ru": "правильное воззрение, намерение, усилие и освобождение",
    },
    "theme_topic_hindrances": {
        "en": "Five hindrances (nīvaraṇa)",
        "fr": "Cinq empêchements (nīvaraṇa)",
        "de": "Fünf Hindernisse (nīvaraṇa)",
        "es": "Cinco obstáculos (nīvaraṇa)",
        "pt": "Cinco obstáculos (nīvaraṇa)",
        "ru": "Пять помех (ниварана)",
    },
    "theme_topic_hindrances_sub": {
        "en": "desire, aversion, sloth, restlessness and doubt",
        "fr": "désir, aversion, torpeur, agitation et doute",
        "de": "Verlangen, Abneigung, Trägheit, Unruhe und Zweifel",
        "es": "deseo, aversión, sopor, agitación y duda",
        "pt": "desejo, aversão, torpor, agitação e dúvida",
        "ru": "чувственное желание, недоброжелательность, вялость, беспокойство и сомнение",
    },
    "theme_topic_bojjhanga": {
        "en": "Seven factors of awakening",
        "fr": "Sept facteurs d'éveil (bojjhaṅga)",
        "de": "Sieben Erwachensfaktoren (bojjhaṅga)",
        "es": "Siete factores del despertar",
        "pt": "Sete fatores do despertar",
        "ru": "Семь факторов пробуждения (боджджханга)",
    },
    "theme_topic_bojjhanga_sub": {
        "en": "mindfulness, investigation, energy, joy, calm, samādhi, equanimity",
        "fr": "attention, investigation, énergie, joie, calme, samādhi, équanimité",
        "de": "Achtsamkeit, Erforschung, Energie, Freude, Ruhe, Samādhi, Gleichmut",
        "es": "atención, investigación, energía, gozo, calma, samādhi, ecuanimidad",
        "pt": "atenção, investigação, energia, alegria, calma, samādhi, equanimidade",
        "ru": "осознанность, исследование, энергия, радость, покой, самадхи, невозмутимость",
    },
    "theme_topic_aggregates": {
        "en": "Aggregates, six senses & four elements",
        "fr": "Cinq agrégats, six sens & quatre éléments",
        "de": "Daseinsgruppen, sechs Sinne & vier Elemente",
        "es": "Cinco agregados, seis sentidos y cuatro elementos",
        "pt": "Cinco agregados, seis sentidos e quatro elementos",
        "ru": "Пять совокупностей, шесть чувств и четыре элемента",
    },
    "theme_topic_aggregates_sub": {
        "en": "khandhas, sense doors (āyatana), nāma-rūpa and dhātu",
        "fr": "khandhas, portes des sens (āyatana), nāma-rūpa et éléments (dhātu)",
        "de": "Khandhas, Sinnestore (āyatana), Nāma-Rūpa und Elemente (dhātu)",
        "es": "khandhas, puertas sensoriales (āyatana), nāma-rūpa y elementos (dhātu)",
        "pt": "khandhas, portas dos sentidos (āyatana), nāma-rūpa e elementos (dhātu)",
        "ru": "кхандхи, сферы чувств (аятана), нама-рупа и элементы (дхату)",
    },
    "theme_topic_indriya": {
        "en": "Five spiritual faculties & ten Pāramīs",
        "fr": "Cinq facultés spirituelles & dix Pāramī",
        "de": "Fünf spirituelle Fähigkeiten & zehn Pāramīs",
        "es": "Cinco facultades espirituales y diez Pāramīs",
        "pt": "Cinco faculdades espirituais e dez Pāramīs",
        "ru": "Пять духовных способностей и десять парами",
    },
    "theme_topic_indriya_sub": {
        "en": "faith (saddhā), energy, mindfulness, samādhi, wisdom and perfections of the heart",
        "fr": "confiance (saddhā), énergie, attention, samādhi, sagesse et perfections du cœur",
        "de": "Vertrauen (saddhā), Energie, Achtsamkeit, Samādhi, Weisheit und Vollkommenheiten",
        "es": "confianza (saddhā), energía, atención, samādhi, sabiduría y perfecciones",
        "pt": "confiança (saddhā), energia, atenção, samādhi, sabedoria e perfeições",
        "ru": "доверие (саддха), энергия, осознанность, самадхи, мудрость и совершенства",
    },
    "theme_topic_suttas": {
        "en": "Suttas & Pāli Canon",
        "fr": "Suttas & Canon pāli",
        "de": "Suttas & Pāli-Kanon",
        "es": "Suttas y Canon pāli",
        "pt": "Suttas e Cânone pāli",
        "ru": "Сутты и Палийский канон",
    },
    "theme_topic_suttas_sub": {
        "en": "Majjhima, Saṃyutta, Dīgha, Aṅguttara Nikāyas & Dhammapada",
        "fr": "Majjhima, Saṃyutta, Dīgha, Aṅguttara Nikāyas & Dhammapada",
        "de": "Majjhima-, Saṃyutta-, Dīgha-, Aṅguttara-Nikāya & Dhammapada",
        "es": "Majjhima, Saṃyutta, Dīgha, Aṅguttara Nikāyas y Dhammapada",
        "pt": "Majjhima, Saṃyutta, Dīgha, Aṅguttara Nikāyas e Dhammapada",
        "ru": "Маджджхима, Саньютта, Дигха, Ангуттара Никаи и Дхаммапада",
    },
    "theme_topic_sila": {
        "en": "Sīla, Kamma, generosity & three refuges",
        "fr": "Sīla, Kamma, générosité & trois refuges",
        "de": "Sīla, Kamma, Großzügigkeit & drei Zufluchten",
        "es": "Sīla, Kamma, generosidad y tres refugios",
        "pt": "Sīla, Kamma, generosidade e três refúgios",
        "ru": "Сила, камма, щедрость и три прибежища",
    },
    "theme_topic_sila_sub": {
        "en": "precepts, wise speech, harmlessness, dāna and Sangha",
        "fr": "préceptes, parole juste, non-nuisance, dāna et Sangha",
        "de": "Übungsregeln, rechte Rede, Nicht-Schaden, Dāna und Sangha",
        "es": "preceptos, habla sabia, no dañar, dāna y Sangha",
        "pt": "preceitos, fala correta, não-violência, dāna e Sangha",
        "ru": "обеты, правильная речь, ненасилие, дана и Сангха",
    },
    "theme_topic_open_awareness": {
        "en": "Open awareness & natural presence",
        "fr": "Conscience ouverte & pure présence",
        "de": "Offenes Gewahrsein & natürliche Präsenz",
        "es": "Conciencia abierta y presencia natural",
        "pt": "Consciência aberta e presença natural",
        "ru": "Открытое осознавание и естественное присутствие",
    },
    "theme_topic_open_awareness_sub": {
        "en": "choiceless awareness, effortless presence and resting in knowing",
        "fr": "attention sans choix, présence sans effort et repos dans la conscience",
        "de": "wahlfreies Gewahrsein, mühelose Präsenz und Ruhen im Wissen",
        "es": "atención sin elección, presencia sin esfuerzo y descanso en el saber",
        "pt": "atenção sem escolha, presença sem esforço e repouso no saber",
        "ru": "безвыборное осознавание, присутствие без усилий и покой в знании",
    },
    "theme_topic_embodiment": {
        "en": "Embodied presence, posture & walking",
        "fr": "Le corps habité, postures & marche méditative",
        "de": "Verkörperte Präsenz, Haltung & Gehmeditation",
        "es": "Cuerpo habitado, postura y meditación caminando",
        "pt": "Corpo habitado, postura e meditação andando",
        "ru": "Телесное присутствие, поза и медитация при ходьбе",
    },
    "theme_topic_embodiment_sub": {
        "en": "somatic grounding, body scan, nervous system and walking practice",
        "fr": "ancrage somatique, balayage corporel, système nerveux et marche",
        "de": "somatische Erdung, Body-Scan, Nervensystem und Gehen",
        "es": "arraigo somático, escaneo corporal, sistema nervioso y caminar",
        "pt": "enraizamento somático, varrimento corporal, sistema nervoso e caminhar",
        "ru": "телесное заземление, сканирование тела, нервная система и ходьба",
    },
    "theme_topic_thoughts": {
        "en": "Thoughts, mental stories & papañca",
        "fr": "Pensées, récits mentaux & prolifération (papañca)",
        "de": "Gedanken, innere Geschichten & Papañca",
        "es": "Pensamientos, relatos mentales y proliferación (papañca)",
        "pt": "Pensamentos, narrativas mentais e proliferação (papañca)",
        "ru": "Мысли, умственные истории и папанча",
    },
    "theme_topic_thoughts_sub": {
        "en": "rumination, inner narratives and stepping out of thought loops",
        "fr": "ruminations, narrations intérieures et liberté face au flux mental",
        "de": "Grübeln, innere Erzählungen und Freiheit vom Gedankenstrom",
        "es": "rumiación, narrativas internas y libertad frente al flujo mental",
        "pt": "ruminação, narrativas internas e liberdade perante o fluxo mental",
        "ru": "руминация, внутренние нарративы и свобода от потока мыслей",
    },
    "theme_topic_letting_go": {
        "en": "Letting go, acceptance & non-clinging",
        "fr": "Lâcher-prise, acceptation & non-agrippement",
        "de": "Loslassen, Annahme & Nicht-Anhaften",
        "es": "Soltar, aceptación y desapego",
        "pt": "Soltar, aceitação e desapego",
        "ru": "Отпускание, принятие и непривязанность",
    },
    "theme_topic_letting_go_sub": {
        "en": "softening craving (taṇhā), releasing control and allowing what is",
        "fr": "desserrer la saisie (taṇhā), cesser la lutte et accueillir ce qui est",
        "de": "Begehren (taṇhā) lösen, Kontrolle loslassen und zulassen, was ist",
        "es": "aflojar el aferramiento (taṇhā), soltar el control y permitir lo que es",
        "pt": "afrouxar o apego (taṇhā), largar o controlo e acolher o que é",
        "ru": "ослабление жажды (танха), отказ от контроля и принятие настоящего",
    },
    "theme_topic_self_compassion": {
        "en": "Self-compassion & the inner critic",
        "fr": "Compassion envers soi & juge intérieur",
        "de": "Selbstmitgefühl & der innere Kritiker",
        "es": "Autocompasión y el crítico interior",
        "pt": "Autocompaixão e o crítico interior",
        "ru": "Самосострадание и внутренний критик",
    },
    "theme_topic_self_compassion_sub": {
        "en": "shame, self-judgment, vulnerability and kindness toward oneself",
        "fr": "honte, autocritique, vulnérabilité et douceur envers soi-même",
        "de": "Scham, Selbstverurteilung, Verletzlichkeit und Güte zu sich selbst",
        "es": "vergüenza, autojuicio, vulnerabilidad y amabilidad hacia uno mismo",
        "pt": "vergonha, autocrítica, vulnerabilidade e gentileza consigo mesmo",
        "ru": "стыд, самоосуждение, уязвимость и доброта к себе",
    },
    "theme_topic_emotions": {
        "en": "Fear, anxiety, anger & reactivity",
        "fr": "Peur, anxiété, colère & réactivité",
        "de": "Angst, Unruhe, Wut & Reaktivität",
        "es": "Miedo, ansiedad, ira y reactividad",
        "pt": "Medo, ansiedade, raiva e reatividade",
        "ru": "Страх, тревога, гнев и реактивность",
    },
    "theme_topic_emotions_sub": {
        "en": "meeting emotional storms, worry and aversion with steadiness",
        "fr": "traverser les tempêtes émotionnelles, l'inquiétude et l'aversion",
        "de": "emotionalen Stürmen, Sorgen und Abneigung mit Ruhe begegnen",
        "es": "atravesar tormentas emocionales, preocupación y aversión con calma",
        "pt": "atravessar tempestades emocionais, inquietação e aversão com firmeza",
        "ru": "встреча с эмоциональными бурями, беспокойством и неприязнью",
    },
    "theme_topic_grief": {
        "en": "Grief, illness, pain, aging & death",
        "fr": "Deuil, maladie, douleur, vieillesse & mort",
        "de": "Trauer, Krankheit, Schmerz, Altern & Tod",
        "es": "Duelo, enfermedad, dolor, vejez y muerte",
        "pt": "Luto, doença, dor, envelhecimento e morte",
        "ru": "Утрата, болезнь, боль, старение и смерть",
    },
    "theme_topic_grief_sub": {
        "en": "loss, chronic pain, fragility of the body and mortality",
        "fr": "perte, douleur chronique, fragilité du corps et finitude",
        "de": "Verlust, chronischer Schmerz, Zerbrechlichkeit und Endlichkeit",
        "es": "pérdida, dolor crónico, fragilidad del cuerpo y finitud",
        "pt": "perda, dor crónica, fragilidade do corpo e finitude",
        "ru": "потеря, хроническая боль, хрупкость тела и смертность",
    },
    "theme_topic_forgiveness": {
        "en": "Forgiveness, reconciliation & healing",
        "fr": "Pardon, réconciliation & guérison du cœur",
        "de": "Vergebung, Versöhnung & Heilung",
        "es": "Perdón, reconciliación y sanación",
        "pt": "Perdão, reconciliação e cura do coração",
        "ru": "Прощение, примирение и исцеление сердца",
    },
    "theme_topic_forgiveness_sub": {
        "en": "trauma, woundedness, resilience and unburdening the heart",
        "fr": "traumatismes, blessures, résilience et apaisement du cœur",
        "de": "Trauma, Verletzungen, Resilienz und Entlastung des Herzens",
        "es": "trauma, heridas, resiliencia y alivio del corazón",
        "pt": "trauma, feridas, resiliência e apaziguamento do coração",
        "ru": "травмы, душевные раны, устойчивость и облегчение сердца",
    },
    "theme_topic_relationships": {
        "en": "Relationships, family & deep listening",
        "fr": "Relations, famille, écoute & personnes difficiles",
        "de": "Beziehungen, Familie & tiefes Zuhören",
        "es": "Relaciones, familia y escucha profunda",
        "pt": "Relações, família e escuta profunda",
        "ru": "Отношения, семья и глубокое слушание",
    },
    "theme_topic_relationships_sub": {
        "en": "intimacy, difficult people, loneliness, community and communication",
        "fr": "intimité, liens difficiles, solitude, communauté et communication",
        "de": "Nähe, schwierige Menschen, Einsamkeit, Gemeinschaft und Dialog",
        "es": "intimidad, vínculos difíciles, soledad, comunidad y comunicación",
        "pt": "intimidade, relações difíceis, solidão, comunidade e comunicação",
        "ru": "близость, трудные люди, одиночество, сообщество и общение",
    },
    "theme_topic_daily": {
        "en": "Daily life, work & modern world",
        "fr": "Vie quotidienne, travail & modernité",
        "de": "Alltag, Arbeit & moderne Welt",
        "es": "Vida cotidiana, trabajo y mundo moderno",
        "pt": "Vida quotidiana, trabalho e mundo moderno",
        "ru": "Повседневная жизнь, работа и современность",
    },
    "theme_topic_daily_sub": {
        "en": "practicing off the cushion amid responsibilities, habits and technology",
        "fr": "pratiquer hors coussin au cœur des responsabilités et du numérique",
        "de": "Praxis außerhalb des Kissens inmitten von Verantwortung und Technik",
        "es": "practicar fuera del cojín entre responsabilidades, hábitos y tecnología",
        "pt": "praticar fora da almofada entre responsabilidades, hábitos e tecnologia",
        "ru": "практика вне подушки среди обязанностей, привычек и технологий",
    },
    "theme_topic_joy": {
        "en": "Joy, gratitude, wonder & well-being",
        "fr": "Joie, gratitude, émerveillement & bonheur",
        "de": "Freude, Dankbarkeit, Staunen & Glück",
        "es": "Alegría, gratitud, asombro y bienestar",
        "pt": "Alegria, gratidão, encantamento e bem-estar",
        "ru": "Радость, благодарность, удивление и счастье",
    },
    "theme_topic_joy_sub": {
        "en": "appreciation, gladdening the mind, contentment and wholesome delight",
        "fr": "appréciation, contentement, réjouir l'esprit et cultiver ce qui nourrit",
        "de": "Wertschätzung, Zufriedenheit und heilsame Freude kultivieren",
        "es": "aprecio, contentamiento, alegrar la mente y cultivar lo nutritivo",
        "pt": "apreciação, contentamento, alegrar a mente e cultivar o que nutre",
        "ru": "признательность, довольство, радование ума и благотворная радость",
    },
    "theme_topic_world": {
        "en": "World in crisis, ecology & engaged Dhamma",
        "fr": "Monde en crise, écologie, climat & engagement",
        "de": "Welt in der Krise, Ökologie & engagierter Dhamma",
        "es": "Mundo en crisis, ecología y Dhamma comprometido",
        "pt": "Mundo em crise, ecologia e Dhamma comprometido",
        "ru": "Мир в кризисе, экология и деятельная Дхамма",
    },
    "theme_topic_world_sub": {
        "en": "climate, Earth, social justice, peace and collective wisdom",
        "fr": "climat, Terre, justice, paix et sagesse collective face aux crises",
        "de": "Klima, Erde, Gerechtigkeit, Frieden und kollektive Weisheit",
        "es": "clima, Tierra, justicia, paz y sabiduría colectiva ante las crisis",
        "pt": "clima, Terra, justiça, paz e sabedoria coletiva perante as crises",
        "ru": "климат, Земля, справедливость, мир и коллективная мудрость",
    },
    "theme_topic_creativity": {
        "en": "Imagination, Soulmaking, beauty & chanting",
        "fr": "Imagination, Soulmaking, beauté & chants",
        "de": "Imagination, Soulmaking, Schönheit & Rezitation",
        "es": "Imaginación, Soulmaking, belleza y cánticos",
        "pt": "Imaginação, Soulmaking, beleza e cânticos",
        "ru": "Воображение, Soulmaking, красота и песнопения",
    },
    "theme_topic_creativity_sub": {
        "en": "poetic sensibility, imaginal practice, archetypes and Pāli chanting",
        "fr": "voie poétique, pratique imaginale, archétypes et chants pāli",
        "de": "poetische Praxis, Archetypen, Schönheit und Pāli-Rezitationen",
        "es": "sensibilidad poética, práctica imaginal, arquetipos y cánticos pāli",
        "pt": "sensibilidade poética, prática imaginal, arquétipos e cânticos pāli",
        "ru": "поэтическое восприятие, имагинальная практика и палийские песнопения",
    },
    "theme_topic_meditations": {
        "en": "Guided meditations",
        "fr": "Méditations guidées",
        "de": "Geführte Meditationen",
        "es": "Meditaciones guiadas",
        "pt": "Meditações guiadas",
        "ru": "Ведомые медитации",
    },
    "theme_topic_meditations_sub": {
        "en": "over 8,500 guided sittings across all languages in the archive",
        "fr": "plus de 8 500 assises guidées en retraite, toutes langues incluses",
        "de": "über 8.500 geführte Sitzungen in allen Sprachen des Archivs",
        "es": "más de 8 500 sesiones guiadas en todos los idiomas del archivo",
        "pt": "mais de 8 500 sessões guiadas em todos os idiomas do arquivo",
        "ru": "более 8 500 ведомых медитаций на всех языках архива",
    },
    "theme_topic_qa": {
        "en": "Questions & answers",
        "fr": "Questions & réponses",
        "de": "Fragen & Antworten",
        "es": "Preguntas y respuestas",
        "pt": "Perguntas e respostas",
        "ru": "Вопросы и ответы",
    },
    "theme_topic_qa_sub": {
        "en": "retreat dialogues and practical clarifications",
        "fr": "dialogues de retraite et éclaircissements pratiques",
        "de": "Retreat-Dialoge und praktische Klärungen",
        "es": "diálogos de retiro y aclaraciones prácticas",
        "pt": "diálogos de retiro e esclarecimentos práticos",
        "ru": "диалоги на ретритах и практические разъяснения",
    },
    # Teacher, Retreat, Center, Collections, Notes, Stars
    "follow_teacher": {
        "en": "follow teacher", "fr": "suivre", "de": "folgen", "es": "seguir", "pt": "seguir", "ru": "подписаться",
    },
    "teacher_followed": {
        "en": "followed ★", "fr": "suivi ★", "de": "gefolgt ★", "es": "seguido ★", "pt": "seguido ★", "ru": "в подписках ★",
    },
    "website": {
        "en": "website", "fr": "site web", "de": "Website", "es": "sitio web", "pt": "site", "ru": "сайт",
    },
    "go_to_teacher": {
        "en": "go to teacher", "fr": "voir l'enseignant", "de": "zur Lehrperson", "es": "ir al maestro", "pt": "ver professor", "ru": "к учителю",
    },
    "go_to_retreat": {
        "en": "open whole retreat", "fr": "ouvrir toute la retraite", "de": "ganzes Retreat öffnen", "es": "abrir todo el retiro", "pt": "abrir todo o retiro", "ru": "открыть весь ретрит",
    },
    "go_to_center": {
        "en": "open center", "fr": "voir le centre", "de": "Zentrum öffnen", "es": "ver el centro", "pt": "ver o centro", "ru": "открыть центр",
    },
    "star": {
        "en": "keep as a favourite", "fr": "garder en favori", "de": "als Favorit merken", "es": "guardar en favoritos", "pt": "guardar nos favoritos", "ru": "в избранное",
    },
    "unstar": {
        "en": "remove from favourites", "fr": "retirer des favoris", "de": "aus Favoriten entfernen", "es": "quitar de favoritos", "pt": "remover dos favoritos", "ru": "убрать из избранного",
    },
    "collections_title": {
        "en": "collections", "fr": "collections", "de": "Sammlungen", "es": "colecciones", "pt": "coleções", "ru": "подборки",
    },
    "add_to_collection": {
        "en": "file in a collection…", "fr": "classer dans une collection…", "de": "in Sammlung einordnen…", "es": "guardar en una colección…", "pt": "guardar numa coleção…", "ru": "добавить в подборку…",
    },
    "collections_hint": {
        "en": "your own folders and listening lists", "fr": "vos dossiers et listes d'écoute", "de": "eigene Ordner und Hörlisten", "es": "tus carpetas y listas de escucha", "pt": "as suas pastas e listas de escuta", "ru": "ваши папки и списки прослушивания",
    },
    "new_collection": {
        "en": "new collection", "fr": "nouvelle collection", "de": "neue Sammlung", "es": "nueva colección", "pt": "nova coleção", "ru": "новая подборка",
    },
    "rename_collection": {
        "en": "rename collection", "fr": "renommer la collection", "de": "Sammlung umbenennen", "es": "renombrar colección", "pt": "mudar nome da coleção", "ru": "переименовать подборку",
    },
    "delete_collection": {
        "en": "delete collection", "fr": "supprimer la collection", "de": "Sammlung löschen", "es": "eliminar colección", "pt": "eliminar coleção", "ru": "удалить подборку",
    },
    "personal_note": {
        "en": "personal note", "fr": "note personnelle", "de": "eigene Notiz", "es": "nota personal", "pt": "nota pessoal", "ru": "личная заметка",
    },
    "personal_notes_list": {
        "en": "annotated talks", "fr": "causeries annotées", "de": "kommentierte Vorträge", "es": "charlas con notas", "pt": "palestras anotadas", "ru": "беседы с заметками",
    },
    "add_note": {
        "en": "add a personal note…", "fr": "ajouter une note personnelle…", "de": "eigene Notiz hinzufügen…", "es": "añadir una nota personal…", "pt": "adicionar nota pessoal…", "ru": "добавить заметку…",
    },
    "edit_note": {
        "en": "edit personal note…", "fr": "modifier la note personnelle…", "de": "Notiz bearbeiten…", "es": "editar nota personal…", "pt": "editar nota pessoal…", "ru": "изменить заметку…",
    },
    "note_hint": {
        "en": "searchable offline alongside talks", "fr": "retrouvée par la recherche hors ligne", "de": "über die Offline-Suche auffindbar", "es": "se incluye en la búsqueda sin conexión", "pt": "incluída na pesquisa offline", "ru": "участвует в офлайн-поиске",
    },
    "empty_favourites": {
        "en": "no favourite yet. tap ☆ in the player or hold any talk to keep it here.",
        "fr": "aucun favori pour l'instant. touchez ☆ dans le lecteur ou maintenez une causerie appuyée pour la garder ici.",
        "de": "noch keine Favoriten. ☆ im Player tippen oder einen Vortrag gedrückt halten.",
        "es": "aún no hay favoritos. toca ☆ en el reproductor o mantén pulsada una charla.",
        "pt": "ainda sem favoritos. toque em ☆ no leitor ou mantenha uma palestra premida.",
        "ru": "избранного пока нет. нажмите ☆ в плеере или удерживайте беседу в списке.",
    },
    "empty_collections": {
        "en": "create collections to group talks by theme, retreat or study plan.",
        "fr": "créez vos collections pour regrouper des causeries par sujet, retraite ou programme d'écoute.",
        "de": "erstelle Sammlungen, um Vorträge nach Thema, Retreat oder Studienplan zu ordnen.",
        "es": "crea colecciones para agrupar charlas por tema, retiro o plan de escucha.",
        "pt": "crie coleções para agrupar palestras por tema, retiro ou plano de estudo.",
        "ru": "создавайте подборки, чтобы группировать беседы по темам или ретритам.",
    },
    "empty_collection_detail": {
        "en": "no talk in this collection yet. add talks from any list or from the player.",
        "fr": "aucune causerie dans cette collection. ajoutez-en depuis n'importe quelle liste ou depuis le lecteur.",
        "de": "noch kein Vortrag in dieser Sammlung. füge Vorträge aus einer Liste oder dem Player hinzu.",
        "es": "esta colección está vacía. añade charlas desde cualquier lista o desde el reproductor.",
        "pt": "nenhuma palestra nesta coleção. adicione a partir de qualquer lista ou do leitor.",
        "ru": "в этой подборке пока нет бесед. добавляйте их из списков или из плеера.",
    },
    "empty_downloaded": {
        "en": "nothing downloaded yet. a downloaded talk plays offline and can be transcribed on the phone.",
        "fr": "aucune causerie sur le téléphone. une causerie téléchargée s'écoute hors ligne et peut être mise par écrit.",
        "de": "noch nichts heruntergeladen. gespeicherte Vorträge laufen offline und lassen sich lokal transkribieren.",
        "es": "nada descargado aún. una charla descargada se escucha sin conexión y puede transcribirse en el teléfono.",
        "pt": "nada transferido ainda. uma palestra guardada ouve-se offline e pode ser transcrita no telemóvel.",
        "ru": "загрузок пока нет. скачанную беседу можно слушать без сети и расшифровывать на телефоне.",
    },
    "empty_transcribed": {
        "en": "no talk written down yet. download a talk, then tap \"write down what is said\" in the player.",
        "fr": "aucune causerie mise par écrit. téléchargez une causerie, puis touchez « mettre par écrit » dans le lecteur.",
        "de": "noch kein Vortrag verschriftlicht. lade einen Vortrag herunter und wähle im Player „verschriftlichen“.",
        "es": "ninguna charla transcrita aún. descarga una charla y toca «transcribir» en el reproductor.",
        "pt": "nenhuma palestra transcrita ainda. transfira uma palestra e toque em «transcrever» no leitor.",
        "ru": "расшифровок пока нет. скачайте беседу и выберите «записать текстом» в плеере.",
    },
    # Dana
    "dana_short": {
        "en": "support (dāna)", "fr": "soutenir (dāna)", "de": "unterstützen (Dāna)", "es": "apoyar (dāna)", "pt": "apoiar (dāna)", "ru": "поддержать (дана)",
    },
    "dana_for": {
        "en": "support %1$s (dāna)", "fr": "soutenir %1$s (dāna)", "de": "%1$s unterstützen (Dāna)", "es": "apoyar a %1$s (dāna)", "pt": "apoiar %1$s (dāna)", "ru": "поддержать %1$s (дана)",
    },
    "dana_player_hint": {
        "en": "freely offered teachings · opens donation page in browser",
        "fr": "enseignements offerts librement · ouvre la page de don dans le navigateur",
        "de": "frei angebotene Belehrungen · öffnet die Spendenseite im Browser",
        "es": "enseñanzas ofrecidas libremente · abre la página de donación en el navegador",
        "pt": "ensinamentos oferecidos livremente · abre a página de doação no navegador",
        "ru": "учения даруются свободно · открывает страницу пожертвований в браузере",
    },
    "dana_dharmaseed": {
        "en": "support Dharma Seed (dāna)", "fr": "soutenir Dharma Seed (dāna)", "de": "Dharma Seed unterstützen (Dāna)", "es": "apoyar a Dharma Seed (dāna)", "pt": "apoiar o Dharma Seed (dāna)", "ru": "поддержать Dharma Seed (дана)",
    },
    "dana_dharmaseed_hint": {
        "en": "501(c)(3) non-profit archive · opens dharmaseed.org in browser",
        "fr": "archive associative à but non lucratif · ouvre dharmaseed.org dans le navigateur",
        "de": "gemeinnütziges Archiv · öffnet dharmaseed.org im Browser",
        "es": "archivo sin ánimo de lucro · abre dharmaseed.org en el navegador",
        "pt": "arquivo sem fins lucrativos · abre dharmaseed.org no navegador",
        "ru": "некоммерческий архив · открывает dharmaseed.org в браузере",
    },
    # Playback & download states
    "download": {
        "en": "download", "fr": "télécharger", "de": "herunterladen", "es": "descargar", "pt": "transferir", "ru": "скачать",
    },
    "downloading": {
        "en": "downloading %d %%", "fr": "téléchargement %d %%", "de": "wird geladen %d %%", "es": "descargando %d %%", "pt": "a transferir %d %%", "ru": "загрузка %d %%",
    },
    "downloading_with_queue": {
        "en": "downloading %1$d %% · %2$d waiting", "fr": "téléchargement %1$d %% · %2$d en attente", "de": "lädt %1$d %% · %2$d wartend", "es": "descargando %1$d %% · %2$d en cola", "pt": "a transferir %1$d %% · %2$d em espera", "ru": "загрузка %1$d %% · %2$d в очереди",
    },
    "download_waiting": {
        "en": "waiting", "fr": "en attente", "de": "wartend", "es": "en espera", "pt": "em espera", "ru": "ожидание",
    },
    "stop_download": {
        "en": "stop the download", "fr": "arrêter le téléchargement", "de": "Download stoppen", "es": "detener la descarga", "pt": "parar a transferência", "ru": "остановить загрузку",
    },
    "wifi_only_waiting": {
        "en": "waiting for wifi", "fr": "en attente du wifi", "de": "wartet auf WLAN", "es": "esperando wifi", "pt": "à espera de wifi", "ru": "ожидание Wi-Fi",
    },
    "remove_from_phone": {
        "en": "remove from the phone", "fr": "retirer du téléphone", "de": "vom Telefon entfernen", "es": "quitar del teléfono", "pt": "remover do telemóvel", "ru": "удалить из памяти",
    },
    "kept_in_list": {
        "en": "marks, notes and transcripts stay", "fr": "favoris, notes et transcriptions restent", "de": "Favoriten, Notizen und Text bleiben erhalten", "es": "favoritos, notas y transcripciones se conservan", "pt": "favoritos, notas e transcrições permanecem", "ru": "избранное, заметки и текст сохраняются",
    },
    "on_the_phone": {
        "en": "on the phone", "fr": "sur le téléphone", "de": "auf dem Telefon", "es": "en el teléfono", "pt": "no telemóvel", "ru": "на телефоне",
    },
    "streaming_hint": {
        "en": "plays online right away, or download for offline & transcription",
        "fr": "s'écoute en ligne tout de suite, ou se garde hors ligne pour transcrire",
        "de": "sofort online hörbar, oder für Offline & Transkription speichern",
        "es": "se escucha en línea al instante, o descárgala para transcribir",
        "pt": "ouve-se já online, ou transfira para ouvir offline e transcrever",
        "ru": "можно слушать онлайн сразу или скачать для офлайна и расшифровки",
    },
    "played": {
        "en": "heard", "fr": "écoutée", "de": "gehört", "es": "escuchada", "pt": "ouvida", "ru": "прослушано",
    },
    "begun": {
        "en": "begun", "fr": "commencée", "de": "begonnen", "es": "empezada", "pt": "iniciada", "ru": "начато",
    },
    "left_to_hear": {
        "en": "%s left", "fr": "il reste %s", "de": "noch %s", "es": "quedan %s", "pt": "faltam %s", "ru": "осталось %s",
    },
    "mark_played": {
        "en": "mark as heard", "fr": "marquer écoutée", "de": "als gehört markieren", "es": "marcar como escuchada", "pt": "marcar como ouvida", "ru": "отметить прослушанной",
    },
    "mark_unplayed": {
        "en": "mark as unheard", "fr": "marquer non écoutée", "de": "als ungehört markieren", "es": "marcar como no escuchada", "pt": "marcar como não ouvida", "ru": "снять отметку прослушивания",
    },
    "share_episode": {
        "en": "share link", "fr": "partager le lien", "de": "Link teilen", "es": "compartir enlace", "pt": "partilhar ligação", "ru": "поделиться ссылкой",
    },
    "save_audio_copy": {
        "en": "save audio copy (MP3)…",
        "fr": "enregistrer une copie audio (MP3)…",
        "de": "Audiokopie speichern (MP3)…",
        "es": "guardar copia de audio (MP3)…",
        "pt": "guardar cópia de áudio (MP3)…",
        "ru": "сохранить копию аудио (MP3)…",
    },
    "share_audio_file": {
        "en": "share audio file…",
        "fr": "partager le fichier audio…",
        "de": "Audiodatei teilen…",
        "es": "compartir archivo de audio…",
        "pt": "partilhar ficheiro de áudio…",
        "ru": "поделиться аудиофайлом…",
    },
    "export_folder_mp3": {
        "en": "export MP3s to a local folder…",
        "fr": "exporter les MP3 dans un dossier local…",
        "de": "MP3s in lokalen Ordner exportieren…",
        "es": "exportar MP3 a una carpeta local…",
        "pt": "exportar MP3 para uma pasta local…",
        "ru": "экспортировать MP3 в локальную папку…",
    },
    "retreat_apps_hint": {
        "en": "for Retreat Player, Retreat Timer or any local player",
        "fr": "pour Retreat Player, Retreat Timer ou tout lecteur local",
        "de": "für Retreat Player, Retreat Timer oder lokale Player",
        "es": "para Retreat Player, Retreat Timer o reproductor local",
        "pt": "para Retreat Player, Retreat Timer ou leitor local",
        "ru": "для Retreat Player, Retreat Timer или локального плеера",
    },
    "retreat_apps_direct_hint": {
        "en": "%1$d MP3 downloaded directly to folder · Retreat Player / Timer",
        "fr": "%1$d MP3 téléchargés dans le dossier · Retreat Player / Timer",
        "de": "%1$d MP3 direkt in Ordner geladen · Retreat Player / Timer",
        "es": "%1$d MP3 descargados en la carpeta · Retreat Player / Timer",
        "pt": "%1$d MP3 transferidos para a pasta · Retreat Player / Timer",
        "ru": "загрузка %1$d MP3 прямо в папку · Retreat Player / Timer",
    },
    "retreat_apps_mixed_hint": {
        "en": "%1$d offline + %2$d downloaded on export · Retreat Player / Timer",
        "fr": "%1$d hors ligne + %2$d téléchargés à l'export · Retreat Player / Timer",
        "de": "%1$d offline + %2$d beim Export geladen · Retreat Player / Timer",
        "es": "%1$d sin conexión + %2$d al exportar · Retreat Player / Timer",
        "pt": "%1$d offline + %2$d ao exportar · Retreat Player / Timer",
        "ru": "%1$d офлайн + %2$d загрузится в папку · Retreat Player / Timer",
    },
    "export_folder_progress": {
        "en": "exporting MP3 %1$d / %2$d (%3$d%%)…",
        "fr": "export MP3 %1$d / %2$d (%3$d %%)…",
        "de": "MP3-Export %1$d / %2$d (%3$d %%)…",
        "es": "exportando MP3 %1$d / %2$d (%3$d %%)…",
        "pt": "a exportar MP3 %1$d / %2$d (%3$d %%)…",
        "ru": "экспорт MP3 %1$d / %2$d (%3$d %%)…",
    },
    "dana_pill_top": {
        "en": "support · dāna ↗",
        "fr": "soutenir · dāna ↗",
        "de": "unterstützen · dāna ↗",
        "es": "apoyar · dāna ↗",
        "pt": "apoiar · dāna ↗",
        "ru": "поддержать · dāna ↗",
    },
    "hero_reader_tagline": {
        "en": "listen, transcribe on-device & read page by page like a book",
        "fr": "écouter, transcrire sur le téléphone et lire page par page",
        "de": "hören, auf dem Gerät transkribieren & seitenweise lesen",
        "es": "escuchar, transcribir en el teléfono y leer página a página",
        "pt": "ouvir, transcrever no telemóvel e ler página a página",
        "ru": "слушать, расшифровывать на телефоне и читать постранично",
    },
    "dana_card_title": {
        "en": "Support Dharma Seed (dāna)  ↗",
        "fr": "Soutenir Dharma Seed (dāna)  ↗",
        "de": "Dharma Seed unterstützen (dāna)  ↗",
        "es": "Apoyar a Dharma Seed (dāna)  ↗",
        "pt": "Apoiar Dharma Seed (dāna)  ↗",
        "ru": "Поддержать Dharma Seed (dāna)  ↗",
    },
    "dana_card_body": {
        "en": "These teachings are offered freely thanks to generosity — support the Dharma Seed team",
        "fr": "Ces enseignements sont offerts librement grâce aux dons — soutenir l'équipe de Dharma Seed",
        "de": "Diese Belehrungen werden dank Spenden frei angeboten — das Dharma-Seed-Team unterstützen",
        "es": "Estas enseñanzas se ofrecen libremente gracias a las donaciones — apoyar al equipo de Dharma Seed",
        "pt": "Estes ensinamentos são oferecidos livremente graças a donativos — apoiar a equipa Dharma Seed",
        "ru": "Эти учения доступны бесплатно благодаря пожертвованиям — поддержать команду Dharma Seed",
    },
    "explore_by_theme": {
        "en": "explore by theme",
        "fr": "explorer par thème",
        "de": "nach Themen entdecken",
        "es": "explorar por tema",
        "pt": "explorar por tema",
        "ru": "исследовать по темам",
    },
    "explore_by_theme_sub": {
        "en": "%1$d subjects · %2$d from the Canon & %3$d from the talks",
        "fr": "%1$d sujets · %2$d du Canon & %3$d émergeant des causeries",
        "de": "%1$d Themen · %2$d aus dem Kanon & %3$d aus den Vorträgen",
        "es": "%1$d temas · %2$d del Canon y %3$d de las charlas",
        "pt": "%1$d temas · %2$d do Cânone e %3$d das palestras",
        "ru": "%1$d тем · %2$d из Канона и %3$d из бесед",
    },
    "filter_themes_hint": {
        "en": "filter the %1$d themes…",
        "fr": "filtrer les %1$d sujets…",
        "de": "die %1$d Themen filtern…",
        "es": "filtrar los %1$d temas…",
        "pt": "filtrar os %1$d temas…",
        "ru": "фильтр по %1$d темам…",
    },
    "latest_talks_door": {
        "en": "latest talks",
        "fr": "dernières causeries",
        "de": "neueste Vorträge",
        "es": "últimas charlas",
        "pt": "últimas palestras",
        "ru": "последние беседы",
    },
    "latest_talks_door_sub": {
        "en": "the newest recordings published on Dharma Seed",
        "fr": "les enregistrements les plus récents sur Dharma Seed",
        "de": "die neuesten Aufnahmen auf Dharma Seed",
        "es": "las grabaciones más recientes en Dharma Seed",
        "pt": "as gravações mais recentes no Dharma Seed",
        "ru": "самые свежие записи на Dharma Seed",
    },
    "retreats_door_sub": {
        "en": "complete retreats and meditation centres",
        "fr": "retraites complètes et centres de méditation",
        "de": "vollständige Retreats und Meditationszentren",
        "es": "retiros completos y centros de meditación",
        "pt": "retiros completos e centros de meditação",
        "ru": "полные ретриты и центры медитации",
    },
    "read_transcribed_door": {
        "en": "read my transcribed talks",
        "fr": "lire mes causeries transcrites",
        "de": "meine transkribierten Vorträge lesen",
        "es": "leer mis charlas transcritas",
        "pt": "ler as minhas palestras transcritas",
        "ru": "читать расшифрованные беседы",
    },
    "auto_update_catalog": {
        "en": "automatic catalogue refresh",
        "fr": "mise à jour automatique du catalogue",
        "de": "automatische Katalog-Aktualisierung",
        "es": "actualización automática del catálogo",
        "pt": "atualização automática do catálogo",
        "ru": "автообновление каталога",
    },
    "auto_update_catalog_hint": {
        "en": "silent daily check in the background when online",
        "fr": "vérification silencieuse en arrière-plan une fois par jour",
        "de": "stille tägliche Prüfung im Hintergrund bei Internetverbindung",
        "es": "comprobación silenciosa diaria en segundo plano",
        "pt": "verificação silenciosa diária em segundo plano",
        "ru": "тихая ежедневная проверка в фоне при наличии сети",
    },
    "local_models_section_hint": {
        "en": "On-device Whisper speech models (downloaded on first transcription with automatic fallback mirrors, shared across Reader's apps, or imported from a local .bin / .gguf file):",
        "fr": "Modèles vocaux Whisper sur le téléphone (téléchargés à la première transcription avec miroirs de secours, partagés entre les apps Reader's, ou importés depuis un fichier .bin / .gguf local) :",
        "de": "Lokale Whisper-Sprachmodelle (beim ersten Transkribieren mit Ausweichspiegeln geladen, zwischen Reader's-Apps geteilt oder als lokale .bin/.gguf-Datei importiert):",
        "es": "Modelos de voz Whisper en el teléfono (descargados al transcribir con espejos de respaldo, compartidos entre apps Reader's o importados desde un archivo .bin / .gguf local):",
        "pt": "Modelos de voz Whisper no telemóvel (transferidos na primeira transcrição com espelhos de reserva, partilhados entre apps Reader's ou importados de um ficheiro .bin / .gguf local):",
        "ru": "Локальные речевые модели Whisper (загружаются с резервных зеркал, общие для приложений Reader's, либо импортируются из локального файла .bin / .gguf):",
    },
    "import_local_model": {
        "en": "import a local model file (.bin / .gguf)…",
        "fr": "importer un fichier modèle local (.bin / .gguf)…",
        "de": "lokale Modelldatei importieren (.bin / .gguf)…",
        "es": "importar un archivo de modelo local (.bin / .gguf)…",
        "pt": "importar um ficheiro de modelo local (.bin / .gguf)…",
        "ru": "импортировать локальный файл модели (.bin / .gguf)…",
    },
    "importing_local_model": {
        "en": "importing model file…",
        "fr": "import du modèle en cours…",
        "de": "Modelldatei wird importiert…",
        "es": "importando archivo de modelo…",
        "pt": "a importar ficheiro de modelo…",
        "ru": "импорт файла модели…",
    },
    "import_local_model_hint": {
        "en": "installs Whisper, Qwen or Gemma offline from an archived copy",
        "fr": "installe Whisper, Qwen ou Gemma hors réseau depuis une copie archivée",
        "de": "installiert Whisper, Qwen oder Gemma offline aus einer lokalen Kopie",
        "es": "instala Whisper, Qwen o Gemma sin red desde una copia archivada",
        "pt": "instala Whisper, Qwen ou Gemma offline a partir de uma cópia guardada",
        "ru": "устанавливает Whisper, Qwen или Gemma офлайн из сохранённой копии",
    },
    "model_shared_from": {
        "en": "shared by %1$s",
        "fr": "partagé par %1$s",
        "de": "geteilt von %1$s",
        "es": "compartido por %1$s",
        "pt": "partilhado por %1$s",
        "ru": "доступна из %1$s",
    },
    "model_installed_tap_remove": {
        "en": "installed on this phone · tap to delete",
        "fr": "installé sur ce téléphone · toucher pour supprimer",
        "de": "auf diesem Telefon installiert · zum Löschen tippen",
        "es": "instalado en este teléfono · tocar para eliminar",
        "pt": "instalado neste telemóvel · tocar para apagar",
        "ru": "установлена на телефоне · коснитесь для удаления",
    },
    "model_on_demand_mirrors": {
        "en": "fetched on first use (with fallback mirrors)",
        "fr": "récupéré au premier usage (avec miroirs de secours)",
        "de": "beim ersten Gebrauch geladen (mit Ausweichspiegeln)",
        "es": "se descarga en el primer uso (con espejos de respaldo)",
        "pt": "transferido no primeiro uso (com espelhos de reserva)",
        "ru": "загружается при первом запуске (с резервными зеркалами)",
    },
    "remove_local_model": {
        "en": "delete model file from this app",
        "fr": "supprimer ce modèle du stockage de l'app",
        "de": "Modelldatei aus dieser App löschen",
        "es": "eliminar este modelo del almacenamiento de la app",
        "pt": "apagar este modelo do armazenamento da app",
        "ru": "удалить файл модели из памяти приложения",
    },
    "local_model_imported": {
        "en": "model imported: %1$s",
        "fr": "modèle importé : %1$s",
        "de": "Modell importiert: %1$s",
        "es": "modelo importado: %1$s",
        "pt": "modelo importado: %1$s",
        "ru": "модель импортирована: %1$s",
    },
    "local_model_unrecognised": {
        "en": "unrecognised model file (expected a complete Whisper .bin or Qwen/Gemma .gguf)",
        "fr": "fichier non reconnu (attendu : modèle Whisper .bin ou Qwen/Gemma .gguf complet)",
        "de": "Modelldatei nicht erkannt (vollständige Whisper-.bin oder Qwen/Gemma-.gguf erwartet)",
        "es": "archivo no reconocido (se esperaba un modelo Whisper .bin o Qwen/Gemma .gguf completo)",
        "pt": "ficheiro não reconhecido (esperado modelo Whisper .bin ou Qwen/Gemma .gguf completo)",
        "ru": "файл не распознан (ожидается полная модель Whisper .bin или Qwen/Gemma .gguf)",
    },
    "share_collection": {
        "en": "share this collection…",
        "fr": "partager cette collection…",
        "de": "diese Sammlung teilen…",
        "es": "compartir esta colección…",
        "pt": "partilhar esta coleção…",
        "ru": "поделиться этой подборкой…",
    },
    "share_favourites": {
        "en": "share my favourites…",
        "fr": "partager mes favoris…",
        "de": "meine Favoriten teilen…",
        "es": "compartir mis favoritos…",
        "pt": "partilhar os meus favoritos…",
        "ru": "поделиться избранным…",
    },
    "share_for_users_hint": {
        "en": "message, link or file for another Reader's Dharma user",
        "fr": "par message, lien ou fichier pour un autre utilisateur de l'app",
        "de": "als Nachricht, Link oder Datei für andere App-Nutzer",
        "es": "por mensaje, enlace o archivo para otro usuario de la app",
        "pt": "por mensagem, ligação ou ficheiro para outro utilizador da app",
        "ru": "сообщением, ссылкой или файлом для другого пользователя",
    },
    "import_selection": {
        "en": "import a shared collection or favourites…",
        "fr": "importer une collection ou des favoris…",
        "de": "geteilte Sammlung oder Favoriten importieren…",
        "es": "importar colección o favoritos compartidos…",
        "pt": "importar coleção ou favoritos partilhados…",
        "ru": "импортировать подборку или избранное…",
    },
    "import_selection_hint": {
        "en": "from a copied message/link or a .json file",
        "fr": "depuis un message/lien copié ou un fichier .json",
        "de": "aus kopierter Nachricht/Link oder .json-Datei",
        "es": "desde un mensaje/enlace copiado o archivo .json",
        "pt": "a partir de mensagem/ligação copiada ou ficheiro .json",
        "ru": "из скопированного сообщения/ссылки или файла .json",
    },
    "share_selection_message": {
        "en": "share as message & link…",
        "fr": "partager par message et lien…",
        "de": "als Nachricht & Link teilen…",
        "es": "compartir como mensaje y enlace…",
        "pt": "partilhar como mensagem e ligação…",
        "ru": "поделиться сообщением и ссылкой…",
    },
    "share_selection_message_sub": {
        "en": "for Signal, WhatsApp, Telegram, SMS or e-mail",
        "fr": "pour Signal, WhatsApp, Telegram, SMS ou courriel",
        "de": "für Signal, WhatsApp, Telegram, SMS oder E-Mail",
        "es": "para Signal, WhatsApp, Telegram, SMS o correo",
        "pt": "para Signal, WhatsApp, Telegram, SMS ou e-mail",
        "ru": "для Signal, WhatsApp, Telegram, SMS или почты",
    },
    "share_selection_file": {
        "en": "save & share as file (.json)…",
        "fr": "enregistrer et partager un fichier (.json)…",
        "de": "als Datei speichern & teilen (.json)…",
        "es": "guardar y compartir archivo (.json)…",
        "pt": "guardar e partilhar ficheiro (.json)…",
        "ru": "сохранить и отправить файл (.json)…",
    },
    "import_from_clipboard": {
        "en": "paste copied selection",
        "fr": "coller la sélection copiée",
        "de": "kopierte Auswahl einfügen",
        "es": "pegar la selección copiada",
        "pt": "colar a seleção copiada",
        "ru": "вставить скопированную подборку",
    },
    "import_from_file": {
        "en": "choose a file…",
        "fr": "choisir un fichier…",
        "de": "Datei auswählen…",
        "es": "elegir un archivo…",
        "pt": "escolher um ficheiro…",
        "ru": "выбрать файл…",
    },
    "import_as_collection": {
        "en": "import as collection \"%1$s\"",
        "fr": "importer comme collection « %1$s »",
        "de": "als Sammlung „%1$s“ importieren",
        "es": "importar como colección «%1$s»",
        "pt": "importar como coleção «%1$s»",
        "ru": "импортировать как подборку «%1$s»",
    },
    "import_into_favourites": {
        "en": "add directly to my favourites (★)",
        "fr": "ajouter directement à mes favoris (★)",
        "de": "direkt zu meinen Favoriten hinzufügen (★)",
        "es": "añadir directamente a mis favoritos (★)",
        "pt": "adicionar diretamente aos meus favoritos (★)",
        "ru": "добавить прямо в моё избранное (★)",
    },
    "shared_favourites_default": {
        "en": "Shared favourites",
        "fr": "Favoris partagés",
        "de": "Geteilte Favoriten",
        "es": "Favoritos compartidos",
        "pt": "Favoritos partilhados",
        "ru": "Общее избранное",
    },
    "imported_collection_default": {
        "en": "Shared collection",
        "fr": "Collection partagée",
        "de": "Geteilte Sammlung",
        "es": "Colección compartida",
        "pt": "Coleção partilhada",
        "ru": "Общая подборка",
    },
    "shared_selection_import_line": {
        "en": "Open in Reader's Dharma:",
        "fr": "Ouvrir dans Reader's Dharma :",
        "de": "In Reader's Dharma öffnen:",
        "es": "Abrir en Reader's Dharma:",
        "pt": "Abrir no Reader's Dharma:",
        "ru": "Открыть в Reader's Dharma:",
    },
    "selection_unreadable": {
        "en": "no shared collection or favourites found in that file",
        "fr": "aucune collection ou sélection de favoris reconnue dans ce fichier",
        "de": "keine geteilte Sammlung oder Favoriten in dieser Datei erkannt",
        "es": "no se encontró ninguna colección o favoritos en ese archivo",
        "pt": "nenhuma coleção ou favoritos reconhecidos nesse ficheiro",
        "ru": "в этом файле не найдено подборки или избранного",
    },
    "uninterrupted_playback": {
        "en": "uninterrupted playback (retreat)",
        "fr": "écoute ininterrompue (retraite)",
        "de": "unterbrechungsfreie Wiedergabe (Retreat)",
        "es": "escucha ininterrumpida (retiro)",
        "pt": "escuta ininterrupta (retiro)",
        "ru": "непрерывное воспроизведение (ретрит)",
    },
    "uninterrupted_playback_hint": {
        "en": "notifications never cut audio; when on, blocks other apps too except calls",
        "fr": "les notifications ne coupent jamais la voix ; actif, ignore aussi les autres apps hors appels",
        "de": "Benachrichtigungen unterbrechen nie; wenn aktiv, blockiert es auch andere Apps außer Anrufen",
        "es": "las notificaciones nunca cortan la voz; activo, ignora otras apps salvo llamadas",
        "pt": "as notificações nunca cortam a voz; ativo, ignora outras apps exceto chamadas",
        "ru": "уведомления никогда не прерывают звук; если включено, блокирует и другие приложения кроме звонков",
    },
    "read_on": {
        "en": "read on…", "fr": "lire la suite…", "de": "weiterlesen…", "es": "leer más…", "pt": "ler mais…", "ru": "читать далее…",
    },
    "chapters": {
        "en": "chapters", "fr": "chapitres", "de": "Kapitel", "es": "capítulos", "pt": "capítulos", "ru": "главы",
    },
    "chapters_of": {
        "en": "%d chapters", "fr": "%d chapitres", "de": "%d Kapitel", "es": "%d capítulos", "pt": "%d capítulos", "ru": "глав: %d",
    },
    "next_chapter": {
        "en": "next chapter", "fr": "chapitre suivant", "de": "nächstes Kapitel", "es": "siguiente capítulo", "pt": "próximo capítulo", "ru": "следующая глава",
    },
    "cant_open": {
        "en": "that talk could not be played", "fr": "cette causerie n'a pas pu être lue", "de": "dieser Vortrag konnte nicht abgespielt werden", "es": "no se pudo reproducir esta charla", "pt": "não foi possível reproduzir esta palestra", "ru": "не удалось воспроизвести беседу",
    },
    # Speech: Transcription, Paginated Reader, Summary, Translation
    "channel_downloads": {
        "en": "downloads", "fr": "téléchargements", "de": "Downloads", "es": "descargas", "pt": "transferências", "ru": "загрузки",
    },
    "channel_transcription": {
        "en": "transcription", "fr": "transcription", "de": "Transkription", "es": "transcripción", "pt": "transcrição", "ru": "расшифровка",
    },
    "channel_catalog_sync": {
        "en": "catalogue update", "fr": "mise à jour du catalogue", "de": "Katalog-Aktualisierung", "es": "actualización del catálogo", "pt": "atualização do catálogo", "ru": "обновление каталога",
    },
    "transcribed_talks": {
        "en": "written down", "fr": "mises par écrit", "de": "verschriftlicht", "es": "transcritas", "pt": "transcritas", "ru": "расшифрованные",
    },
    "phase_model": {
        "en": "fetching the model %d %%", "fr": "récupération du modèle %d %%", "de": "Modell wird geladen %d %%", "es": "descargando modelo %d %%", "pt": "a obter o modelo %d %%", "ru": "загрузка модели %d %%",
    },
    "phase_language": {
        "en": "listening for the language spoken…", "fr": "écoute de la langue parlée…", "de": "gesprochene Sprache wird erkannt…", "es": "escuchando el idioma hablado…", "pt": "a identificar o idioma falado…", "ru": "определение языка речи…",
    },
    "phase_transcribe": {
        "en": "writing it down %d %%", "fr": "mise par écrit %d %%", "de": "wird verschriftlicht %d %%", "es": "transcribiendo %d %%", "pt": "a transcrever %d %%", "ru": "расшифровка %d %%",
    },
    "phase_summary": {
        "en": "writing the main points %d %%", "fr": "rédaction des points principaux %d %%", "de": "Hauptpunkte werden verfasst %d %%", "es": "redactando puntos principales %d %%", "pt": "a redigir pontos principais %d %%", "ru": "составление тезисов %d %%",
    },
    "phase_translate": {
        "en": "translating %d %%", "fr": "traduction %d %%", "de": "wird übersetzt %d %%", "es": "traduciendo %d %%", "pt": "a traduzir %d %%", "ru": "перевод %d %%",
    },
    "still": {
        "en": "%s left", "fr": "encore %s", "de": "noch %s", "es": "quedan %s", "pt": "faltam %s", "ru": "ещё %s",
    },
    "phase_save": {
        "en": "saving…", "fr": "enregistrement…", "de": "wird gespeichert…", "es": "guardando…", "pt": "a guardar…", "ru": "сохранение…",
    },
    "phase_waiting": {
        "en": "waiting", "fr": "en attente", "de": "wartend", "es": "en espera", "pt": "em espera", "ru": "ожидание",
    },
    "stop_transcription": {
        "en": "tap to stop", "fr": "toucher pour arrêter", "de": "tippen zum Stoppen", "es": "tocar para detener", "pt": "tocar para parar", "ru": "нажмите для остановки",
    },
    "transcribe": {
        "en": "write down what is said", "fr": "mettre par écrit", "de": "verschriftlichen", "es": "transcribir la charla", "pt": "transcrever a palestra", "ru": "записать текстом",
    },
    "transcribe_hint": {
        "en": "100% on the phone · private, nothing leaves your device",
        "fr": "100 % sur le téléphone · rien ne quitte l'appareil",
        "de": "100 % lokal auf dem Telefon · nichts verlässt das Gerät",
        "es": "100 % en el teléfono · nada sale del dispositivo",
        "pt": "100 % no telemóvel · nada sai do aparelho",
        "ru": "100 % на телефоне · данные не покидают устройство",
    },
    "transcribe_needs_file": {
        "en": "download the talk first (tap to download)",
        "fr": "télécharger d'abord la causerie (toucher pour lancer)",
        "de": "zuerst herunterladen (tippen zum Starten)",
        "es": "descarga primero la charla (toca para iniciar)",
        "pt": "transfira primeiro a palestra (toque para iniciar)",
        "ru": "сначала скачайте беседу (нажмите для загрузки)",
    },
    "transcribe_again": {
        "en": "write it down again", "fr": "remettre par écrit", "de": "neu verschriftlichen", "es": "volver a transcribir", "pt": "transcrever novamente", "ru": "расшифровать заново",
    },
    "transcript_word": {
        "en": "text", "fr": "texte", "de": "Text", "es": "texto", "pt": "texto", "ru": "текст",
    },
    "read_short": {
        "en": "read", "fr": "lire", "de": "lesen", "es": "leer", "pt": "ler", "ru": "читать",
    },
    "read_paged": {
        "en": "read as a book (paginated)", "fr": "lire en liseuse (paginé)", "de": "als Buch lesen (seitenweise)", "es": "leer como libro (paginado)", "pt": "ler como livro (paginado)", "ru": "читать постранично",
    },
    "read_paged_hint": {
        "en": "clean whole-line pages, comfortable typography",
        "fr": "vraies pages entières, typographie de lecture confortable",
        "de": "ganze Zeilen pro Seite, ruhige Buchtypografie",
        "es": "páginas completas y tipografía cómoda de lectura",
        "pt": "páginas inteiras e tipografia confortável de leitura",
        "ru": "целые строки на странице, книжная типографика",
    },
    "follow_with_sound": {
        "en": "follow along with the sound", "fr": "suivre au fil du son", "de": "beim Hören mitlesen", "es": "seguir con el audio", "pt": "acompanhar com o som", "ru": "следить за голосом",
    },
    "read_text": {
        "en": "follow along with the sound", "fr": "suivre au fil du son", "de": "beim Hören mitlesen", "es": "seguir con el audio", "pt": "acompanhar com o som", "ru": "следить за голосом",
    },
    "read_text_hint": {
        "en": "highlights each passage as it is spoken; tap any line to jump",
        "fr": "surligne la phrase prononcée ; toucher un passage y amène le son",
        "de": "hebt die gesprochene Stelle hervor; Antippen springt dorthin",
        "es": "resalta cada frase al hablar; toca una línea para saltar",
        "pt": "destaca a frase falada; toque numa linha para avançar o som",
        "ru": "подсвечивает звучащую фразу; нажатие перематывает звук",
    },
    "read_transcript": {
        "en": "scrollable text (copy passages)", "fr": "texte défilant (copier un passage)", "de": "fortlaufender Text (Absätze kopieren)", "es": "texto continuo (copiar pasajes)", "pt": "texto contínuo (copiar excertos)", "ru": "сплошной текст (копирование)",
    },
    "read_selectable": {
        "en": "scrollable text (copy passages)", "fr": "texte défilant (copier un passage)", "de": "fortlaufender Text (Absätze kopieren)", "es": "texto continuo (copiar pasajes)", "pt": "texto contínuo (copiar excertos)", "ru": "сплошной текст (копирование)",
    },
    "read_transcript_hint": {
        "en": "paragraphs with text selection", "fr": "en paragraphes sélectionnables", "de": "Absätze mit Textauswahl", "es": "párrafos con selección de texto", "pt": "parágrafos com seleção de texto", "ru": "абзацы с выделением текста",
    },
    "reader_larger": {
        "en": "larger text", "fr": "agrandir le texte", "de": "größere Schrift", "es": "texto más grande", "pt": "texto maior", "ru": "крупнее",
    },
    "reader_smaller": {
        "en": "smaller text", "fr": "réduire le texte", "de": "kleinere Schrift", "es": "texto más pequeño", "pt": "texto menor", "ru": "мельче",
    },
    "save_epub": {
        "en": "save as EPUB book…", "fr": "enregistrer en livre EPUB…", "de": "als EPUB-Buch speichern…", "es": "guardar como libro EPUB…", "pt": "guardar como livro EPUB…", "ru": "сохранить как EPUB…",
    },
    "save_txt": {
        "en": "save as .txt file…", "fr": "enregistrer en fichier .txt…", "de": "als .txt-Datei speichern…", "es": "guardar como archivo .txt…", "pt": "guardar como ficheiro .txt…", "ru": "сохранить как .txt…",
    },
    "share_transcript": {
        "en": "share the text", "fr": "partager le texte", "de": "Text teilen", "es": "compartir el texto", "pt": "partilhar o texto", "ru": "поделиться текстом",
    },
    "no_text_yet": {
        "en": "nothing written down yet.", "fr": "rien n'a encore été mis par écrit.", "de": "noch kein Text vorhanden.", "es": "aún no hay texto transcrito.", "pt": "ainda nada foi transcrito.", "ru": "текст ещё не записан.",
    },
    "main_points": {
        "en": "the main points (beta)", "fr": "les points principaux (beta)", "de": "die Hauptpunkte (Beta)", "es": "puntos principales (beta)", "pt": "pontos principais (beta)", "ru": "основные мысли (бета)",
    },
    "points_heading": {
        "en": "MAIN POINTS", "fr": "POINTS PRINCIPAUX", "de": "HAUPTPUNKTE", "es": "PUNTOS PRINCIPALES", "pt": "PONTOS PRINCIPAIS", "ru": "ОСНОВНЫЕ МЫСЛИ",
    },
    "open_points_hint": {
        "en": "theme and key ideas of the talk", "fr": "thème et idées clés de la causerie", "de": "Thema und Kerngedanken des Vortrags", "es": "tema e ideas clave de la charla", "pt": "tema e ideias-chave da palestra", "ru": "тема и ключевые мысли беседы",
    },
    "rewrite_points": {
        "en": "write the main points again", "fr": "réécrire les points principaux", "de": "Hauptpunkte neu verfassen", "es": "reescribir los puntos principales", "pt": "reescrever os pontos principais", "ru": "переписать основные мысли",
    },
    "summary_hint": {
        "en": "written locally on the phone from the transcript", "fr": "rédigés sur le téléphone à partir de la transcription", "de": "lokal auf dem Telefon aus dem Text erstellt", "es": "redactados en el teléfono a partir del texto", "pt": "redigidos no telemóvel a partir da transcrição", "ru": "составляются локально на телефоне",
    },
    "summary_needs_memory": {
        "en": "needs a phone of 6 GB; this one has %d", "fr": "demande un téléphone de 6 Go ; celui-ci en a %d", "de": "erfordert 6 GB RAM; dieses Gerät hat %d", "es": "requiere un teléfono de 6 GB; este tiene %d", "pt": "requer um telemóvel de 6 GB; este tem %d", "ru": "нужно 6 ГБ памяти; на устройстве %d",
    },
    "summary_failed": {
        "en": "could not write the main points for this transcript", "fr": "impossible de dégager les points principaux", "de": "Hauptpunkte konnten nicht erstellt werden", "es": "no se pudieron redactar los puntos principales", "pt": "não foi possível redigir os pontos principais", "ru": "не удалось составить основные мысли",
    },
    "translation": {
        "en": "translation", "fr": "traduction", "de": "Übersetzung", "es": "traducción", "pt": "tradução", "ru": "перевод",
    },
    "translate_into": {
        "en": "translate into %s", "fr": "traduire en %s", "de": "ins %s übersetzen", "es": "traducir al %s", "pt": "traduzir para %s", "ru": "перевести на %s",
    },
    "translate_hint": {
        "en": "on the phone, from the transcript above", "fr": "sur le téléphone, à partir de la transcription", "de": "lokal auf dem Telefon aus dem Text oben", "es": "en el teléfono, a partir del texto transcrito", "pt": "no telemóvel, a partir da transcrição", "ru": "локально на телефоне по тексту выше",
    },
    "translate_needs_memory": {
        "en": "needs a phone of 8 GB; this one has %d", "fr": "demande un téléphone de 8 Go ; celui-ci en a %d", "de": "erfordert 8 GB RAM; dieses Gerät hat %d", "es": "requiere un teléfono de 8 GB; este tiene %d", "pt": "requer um telemóvel de 8 GB; este tem %d", "ru": "нужно 8 ГБ памяти; на устройстве %d",
    },
    "model_not_yet": {
        "en": "to fetch", "fr": "à récupérer", "de": "noch zu laden", "es": "por descargar", "pt": "a obter", "ru": "нужно скачать",
    },
    "model_not_here": {
        "en": "the model is not on the phone", "fr": "le modèle n'est pas sur le téléphone", "de": "das Modell ist nicht auf dem Telefon", "es": "el modelo no está en el teléfono", "pt": "o modelo não está no telemóvel", "ru": "модель отсутствует на телефоне",
    },
    "recommended": {
        "en": "recommended", "fr": "recommandé", "de": "empfohlen", "es": "recomendado", "pt": "recomendado", "ru": "рекомендуется",
    },
    "quality_normal": {
        "en": "ordinary", "fr": "ordinaire", "de": "normal", "es": "normal", "pt": "normal", "ru": "обычное",
    },
    "quality_high": {
        "en": "careful", "fr": "soignée", "de": "sorgfältig", "es": "cuidada", "pt": "cuidada", "ru": "высокое",
    },
    "quality_high_hint": {
        "en": "four times slower", "fr": "4 fois plus lente", "de": "viermal langsamer", "es": "cuatro veces más lenta", "pt": "quatro vezes mais lenta", "ru": "в 4 раза медленнее",
    },
    "language": {
        "en": "spoken language", "fr": "langue parlée", "de": "gesprochene Sprache", "es": "idioma hablado", "pt": "idioma falado", "ru": "язык речи",
    },
    "language_auto": {
        "en": "recognised automatically", "fr": "reconnue automatiquement", "de": "automatisch erkannt", "es": "reconocido automáticamente", "pt": "reconhecido automaticamente", "ru": "определяется автоматически",
    },
    "language_last_time": {
        "en": "suggested", "fr": "suggérée", "de": "vorgeschlagen", "es": "sugerido", "pt": "sugerido", "ru": "предложено",
    },
    "language_named": {
        "en": "language: %1$s", "fr": "langue : %1$s", "de": "Sprache: %1$s", "es": "idioma: %1$s", "pt": "idioma: %1$s", "ru": "язык: %1$s",
    },
    "transcribe_lang": {
        "en": "write down · language: %1$s", "fr": "mettre par écrit · langue : %1$s", "de": "verschriftlichen · Sprache: %1$s", "es": "transcribir · idioma: %1$s", "pt": "transcrever · idioma: %1$s", "ru": "записать · язык: %1$s",
    },
    "language_doubt": {
        "en": "Language heard: %1$s. Language chosen: %2$s.",
        "fr": "Langue entendue : %1$s. Langue choisie : %2$s.",
        "de": "Gehörte Sprache: %1$s. Gewählte Sprache: %2$s.",
        "es": "Idioma escuchado: %1$s. Idioma elegido: %2$s.",
        "pt": "Idioma ouvido: %1$s. Idioma escolhido: %2$s.",
        "ru": "Услышанный язык: %1$s. Выбранный язык: %2$s.",
    },
    "language_heard": {
        "en": "language heard: %1$s", "fr": "langue entendue : %1$s", "de": "gehörte Sprache: %1$s", "es": "idioma escuchado: %1$s", "pt": "idioma ouvido: %1$s", "ru": "услышанный язык: %1$s",
    },
    # Catalogue Sync, Settings, Shelf, Themes, Errors
    "update_catalog": {
        "en": "update Dharma Seed catalogue",
        "fr": "mettre à jour le catalogue Dharma Seed",
        "de": "Dharma-Seed-Katalog aktualisieren",
        "es": "actualizar catálogo de Dharma Seed",
        "pt": "atualizar catálogo do Dharma Seed",
        "ru": "обновить каталог Dharma Seed",
    },
    "update_catalog_hint": {
        "en": "fetches new talks from Dharma Seed in a few seconds",
        "fr": "récupère les dernières causeries en quelques secondes",
        "de": "lädt neue Vorträge in wenigen Sekunden",
        "es": "descarga las nuevas charlas en segundos",
        "pt": "obtém novas palestras em poucos segundos",
        "ru": "загружает новые беседы за пару секунд",
    },
    "catalog_stats_line": {
        "en": "%1$d talks · %2$d teachers · edition %3$s",
        "fr": "%1$d causeries · %2$d enseignants · édition %3$s",
        "de": "%1$d Vorträge · %2$d Lehrende · Stand %3$s",
        "es": "%1$d charlas · %2$d maestros · edición %3$s",
        "pt": "%1$d palestras · %2$d professores · edição %3$s",
        "ru": "бесед: %1$d · учителей: %2$d · выпуск %3$s",
    },
    "catalog_already_current": {
        "en": "catalogue is already up to date",
        "fr": "le catalogue est déjà à jour",
        "de": "der Katalog ist bereits aktuell",
        "es": "el catálogo ya está al día",
        "pt": "o catálogo já está atualizado",
        "ru": "каталог уже актуален",
    },
    "sync_phase_teachers": {
        "en": "checking teachers…", "fr": "vérification des enseignants…", "de": "Lehrende werden geprüft…", "es": "comprobando maestros…", "pt": "a verificar professores…", "ru": "проверка учителей…",
    },
    "sync_phase_venues": {
        "en": "checking centers…", "fr": "vérification des centres…", "de": "Zentren werden geprüft…", "es": "comprobando centros…", "pt": "a verificar centros…", "ru": "проверка центров…",
    },
    "sync_phase_retreats": {
        "en": "checking retreats…", "fr": "vérification des retraites…", "de": "Retreats werden geprüft…", "es": "comprobando retiros…", "pt": "a verificar retiros…", "ru": "проверка ретритов…",
    },
    "sync_phase_talks": {
        "en": "fetching new talks…", "fr": "récupération des nouvelles causeries…", "de": "neue Vorträge werden geladen…", "es": "descargando nuevas charlas…", "pt": "a obter novas palestras…", "ru": "загрузка новых бесед…",
    },
    "sync_phase_indexing": {
        "en": "updating search index…", "fr": "mise à jour de l'index de recherche…", "de": "Suchindex wird aktualisiert…", "es": "actualizando índice de búsqueda…", "pt": "a atualizar índice de pesquisa…", "ru": "обновление поискового индекса…",
    },
    "settings": {
        "en": "settings", "fr": "réglages", "de": "Einstellungen", "es": "ajustes", "pt": "definições", "ru": "настройки",
    },
    "opens_on": {
        "en": "opens on", "fr": "s'ouvre sur", "de": "startet mit", "es": "se abre en", "pt": "abre em", "ru": "открывать на",
    },
    "wifi_only": {
        "en": "download on wifi only", "fr": "télécharger en wifi seulement", "de": "nur über WLAN laden", "es": "descargar solo con wifi", "pt": "transferir apenas por wifi", "ru": "скачивать только по Wi-Fi",
    },
    "delete_when_played": {
        "en": "delete audio when heard", "fr": "effacer l'audio une fois écouté", "de": "Audio nach dem Hören löschen", "es": "borrar audio al terminar", "pt": "apagar áudio após ouvir", "ru": "удалять аудио после прослушивания",
    },
    "delete_when_played_hint": {
        "en": "favourites, collections, noted and transcribed talks stay",
        "fr": "sauf favoris, collections, notes et causeries transcrites",
        "de": "außer Favoriten, Sammlungen, Notizen und Transkripten",
        "es": "salvo favoritos, colecciones, notas y charlas transcritas",
        "pt": "exceto favoritos, coleções, notas e palestras transcritas",
        "ru": "кроме избранного, подборок, заметок и расшифровок",
    },
    "hide_short": {
        "en": "hide recordings under 10 minutes", "fr": "masquer les enregistrements < 10 min", "de": "Aufnahmen unter 10 Min. ausblenden", "es": "ocultar grabaciones de menos de 10 min", "pt": "ocultar gravações com menos de 10 min", "ru": "скрывать записи короче 10 минут",
    },
    "hide_short_hint": {
        "en": "favourites, collections and downloads stay",
        "fr": "favoris, collections et téléchargements restent visibles",
        "de": "Favoriten, Sammlungen und Downloads bleiben sichtbar",
        "es": "favoritos, colecciones y descargas se mantienen",
        "pt": "favoritos, coleções e transferências permanecem",
        "ru": "избранное, подборки и загрузки остаются",
    },
    "backup_hint": {
        "en": "Save or restore your favourites, collections, personal notes, followed teachers, keywords and listening positions in one file.",
        "fr": "Sauvegardez ou restaurez vos favoris, collections, notes personnelles, enseignants suivis, mots-clés et positions d'écoute en un seul fichier.",
        "de": "Favoriten, Sammlungen, eigene Notizen, gefolgte Lehrende, Stichwörter und Hörpositionen in einer Datei sichern oder wiederherstellen.",
        "es": "Guarda o restaura tus favoritos, colecciones, notas personales, maestros seguidos, palabras clave y posiciones de escucha en un archivo.",
        "pt": "Guarde ou restaure favoritos, coleções, notas pessoais, professores seguidos, palavras-chave e posições de escuta num só ficheiro.",
        "ru": "Сохранение и восстановление избранного, подборок, заметок, подписок на учителей и позиций прослушивания в одном файле.",
    },
    "export_backup": {
        "en": "export backup", "fr": "exporter la sauvegarde", "de": "Sicherung exportieren", "es": "exportar copia de seguridad", "pt": "exportar cópia de segurança", "ru": "экспортировать резервную копию",
    },
    "import_backup": {
        "en": "import backup", "fr": "importer une sauvegarde", "de": "Sicherung importieren", "es": "importar copia de seguridad", "pt": "importar cópia de segurança", "ru": "импортировать резервную копию",
    },
    "export_saved": {
        "en": "saved as %1$s", "fr": "enregistré sous %1$s", "de": "gespeichert als %1$s", "es": "guardado como %1$s", "pt": "guardado como %1$s", "ru": "сохранено как %1$s",
    },
    "share_export": {
        "en": "share this file…", "fr": "partager ce fichier…", "de": "diese Datei teilen…", "es": "compartir este archivo…", "pt": "partilhar este ficheiro…", "ru": "поделиться файлом…",
    },
    "settings_imported": {
        "en": "backup imported", "fr": "sauvegarde importée", "de": "Sicherung importiert", "es": "copia importada", "pt": "cópia importada", "ru": "копия импортирована",
    },
    "settings_unreadable": {
        "en": "that file could not be read", "fr": "ce fichier n'a pas pu être lu", "de": "diese Datei konnte nicht gelesen werden", "es": "no se pudo leer el archivo", "pt": "não foi possível ler o ficheiro", "ru": "не удалось прочитать файл",
    },
    "write_failed": {
        "en": "could not write the file", "fr": "écriture impossible", "de": "Datei konnte nicht geschrieben werden", "es": "no se pudo escribir el archivo", "pt": "não foi possível escrever o ficheiro", "ru": "не удалось записать файл",
    },
    "shelf_hint": {
        "en": "Transcripts for Reader's Books: enter the WebDAV address of its library, username and password, and every transcript made here is sent to « transcriptions » as an EPUB book.",
        "fr": "Transcriptions pour Reader's Books : indiquez l'adresse WebDAV de sa bibliothèque, l'identifiant et le mot de passe, et chaque transcription faite ici sera déposée dans « transcriptions » en livre EPUB.",
        "de": "Transkripte für Reader's Books: WebDAV-Adresse der Bibliothek, Benutzername und Passwort eingeben, dann wird jedes Transkript als EPUB im Ordner „transcriptions“ abgelegt.",
        "es": "Transcripciones para Reader's Books: indica la dirección WebDAV de su biblioteca, usuario y contraseña, y cada transcripción se enviará como libro EPUB a «transcriptions».",
        "pt": "Transcrições para o Reader's Books: indique o endereço WebDAV da biblioteca, utilizador e palavra-passe, e cada transcrição será enviada como livro EPUB para «transcriptions».",
        "ru": "Расшифровки для Reader's Books: укажите адрес WebDAV библиотеки, логин и пароль — каждая расшифровка будет отправляться в папку «transcriptions» в формате EPUB.",
    },
    "shelf_url": {
        "en": "address of the library", "fr": "adresse de la bibliothèque", "de": "Adresse der Bibliothek", "es": "dirección de la biblioteca", "pt": "endereço da biblioteca", "ru": "адрес библиотеки",
    },
    "shelf_username": {
        "en": "username", "fr": "nom d'utilisateur", "de": "Benutzername", "es": "usuario", "pt": "utilizador", "ru": "имя пользователя",
    },
    "shelf_password": {
        "en": "password", "fr": "mot de passe", "de": "Passwort", "es": "contraseña", "pt": "palavra-passe", "ru": "пароль",
    },
    "shelf_import": {
        "en": "import credentials", "fr": "importer les identifiants", "de": "Zugangsdaten importieren", "es": "importar credenciales", "pt": "importar credenciais", "ru": "импортировать учётные данные",
    },
    "shelf_imported": {
        "en": "credentials imported", "fr": "identifiants importés", "de": "Zugangsdaten importiert", "es": "credenciales importadas", "pt": "credenciais importadas", "ru": "учётные данные импортированы",
    },
    "shelf_not_credentials": {
        "en": "not a Reader's credentials file", "fr": "ce n'est pas un fichier d'identifiants Reader's", "de": "keine Reader's-Zugangsdatei", "es": "no es un archivo de credenciales de Reader's", "pt": "não é um ficheiro de credenciais Reader's", "ru": "это не файл учётных данных Reader's",
    },
    "shelf_nothing": {
        "en": "this file names no drive", "fr": "ce fichier ne nomme aucun drive", "de": "diese Datei enthält kein Laufwerk", "es": "este archivo no indica ningún servidor", "pt": "este ficheiro não indica nenhum servidor", "ru": "в файле не указан сервер",
    },
    "shelf_send": {
        "en": "touch to send", "fr": "toucher pour envoyer", "de": "tippen zum Senden", "es": "tocar para enviar", "pt": "tocar para enviar", "ru": "нажмите для отправки",
    },
    "shelf_refused": {
        "en": "the drive refused the login", "fr": "le drive a refusé l'identification", "de": "Anmeldung vom Server abgelehnt", "es": "el servidor rechazó el acceso", "pt": "o servidor recusou o acesso", "ru": "сервер отклонил вход",
    },
    "shelf_failed": {
        "en": "could not send: %1$s", "fr": "envoi impossible : %1$s", "de": "Senden fehlgeschlagen: %1$s", "es": "error al enviar: %1$s", "pt": "falha ao enviar: %1$s", "ru": "ошибка отправки: %1$s",
    },
    # Look & themes
    "colours": {
        "en": "colours", "fr": "couleurs", "de": "Farben", "es": "colores", "pt": "cores", "ru": "цвета",
    },
    "theme_dark": {
        "en": "white on black", "fr": "blanc sur noir", "de": "Weiß auf Schwarz", "es": "blanco sobre negro", "pt": "branco sobre preto", "ru": "белый на чёрном",
    },
    "theme_light": {
        "en": "black on white", "fr": "noir sur blanc", "de": "Schwarz auf Weiß", "es": "negro sobre blanco", "pt": "preto sobre branco", "ru": "чёрный на белом",
    },
    "theme_douceur_system": {
        "en": "gentle parchment & cocoa (auto)",
        "fr": "douceur parchemin & cacao (auto)",
        "de": "Sanftes Pergament & Kakao (Auto)",
        "es": "pergamino y cacao suave (auto)",
        "pt": "pergaminho e cacau suave (auto)",
        "ru": "мягкий пергамент и какао (авто)",
    },
    "theme_douceur_light": {
        "en": "gentle parchment",
        "fr": "parchemin doux",
        "de": "Sanftes Pergament",
        "es": "pergamino suave",
        "pt": "pergaminho suave",
        "ru": "мягкий пергамент",
    },
    "theme_douceur_dark": {
        "en": "cocoa night",
        "fr": "cacao nuit",
        "de": "Kakao Nacht",
        "es": "cacao noche",
        "pt": "cacau noite",
        "ru": "какао ночь",
    },
    "theme_douceur_hint": {
        "en": "default gentle meditative theme",
        "fr": "thème méditatif doux par défaut",
        "de": "sanftes meditatives Standardthema",
        "es": "tema meditativo suave por defecto",
        "pt": "tema meditativo suave predefinido",
        "ru": "мягкая медитативная тема по умолчанию",
    },
    "theme_readers_series": {
        "en": "Reader's series classic ink",
        "fr": "encre classique série Reader's",
        "de": "klassische Tinte der Reader's-Reihe",
        "es": "tinta clásica de la serie Reader's",
        "pt": "tinta clássica da série Reader's",
        "ru": "классические чернила серии Reader's",
    },
    "theme_system": {
        "en": "as the phone", "fr": "comme le téléphone", "de": "wie das Telefon", "es": "como el teléfono", "pt": "como o telemóvel", "ru": "как в системе",
    },
    "theme_bodhi_night": {
        "en": "bodhi night",
        "fr": "bodhi nuit",
        "de": "Bodhi Nacht",
        "es": "bodhi noche",
        "pt": "bodhi noite",
        "ru": "бодхи ночь",
    },
    "theme_bodhi_light": {
        "en": "bodhi light",
        "fr": "bodhi clair",
        "de": "Bodhi Hell",
        "es": "bodhi claro",
        "pt": "bodhi claro",
        "ru": "бодхи светлый",
    },
    "choose_theme_hint": {
        "en": "minimal inks, polished Bodhi themes and Plume palettes",
        "fr": "encres épurées, thèmes Bodhi soignés et palettes Plume",
        "de": "schlichte Tinten, edle Bodhi-Themen und Plume-Paletten",
        "es": "tintas sobrias, temas Bodhi cuidados y paletas Plume",
        "pt": "tintas sóbrias, temas Bodhi cuidados e paletas Plume",
        "ru": "строгие чернила, темы Бодхи и палитры Plume",
    },
    "look_label": {
        "en": "visual style", "fr": "style visuel", "de": "Darstellung", "es": "estilo visual", "pt": "estilo visual", "ru": "оформление",
    },
    "look_auto": {
        "en": "by theme", "fr": "selon le thème", "de": "je nach Thema", "es": "según el tema", "pt": "conforme o tema", "ru": "по теме",
    },
    "look_polished": {
        "en": "polished", "fr": "soigné", "de": "edel", "es": "cuidado", "pt": "cuidado", "ru": "изысканное",
    },
    "look_minimal": {
        "en": "minimal", "fr": "épuré", "de": "schlicht", "es": "sobrio", "pt": "sóbrio", "ru": "строгое",
    },
    "theme_lavande": {
        "en": "lavender", "fr": "lavande", "de": "Lavendel", "es": "lavanda", "pt": "lavanda", "ru": "лаванда",
    },
    "theme_sauge": {
        "en": "sage", "fr": "sauge", "de": "Salbei", "es": "salvia", "pt": "sálvia", "ru": "шалфей",
    },
    "theme_nordique": {
        "en": "nordic", "fr": "nordique", "de": "Nordisch", "es": "nórdico", "pt": "nórdico", "ru": "нордический",
    },
    "theme_terracotta": {
        "en": "terracotta", "fr": "terracotta", "de": "Terrakotta", "es": "terracota", "pt": "terracota", "ru": "терракота",
    },
    "theme_coquette": {
        "en": "coquette", "fr": "coquette", "de": "Kokett", "es": "coqueta", "pt": "coquete", "ru": "кокетка",
    },
    "theme_militante": {
        "en": "activist", "fr": "militante", "de": "Engagiert", "es": "militante", "pt": "militante", "ru": "активист",
    },
    "theme_torride": {
        "en": "sultry", "fr": "torride", "de": "Glut", "es": "tórrido", "pt": "tórrido", "ru": "зной",
    },
    "theme_nature": {
        "en": "nature", "fr": "nature", "de": "Natur", "es": "naturaleza", "pt": "natureza", "ru": "природа",
    },
    "text_size": {
        "en": "text size", "fr": "taille du texte", "de": "Textgröße", "es": "tamaño de texto", "pt": "tamanho do texto", "ru": "размер текста",
    },
    "font": {
        "en": "font", "fr": "police", "de": "Schriftart", "es": "fuente", "pt": "tipo de letra", "ru": "шрифт",
    },
    "font_sans": {
        "en": "sans-serif", "fr": "sans-serif", "de": "Sans-Serif", "es": "sans-serif", "pt": "sans-serif", "ru": "гротеск",
    },
    "font_serif": {
        "en": "serif", "fr": "serif", "de": "Serif", "es": "serif", "pt": "serif", "ru": "антиква",
    },
    "font_mono": {
        "en": "monospace", "fr": "monospace", "de": "Monospace", "es": "monoespaciada", "pt": "monoespaçada", "ru": "моноширинный",
    },
    "haptics": {
        "en": "haptic tick", "fr": "retour haptique", "de": "Vibration", "es": "respuesta háptica", "pt": "resposta tátil", "ru": "виброотклик",
    },
    # Widget, share target & about / CC license
    "share_target": {
        "en": "Open in Reader's Dharma", "fr": "Ouvrir dans Reader's Dharma", "de": "In Reader's Dharma öffnen", "es": "Abrir en Reader's Dharma", "pt": "Abrir no Reader's Dharma", "ru": "Открыть в Reader's Dharma",
    },
    "widget_name": {
        "en": "Reader's Dharma · last played", "fr": "Reader's Dharma · dernière écoute", "de": "Reader's Dharma · zuletzt gehört", "es": "Reader's Dharma · última escucha", "pt": "Reader's Dharma · última escuta", "ru": "Reader's Dharma · последнее",
    },
    "widget_empty": {
        "en": "nothing played yet", "fr": "rien écouté pour l'instant", "de": "noch nichts gehört", "es": "aún no se ha reproducido nada", "pt": "nada ouvido ainda", "ru": "пока ничего не прослушано",
    },
    "widget_desc": {
        "en": "the last talk played, and a button to carry on",
        "fr": "la dernière causerie écoutée, et un bouton pour reprendre",
        "de": "der zuletzt gehörte Vortrag und ein Knopf zum Weiterhören",
        "es": "la última charla escuchada y un botón para continuar",
        "pt": "a última palestra ouvida e um botão para retomar",
        "ru": "последняя беседа и кнопка продолжения",
    },
    "about_short": {
        "en": "independent offline reader & player for Dharma Seed talks",
        "fr": "lecteur et liseuse hors ligne indépendant pour les causeries Dharma Seed",
        "de": "unabhängiger Offline-Hör- und Leseplayer für Dharma-Seed-Vorträge",
        "es": "reproductor y lector independiente para las charlas de Dharma Seed",
        "pt": "leitor independente offline para as palestras do Dharma Seed",
        "ru": "независимый плеер и читалка для бесед архива Dharma Seed",
    },
    "about_license": {
        "en": "Independent application, not affiliated with Dharma Seed. Talks remain the property of their teachers and are offered by Dharma Seed (501(c)(3) non-profit, dharmaseed.org) under Creative Commons CC BY-NC-ND 4.0. Transcription, summaries and translations run entirely on your phone for personal study.",
        "fr": "Application indépendante, non affiliée à Dharma Seed. Les causeries demeurent l'œuvre de leurs enseignants et sont mises à disposition par Dharma Seed (association à but non lucratif 501(c)(3), dharmaseed.org) sous licence Creative Commons CC BY-NC-ND 4.0. La transcription, le résumé et la traduction s'effectuent intégralement sur votre téléphone pour votre étude personnelle.",
        "de": "Unabhängige Anwendung, nicht mit Dharma Seed verbunden. Die Vorträge bleiben Werk der Lehrenden und werden von Dharma Seed (gemeinnützige Organisation 501(c)(3), dharmaseed.org) unter Creative Commons CC BY-NC-ND 4.0 bereitgestellt. Transkription, Zusammenfassung und Übersetzung erfolgen vollständig lokal auf Ihrem Telefon zum persönlichen Studium.",
        "es": "Aplicación independiente, no afiliada a Dharma Seed. Las charlas pertenecen a sus maestros y son ofrecidas por Dharma Seed (organización sin ánimo de lucro 501(c)(3), dharmaseed.org) bajo licencia Creative Commons CC BY-NC-ND 4.0. La transcripción, el resumen y la traducción se realizan íntegramente en tu teléfono para estudio personal.",
        "pt": "Aplicação independente, não afiliada ao Dharma Seed. As palestras pertencem aos seus professores e são disponibilizadas pelo Dharma Seed (organização sem fins lucrativos 501(c)(3), dharmaseed.org) sob licença Creative Commons CC BY-NC-ND 4.0. A transcrição, o resumo e a tradução decorrem integralmente no seu telemóvel para estudo pessoal.",
        "ru": "Независимое приложение, не связанное с Dharma Seed. Беседы принадлежат их учителям и предоставляются некоммерческим архивом Dharma Seed (501(c)(3), dharmaseed.org) по лицензии Creative Commons CC BY-NC-ND 4.0. Расшифровка, тезисы и перевод выполняются полностью локально на вашем устройстве для личного изучения.",
    },
    # Errors
    "error_download_cut": {
        "en": "download cut short — try again to carry on",
        "fr": "téléchargement interrompu — réessayez pour le reprendre",
        "de": "Download unterbrochen — zum Fortsetzen erneut versuchen",
        "es": "descarga interrumpida — inténtalo de nuevo para continuar",
        "pt": "transferência interrompida — tente novamente para retomar",
        "ru": "загрузка прервана — повторите попытку для продолжения",
    },
    "error_no_space": {
        "en": "not enough space: %1$d MB needed",
        "fr": "pas assez de place : %1$d Mo nécessaires",
        "de": "nicht genug Speicherplatz: %1$d MB benötigt",
        "es": "espacio insuficiente: se necesitan %1$d MB",
        "pt": "espaço insuficiente: são necessários %1$d MB",
        "ru": "недостаточно места: требуется %1$d МБ",
    },
    "error_no_audio": {
        "en": "no sound in this file", "fr": "aucun son dans ce fichier", "de": "keine Tonspur in dieser Datei", "es": "no hay audio en este archivo", "pt": "sem som neste ficheiro", "ru": "в файле нет звука",
    },
    "error_download_http": {
        "en": "download refused (HTTP %1$d)", "fr": "téléchargement refusé (HTTP %1$d)", "de": "Download abgelehnt (HTTP %1$d)", "es": "descarga rechazada (HTTP %1$d)", "pt": "transferência recusada (HTTP %1$d)", "ru": "отказ загрузки (HTTP %1$d)",
    },
    "error_server_http": {
        "en": "the server answered with an error (HTTP %1$d)", "fr": "le serveur a répondu par une erreur (HTTP %1$d)", "de": "Serverfehler (HTTP %1$d)", "es": "el servidor respondió con error (HTTP %1$d)", "pt": "o servidor respondeu com erro (HTTP %1$d)", "ru": "ошибка сервера (HTTP %1$d)",
    },
    "error_cannot_create": {
        "en": "could not create %1$s", "fr": "impossible de créer %1$s", "de": "%1$s konnte nicht erstellt werden", "es": "no se pudo crear %1$s", "pt": "não foi possível criar %1$s", "ru": "не удалось создать %1$s",
    },
    "error_download": {
        "en": "download failed: %1$s", "fr": "échec du téléchargement : %1$s", "de": "Download fehlgeschlagen: %1$s", "es": "falló la descarga: %1$s", "pt": "falha na transferência: %1$s", "ru": "ошибка загрузки: %1$s",
    },
    "error_refresh": {
        "en": "update failed: %1$s", "fr": "mise à jour impossible : %1$s", "de": "Aktualisierung fehlgeschlagen: %1$s", "es": "falló la actualización: %1$s", "pt": "falha ao atualizar: %1$s", "ru": "ошибка обновления: %1$s",
    },
    "stopped_by_system": {
        "en": "Android stopped background work for today; try again later",
        "fr": "Android a arrêté le travail en arrière-plan ; réessayez plus tard",
        "de": "Android hat die Hintergrundarbeit beendet; später erneut versuchen",
        "es": "Android detuvo la tarea en segundo plano; inténtalo más tarde",
        "pt": "o Android interrompeu a tarefa em segundo plano; tente mais tarde",
        "ru": "Android остановил фоновую задачу; попробуйте позже",
    },
    "error_transcription": {
        "en": "could not write it down: %1$s", "fr": "la mise par écrit a échoué : %1$s", "de": "Verschriftlichung fehlgeschlagen: %1$s", "es": "falló la transcripción: %1$s", "pt": "a transcrição falhou: %1$s", "ru": "ошибка расшифровки: %1$s",
    },
    "error_summary": {
        "en": "could not write the main points: %1$s", "fr": "échec des points principaux : %1$s", "de": "Hauptpunkte fehlgeschlagen: %1$s", "es": "error en los puntos principales: %1$s", "pt": "falha nos pontos principais: %1$s", "ru": "ошибка составления тезисов: %1$s",
    },
    "error_translation": {
        "en": "the translation failed: %1$s", "fr": "la traduction a échoué : %1$s", "de": "Übersetzung fehlgeschlagen: %1$s", "es": "falló la traducción: %1$s", "pt": "a tradução falhou: %1$s", "ru": "ошибка перевода: %1$s",
    },
}

PLURALS: dict[str, dict[str, dict[str, str]]] = {
    "talks_n": {
        "en": {"one": "%d talk", "other": "%d talks"},
        "fr": {"one": "%d causerie", "other": "%d causeries"},
        "de": {"one": "%d Vortrag", "other": "%d Vorträge"},
        "es": {"one": "%d charla", "other": "%d charlas"},
        "pt": {"one": "%d palestra", "other": "%d palestras"},
        "ru": {"one": "%d беседа", "few": "%d беседы", "many": "%d бесед", "other": "%d бесед"},
    },
    "exported_mp3_folder_done": {
        "en": {"one": "%1$d MP3 exported to %2$s", "other": "%1$d MP3s exported to %2$s"},
        "fr": {"one": "%1$d MP3 exporté dans %2$s", "other": "%1$d MP3 exportés dans %2$s"},
        "de": {"one": "%1$d MP3 nach %2$s exportiert", "other": "%1$d MP3s nach %2$s exportiert"},
        "es": {"one": "%1$d MP3 exportado a %2$s", "other": "%1$d MP3 exportados a %2$s"},
        "pt": {"one": "%1$d MP3 exportado para %2$s", "other": "%1$d MP3 exportados para %2$s"},
        "ru": {
            "one": "%1$d MP3 экспортирован в %2$s",
            "few": "%1$d MP3 экспортированы в %2$s",
            "many": "%1$d MP3 экспортировано в %2$s",
            "other": "%1$d MP3 экспортировано в %2$s",
        },
    },
    "catalog_updated_new": {
        "en": {"one": "catalogue updated · %d new talk", "other": "catalogue updated · %d new talks"},
        "fr": {"one": "catalogue à jour · %d nouvelle causerie", "other": "catalogue à jour · %d nouvelles causeries"},
        "de": {"one": "Katalog aktuell · %d neuer Vortrag", "other": "Katalog aktuell · %d neue Vorträge"},
        "es": {"one": "catálogo al día · %d charla nueva", "other": "catálogo al día · %d charlas nuevas"},
        "pt": {"one": "catálogo atualizado · %d nova palestra", "other": "catálogo atualizado · %d novas palestras"},
        "ru": {
            "one": "каталог обновлён · %d новая беседа",
            "few": "каталог обновлён · %d новые беседы",
            "many": "каталог обновлён · %d новых бесед",
            "other": "каталог обновлён · %d новых бесед",
        },
    },
    "shelf_waiting": {
        "en": {"one": "%d transcript to send", "other": "%d transcripts to send"},
        "fr": {"one": "%d transcription à envoyer", "other": "%d transcriptions à envoyer"},
        "de": {"one": "%d Transkript zu senden", "other": "%d Transkripte zu senden"},
        "es": {"one": "%d transcripción por enviar", "other": "%d transcripciones por enviar"},
        "pt": {"one": "%d transcrição por enviar", "other": "%d transcrições por enviar"},
        "ru": {
            "one": "%d расшифровка к отправке",
            "few": "%d расшифровки к отправке",
            "many": "%d расшифровок к отправке",
            "other": "%d расшифровок к отправке",
        },
    },
    "shelf_sent": {
        "en": {"one": "%d transcript in the library", "other": "%d transcripts in the library"},
        "fr": {"one": "%d transcription dans la bibliothèque", "other": "%d transcriptions dans la bibliothèque"},
        "de": {"one": "%d Transkript in der Bibliothek", "other": "%d Transkripte in der Bibliothek"},
        "es": {"one": "%d transcripción en la biblioteca", "other": "%d transcripciones en la biblioteca"},
        "pt": {"one": "%d transcrição na biblioteca", "other": "%d transcrições na biblioteca"},
        "ru": {
            "one": "%d расшифровка в библиотеке",
            "few": "%d расшифровки в библиотеке",
            "many": "%d расшифровок в библиотеке",
            "other": "%d расшифровок в библиотеке",
        },
    },
    "retreat_apps_count_hint": {
        "en": {"one": "%d MP3 ready · for Retreat Player / Retreat Timer", "other": "%d MP3 ready · for Retreat Player / Retreat Timer"},
        "fr": {"one": "%d MP3 prêt · pour Retreat Player / Retreat Timer", "other": "%d MP3 prêts · pour Retreat Player / Retreat Timer"},
        "de": {"one": "%d MP3 bereit · für Retreat Player / Retreat Timer", "other": "%d MP3 bereit · für Retreat Player / Retreat Timer"},
        "es": {"one": "%d MP3 listo · para Retreat Player / Retreat Timer", "other": "%d MP3 listos · para Retreat Player / Retreat Timer"},
        "pt": {"one": "%d MP3 pronto · para Retreat Player / Retreat Timer", "other": "%d MP3 prontos · para Retreat Player / Retreat Timer"},
        "ru": {
            "one": "готов %d MP3 · для Retreat Player / Retreat Timer",
            "few": "готовы %d MP3 · для Retreat Player / Retreat Timer",
            "many": "готово %d MP3 · для Retreat Player / Retreat Timer",
            "other": "готово %d MP3 · для Retreat Player / Retreat Timer",
        },
    },
    "imported_collection_done": {
        "en": {"one": "collection \"%1$s\" imported (%2$d talk)", "other": "collection \"%1$s\" imported (%2$d talks)"},
        "fr": {"one": "collection « %1$s » importée (%2$d causerie)", "other": "collection « %1$s » importée (%2$d causeries)"},
        "de": {"one": "Sammlung „%1$s“ importiert (%2$d Vortrag)", "other": "Sammlung „%1$s“ importiert (%2$d Vorträge)"},
        "es": {"one": "colección «%1$s» importada (%2$d charla)", "other": "colección «%1$s» importada (%2$d charlas)"},
        "pt": {"one": "coleção «%1$s» importada (%2$d palestra)", "other": "coleção «%1$s» importada (%2$d palestras)"},
        "ru": {
            "one": "подборка «%1$s» импортирована (%2$d беседа)",
            "few": "подборка «%1$s» импортирована (%2$d беседы)",
            "many": "подборка «%1$s» импортирована (%2$d бесед)",
            "other": "подборка «%1$s» импортирована (%2$d бесед)",
        },
    },
    "imported_favourites_done": {
        "en": {"one": "%1$d talk added to favourites", "other": "%1$d talks added to favourites"},
        "fr": {"one": "%1$d causerie ajoutée aux favoris", "other": "%1$d causeries ajoutées aux favoris"},
        "de": {"one": "%1$d Vortrag zu Favoriten hinzugefügt", "other": "%1$d Vorträge zu Favoriten hinzugefügt"},
        "es": {"one": "%1$d charla añadida a favoritos", "other": "%1$d charlas añadidas a favoritos"},
        "pt": {"one": "%1$d palestra adicionada aos favoritos", "other": "%1$d palestras adicionadas aos favoritos"},
        "ru": {
            "one": "%1$d беседа добавлена в избранное",
            "few": "%1$d беседы добавлены в избранное",
            "many": "%1$d бесед добавлено в избранное",
            "other": "%1$d бесед добавлено в избранное",
        },
    },
}


def xml_escape(s: str) -> str:
    s = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    s = s.replace("'", "\\'").replace('"', '\\"')
    return s


def main() -> None:
    root = Path(__file__).resolve().parents[1]
    res_dir = root / "app/src/main/res"

    # Verify against actual code usage
    used_strings = set()
    used_plurals = set()
    for p in (root / "app/src/main").rglob("*"):
        if p.suffix in (".kt", ".xml") and "values" not in p.parts:
            txt = p.read_text(encoding="utf-8")
            for m in re.finditer(r"R\.string\.([a-z0-9_]+)", txt):
                used_strings.add(m.group(1))
            for m in re.finditer(r"@string/([a-z0-9_]+)", txt):
                used_strings.add(m.group(1))
            for m in re.finditer(r"R\.plurals\.([a-z0-9_]+)", txt):
                used_plurals.add(m.group(1))

    missing_s = used_strings - set(STRINGS.keys())
    missing_p = used_plurals - set(PLURALS.keys())
    if missing_s or missing_p:
        raise SystemExit(f"Missing translations! strings={sorted(missing_s)}, plurals={sorted(missing_p)}")

    for lang in LANGS:
        folder = res_dir / ("values" if lang == "en" else f"values-{lang}")
        folder.mkdir(parents=True, exist_ok=True)
        lines = ['<?xml version="1.0" encoding="utf-8"?>', "<resources>"]
        for key, val in STRINGS.items():
            if isinstance(val, str):
                if lang != "en" and key == "app_name":
                    continue
                text = val
            else:
                if lang not in val:
                    raise SystemExit(f"Key {key} missing lang {lang}")
                text = val[lang]
            lines.append(f'    <string name="{key}">{xml_escape(text)}</string>')
        for pkey, pmap in PLURALS.items():
            if lang not in pmap:
                raise SystemExit(f"Plural {pkey} missing lang {lang}")
            lines.append(f'    <plurals name="{pkey}">')
            for qty, qtext in pmap[lang].items():
                lines.append(f'        <item quantity="{qty}">{xml_escape(qtext)}</item>')
            lines.append("    </plurals>")
        lines.append("</resources>\n")
        (folder / "strings.xml").write_text("\n".join(lines), encoding="utf-8")
        print(f"Wrote {folder / 'strings.xml'} ({len(STRINGS)} strings, {len(PLURALS)} plurals)")


if __name__ == "__main__":
    main()
