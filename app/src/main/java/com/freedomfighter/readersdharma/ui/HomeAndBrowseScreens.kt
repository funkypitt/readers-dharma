package com.freedomfighter.readersdharma.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.freedomfighter.readersdharma.App
import com.freedomfighter.readersdharma.MainActivity
import com.freedomfighter.readersdharma.R
import com.freedomfighter.readersdharma.data.CatalogStats
import com.freedomfighter.readersdharma.data.DHARMASEED_DONATION_URL
import com.freedomfighter.readersdharma.data.DharmaLanguages
import com.freedomfighter.readersdharma.data.Exports
import com.freedomfighter.readersdharma.data.Palettes
import com.freedomfighter.readersdharma.data.Prefs
import com.freedomfighter.readersdharma.data.Retreat
import com.freedomfighter.readersdharma.data.SearchSort
import com.freedomfighter.readersdharma.data.Talk
import com.freedomfighter.readersdharma.data.TalkCollection
import com.freedomfighter.readersdharma.data.Teacher
import com.freedomfighter.readersdharma.data.TeacherSort
import com.freedomfighter.readersdharma.data.ThemeMode
import com.freedomfighter.readersdharma.data.Themes
import com.freedomfighter.readersdharma.data.Venue
import com.freedomfighter.readersdharma.data.parseDharmaLink
import com.freedomfighter.readersdharma.net.CatalogSyncService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(nav: Nav, app: App, activity: MainActivity) {
    val colors = LocalColors.current
    val typo = LocalTypo.current
    val scope = rememberCoroutineScope()
    val settings by app.prefs.settings.collectAsState()
    val catalogVersion by app.catalog.version.collectAsState()
    val states by app.store.states.collectAsState()
    val collections by app.store.collections.collectAsState()
    val followedTeachers by app.store.followedTeachers.collectAsState()
    val savedKeywords by app.store.savedKeywords.collectAsState()

    var menu by remember { mutableStateOf(false) }
    var views by remember { mutableStateOf(false) }
    var langMenu by remember { mutableStateOf(false) }
    var typeMenu by remember { mutableStateOf(false) }
    var rowMenuTalk by remember { mutableStateOf<Talk?>(null) }
    var pickCollectionTalkId by remember { mutableStateOf<Int?>(null) }
    var editNoteTalkId by remember { mutableStateOf<Int?>(null) }
    var creatingCollection by remember { mutableStateOf(false) }
    var collectionMenu by remember { mutableStateOf<TalkCollection?>(null) }
    var renamingCollection by remember { mutableStateOf<TalkCollection?>(null) }
    var keywordMenu by remember { mutableStateOf<String?>(null) }

    val view = settings.view

    val stats by produceState<CatalogStats?>(null, catalogVersion) {
        value = withContext(Dispatchers.IO) { app.catalog.stats() }
    }
    val langCounts by produceState<Map<Int, Int>>(emptyMap(), catalogVersion) {
        value = withContext(Dispatchers.IO) { app.catalog.languageFilterCounts() }
    }

    val inProgressIds = remember(states) { app.store.inProgressIds().take(4) }
    val inProgressTalks by produceState<List<Talk>>(emptyList(), inProgressIds, catalogVersion) {
        value = if (inProgressIds.isEmpty()) emptyList() else withContext(Dispatchers.IO) {
            val map = app.catalog.talksByIds(inProgressIds)
            inProgressIds.mapNotNull { map[it] }
        }
    }

    val offlineSet = remember(states) { app.store.downloadedIds().toSet() }
    val latestTalks by produceState<List<Talk>>(emptyList(), view, settings.langFilter, settings.typeFilter, settings.hideShort, settings.offlineOnly, offlineSet, catalogVersion) {
        if (view == Prefs.VIEW_LATEST) {
            value = withContext(Dispatchers.IO) {
                if (settings.offlineOnly) {
                    val map = app.catalog.talksByIds(offlineSet.toList())
                    offlineSet.mapNotNull { map[it] }.sortedByDescending { it.recSec }
                } else {
                    app.catalog.latestTalks(settings.langFilter, settings.typeFilter, settings.hideShort, limit = 250)
                }
            }
        }
    }

    val teachers by produceState<List<Teacher>>(emptyList(), view, nav.teacherFilter, nav.teacherSort, settings.langFilter, followedTeachers, catalogVersion) {
        if (view == Prefs.VIEW_TEACHERS) {
            value = withContext(Dispatchers.IO) {
                app.catalog.teachers(nav.teacherFilter, nav.teacherSort, followedTeachers, settings.langFilter)
            }
        }
    }

    val retreats by produceState<List<Retreat>>(emptyList(), view, nav.showCentersInRetreats, nav.retreatFilter, settings.langFilter, catalogVersion) {
        if (view == Prefs.VIEW_RETREATS && !nav.showCentersInRetreats) {
            value = withContext(Dispatchers.IO) { app.catalog.retreats(nav.retreatFilter, settings.langFilter, limit = 300) }
        }
    }

    val venues by produceState<List<Venue>>(emptyList(), view, nav.showCentersInRetreats, nav.retreatFilter, catalogVersion) {
        if (view == Prefs.VIEW_RETREATS && nav.showCentersInRetreats) {
            value = withContext(Dispatchers.IO) { app.catalog.venues(nav.retreatFilter) }
        }
    }

    val favIds = remember(states) { app.store.favouriteIds() }
    val favTalks by produceState<List<Talk>>(emptyList(), view, favIds, catalogVersion) {
        if (view == Prefs.VIEW_FAVOURITES) {
            value = withContext(Dispatchers.IO) {
                val map = app.catalog.talksByIds(favIds)
                favIds.mapNotNull { map[it] }
            }
        }
    }

    val dlIds = remember(states, nav.showTranscribedInDownloads) {
        if (nav.showTranscribedInDownloads) app.store.transcribedIds() else app.store.downloadedIds()
    }
    val dlTalks by produceState<List<Talk>>(emptyList(), view, dlIds, catalogVersion) {
        if (view == Prefs.VIEW_DOWNLOADED) {
            value = withContext(Dispatchers.IO) {
                val map = app.catalog.talksByIds(dlIds)
                dlIds.mapNotNull { map[it] }
            }
        }
    }

    Page {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle(
                title = viewLabel(view),
                onBack = null,
                trailing = "⋯",
                onTrailing = { menu = true },
                onTitle = { views = true },
                prominent = true,
                actions = listOf("⌕" to { nav.push(Screen.Search) }),
            )

            if (CatalogSyncService.Live.running) {
                TextRow(
                    CatalogSyncService.Live.phase.ifBlank { stringResource(R.string.sync_phase_talks) },
                    secondary = stringResource(R.string.stop),
                    size = typo.title,
                ) { activity.cancelSyncCatalog() }
                Rule()
            }

            when (view) {
                Prefs.VIEW_DISCOVER -> {
                    LazyColumn(
                        Modifier.weight(1f),
                        state = nav.listState("discover"),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                    ) {
                        item(key = "polished_hero") {
                            if (colors.polished) {
                                val heroShape = RoundedCornerShape(polishedCorner)
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 6.dp)
                                        .clip(heroShape)
                                        .background(colors.tile)
                                        .border(1.dp, colors.border, heroShape)
                                        .padding(18.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        DharmaWheelMark(Modifier.size(30.dp), color = colors.accent)
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            T(stringResource(R.string.hero_archive_title), size = typo.tile, heading = true)
                                            val st = stats
                                            Small(
                                                if (st != null) stringResource(R.string.hero_archive_sub, st.talks, st.teachers)
                                                else stringResource(R.string.about_short),
                                                maxLines = 1,
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Small(
                                                stringResource(R.string.hero_reader_tagline),
                                                color = colors.accent,
                                                maxLines = 2,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(14.dp))
                                    val searchPillShape = RoundedCornerShape(12.dp)
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(searchPillShape)
                                            .background(colors.tile2)
                                            .noRippleClickable { nav.push(Screen.Search) }
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        T("⌕", size = typo.title, color = colors.accent)
                                        Spacer(Modifier.width(10.dp))
                                        Small(stringResource(R.string.search_hint), color = colors.dim, maxLines = 1)
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    val activeLangName = if (settings.langFilter == 0) {
                                        stringResource(R.string.lang_all)
                                    } else {
                                        DharmaLanguages.FILTERS.firstOrNull { it.id == settings.langFilter }?.name.orEmpty()
                                            .ifBlank { stringResource(R.string.lang_all) }
                                    }
                                    val activeLangCnt = if (settings.langFilter == 0) null else langCounts[settings.langFilter]
                                    val langPillText = buildString {
                                        append(stringResource(R.string.setting_line, stringResource(R.string.filter_language), activeLangName))
                                        if (activeLangCnt != null && activeLangCnt > 0) {
                                            append(" · ")
                                            append(pluralStringResource(R.plurals.talks_n, activeLangCnt, activeLangCnt))
                                        }
                                        append("  ▾")
                                    }
                                    Box(Modifier.noRippleClickable { langMenu = true }) {
                                        Pill(langPillText, accent = settings.langFilter != 0)
                                    }
                                }

                                // Prominent, warm dāna card honoring Dharma Seed's volunteer work
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 5.dp)
                                        .clip(heroShape)
                                        .background(colors.tile)
                                        .background(colors.accent.copy(alpha = if (colors.isDark) 0.14f else 0.08f))
                                        .border(1.4.dp, colors.accent.copy(alpha = if (colors.isDark) 0.55f else 0.42f), heroShape)
                                        .noRippleClickable { activity.openExternalUrl(DHARMASEED_DONATION_URL) }
                                        .padding(horizontal = 18.dp, vertical = 14.dp)
                                ) {
                                    T(
                                        stringResource(R.string.dana_card_title),
                                        size = typo.title,
                                        color = colors.accent,
                                        heading = true,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Small(
                                        stringResource(R.string.dana_card_body),
                                        color = colors.fg.copy(alpha = 0.85f),
                                        maxLines = 3,
                                    )
                                }
                            }
                        }

                        if (inProgressTalks.isNotEmpty()) {
                            item(key = "hdr_continue") {
                                Small(
                                    stringResource(R.string.continue_listening),
                                    Modifier.padding(horizontal = rowPadH, vertical = 10.dp),
                                    color = if (colors.polished) colors.accent else colors.dim,
                                )
                            }
                            items(inProgressTalks, key = { "cont_${it.id}" }) { t ->
                                TalkRow(
                                    talk = t,
                                    app = app,
                                    activity = activity,
                                    onClick = { activity.openTalk(t) },
                                    onLongPress = { rowMenuTalk = t },
                                )
                            }
                            item(key = "rule_continue") { Rule(Modifier.padding(vertical = 6.dp)) }
                        }

                        item(key = "quick_actions") {
                            val homeTransCount = remember(states) { app.store.transcribedIds().size }
                            if (colors.polished) {
                                if (homeTransCount > 0) {
                                    TextRow(
                                        stringResource(R.string.read_transcribed_door),
                                        secondary = pluralStringResource(R.plurals.talks_n, homeTransCount, homeTransCount),
                                        size = typo.title,
                                    ) {
                                        nav.showTranscribedInDownloads = true
                                        app.prefs.setView(Prefs.VIEW_DOWNLOADED)
                                    }
                                }
                                TextRow(
                                    stringResource(R.string.explore_by_theme),
                                    secondary = stringResource(R.string.explore_by_theme_sub, Themes.ALL.size, Themes.CANONICAL.size, Themes.EMERGENT.size),
                                    maxLines = 2,
                                    secondaryMaxLines = 2,
                                    size = typo.title,
                                ) { nav.push(Screen.ThemesBrowse) }

                                TextRow(
                                    stringResource(R.string.latest_talks_door),
                                    secondary = stringResource(R.string.latest_talks_door_sub),
                                    size = typo.title,
                                ) { app.prefs.setView(Prefs.VIEW_LATEST) }

                                TextRow(
                                    stringResource(R.string.view_retreats),
                                    secondary = stringResource(R.string.retreats_door_sub),
                                    size = typo.title,
                                ) { app.prefs.setView(Prefs.VIEW_RETREATS) }

                                TextRow(
                                    stringResource(R.string.surprise_talk),
                                    secondary = stringResource(R.string.surprise_talk_hint),
                                    size = typo.title,
                                ) {
                                    scope.launch {
                                        val rnd = withContext(Dispatchers.IO) {
                                            app.catalog.randomTalk(settings.langFilter, settings.typeFilter, hideShort = true)
                                        }
                                        if (rnd != null) activity.openTalk(rnd)
                                    }
                                }
                            } else {
                                Row(Modifier.fillMaxWidth()) {
                                    Box(Modifier.weight(1f)) {
                                        Side(end = false) {
                                            TextRow(
                                                stringResource(R.string.search),
                                                secondary = stringResource(R.string.search_short_hint),
                                                size = typo.title,
                                            ) { nav.push(Screen.Search) }
                                        }
                                    }
                                    Box(Modifier.weight(1f)) {
                                        Side(start = false) {
                                            TextRow(
                                                stringResource(R.string.surprise_talk),
                                                secondary = stringResource(R.string.surprise_talk_hint),
                                                size = typo.title,
                                            ) {
                                                scope.launch {
                                                    val rnd = withContext(Dispatchers.IO) {
                                                        app.catalog.randomTalk(settings.langFilter, settings.typeFilter, hideShort = true)
                                                    }
                                                    if (rnd != null) activity.openTalk(rnd)
                                                }
                                            }
                                        }
                                    }
                                }
                                Rule(Modifier.padding(vertical = 4.dp))
                                TextRow(
                                    stringResource(R.string.dana_card_title),
                                    secondary = stringResource(R.string.dana_card_body),
                                    secondaryMaxLines = 2,
                                    size = typo.title,
                                ) { activity.openExternalUrl(DHARMASEED_DONATION_URL) }
                                val minLangName = if (settings.langFilter == 0) stringResource(R.string.lang_all)
                                else DharmaLanguages.FILTERS.firstOrNull { it.id == settings.langFilter }?.name.orEmpty()
                                TextRow(
                                    stringResource(R.string.setting_line, stringResource(R.string.filter_language), minLangName),
                                    size = typo.title,
                                ) { langMenu = true }
                                TextRow(
                                    stringResource(R.string.explore_by_theme),
                                    secondary = stringResource(R.string.explore_by_theme_sub, Themes.ALL.size, Themes.CANONICAL.size, Themes.EMERGENT.size),
                                    size = typo.title,
                                ) { nav.push(Screen.ThemesBrowse) }
                                TextRow(
                                    stringResource(R.string.latest_talks_door),
                                    secondary = stringResource(R.string.latest_talks_door_sub),
                                    size = typo.title,
                                ) { app.prefs.setView(Prefs.VIEW_LATEST) }
                                TextRow(
                                    stringResource(R.string.view_retreats),
                                    secondary = stringResource(R.string.retreats_door_sub),
                                    size = typo.title,
                                ) { app.prefs.setView(Prefs.VIEW_RETREATS) }
                            }
                        }

                        if (savedKeywords.isNotEmpty()) {
                            item(key = "hdr_keywords") {
                                Small(
                                    stringResource(R.string.saved_keywords),
                                    Modifier.padding(horizontal = rowPadH, vertical = 10.dp),
                                    color = if (colors.polished) colors.accent else colors.dim,
                                )
                            }
                            items(savedKeywords, key = { "kw_${it.query}" }) { kw ->
                                Box(
                                    Modifier.fillMaxWidth().pressable(
                                        onClick = { nav.push(Screen.ThemeDetail(customQuery = kw.query, customTitle = kw.label)) },
                                        onLongPress = { keywordMenu = kw.query },
                                    )
                                ) {
                                    TextRow(kw.label, secondary = stringResource(R.string.saved_keyword_sub))
                                }
                            }
                        }
                    }
                }

                Prefs.VIEW_LATEST -> {
                    OfflineFilterBanner(settings.offlineOnly) { app.prefs.setOfflineOnly(false) }
                    FilterBar(
                        langFilter = settings.langFilter,
                        typeFilter = settings.typeFilter,
                        onPickLang = { langMenu = true },
                        onPickType = { typeMenu = true },
                    )
                    LazyColumn(
                        Modifier.weight(1f),
                        state = nav.listState("latest_${settings.langFilter}_${settings.typeFilter}"),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                    ) {
                        if (latestTalks.isEmpty()) {
                            item { Hint(stringResource(R.string.search_nothing)) }
                        }
                        items(latestTalks, key = { it.id }) { t ->
                            TalkRow(
                                talk = t,
                                app = app,
                                activity = activity,
                                onClick = { activity.openTalk(t) },
                                onLongPress = { rowMenuTalk = t },
                            )
                        }
                    }
                }

                Prefs.VIEW_TEACHERS -> {
                    val context = LocalContext.current
                    val sortText = stringResource(
                        when (nav.teacherSort) {
                            TeacherSort.TALKS -> R.string.sort_most_talks
                            TeacherSort.RECENT -> R.string.sort_recent
                            TeacherSort.NAME -> R.string.sort_az
                        }
                    )
                    ReaderTextField(
                        value = nav.teacherFilter,
                        onValueChange = { nav.teacherFilter = it },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = rowPadH, vertical = 10.dp),
                        placeholder = stringResource(R.string.filter_teachers_hint),
                    )
                    Rule()
                    FilterBar(
                        langFilter = settings.langFilter,
                        typeFilter = "",
                        onPickLang = { langMenu = true },
                        onPickType = null,
                        sortLabel = sortText,
                        onCycleSort = {
                            nav.teacherSort = when (nav.teacherSort) {
                                TeacherSort.TALKS -> TeacherSort.RECENT
                                TeacherSort.RECENT -> TeacherSort.NAME
                                TeacherSort.NAME -> TeacherSort.TALKS
                            }
                        },
                    )
                    LazyColumn(
                        Modifier.weight(1f),
                        state = nav.listState("teachers"),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                    ) {
                        if (teachers.isEmpty()) {
                            item { Hint(stringResource(R.string.search_nothing)) }
                        }
                        items(teachers, key = { it.id }) { teacher ->
                            val followed = teacher.id in followedTeachers
                            val sub = listOf(
                                if (followed) STAR else "",
                                pluralStringResource(R.plurals.talks_n, teacher.talkCount, teacher.talkCount),
                                if (teacher.latestRecSec > 0) relativeDate(context, teacher.latestRecSec * 1000L) else "",
                            ).filter { it.isNotBlank() }.joinToString(" · ")
                            TeacherRowCard(
                                teacher = teacher,
                                secondary = sub,
                                showPhoto = settings.showTeacherPhotos,
                                onClick = { nav.push(Screen.TeacherDetail(teacher.id)) },
                                onLongPress = { app.store.toggleFollowTeacher(teacher.id) },
                            )
                        }
                    }
                }

                Prefs.VIEW_RETREATS -> {
                    Row(Modifier.fillMaxWidth()) {
                        Box(Modifier.weight(1f)) {
                            Side(end = false) {
                                TextRow(
                                    stringResource(R.string.tab_retreats),
                                    inverted = !nav.showCentersInRetreats,
                                    size = typo.title,
                                ) { nav.showCentersInRetreats = false }
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            Side(start = false) {
                                TextRow(
                                    stringResource(R.string.tab_centers),
                                    inverted = nav.showCentersInRetreats,
                                    size = typo.title,
                                ) { nav.showCentersInRetreats = true }
                            }
                        }
                    }
                    Rule()
                    ReaderTextField(
                        value = nav.retreatFilter,
                        onValueChange = { nav.retreatFilter = it },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = rowPadH, vertical = 10.dp),
                        placeholder = stringResource(if (nav.showCentersInRetreats) R.string.filter_centers_hint else R.string.filter_retreats_hint),
                    )
                    Rule()
                    if (!nav.showCentersInRetreats) {
                        FilterBar(
                            langFilter = settings.langFilter,
                            typeFilter = "",
                            onPickLang = { langMenu = true },
                            onPickType = null,
                        )
                    }
                    LazyColumn(
                        Modifier.weight(1f),
                        state = nav.listState(if (nav.showCentersInRetreats) "centers" else "retreats"),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                    ) {
                        if (!nav.showCentersInRetreats) {
                            if (retreats.isEmpty()) item { Hint(stringResource(R.string.search_nothing)) }
                            items(retreats, key = { "r_${it.id}" }) { r ->
                                val sub = listOf(
                                    r.startDate,
                                    r.venueName,
                                    pluralStringResource(R.plurals.talks_n, r.talkCount, r.talkCount),
                                ).filter { it.isNotBlank() }.joinToString(" · ")
                                TextRow(r.name, maxLines = 2, secondary = sub) {
                                    nav.push(Screen.RetreatDetail(r.id))
                                }
                            }
                        } else {
                            if (venues.isEmpty()) item { Hint(stringResource(R.string.search_nothing)) }
                            items(venues, key = { "v_${it.id}" }) { v ->
                                val sub = listOf(
                                    v.location,
                                    pluralStringResource(R.plurals.talks_n, v.talkCount, v.talkCount),
                                ).filter { it.isNotBlank() }.joinToString(" · ")
                                TextRow(v.name, maxLines = 2, secondary = sub) {
                                    nav.push(Screen.VenueDetail(v.id))
                                }
                            }
                        }
                    }
                }

                Prefs.VIEW_FAVOURITES -> {
                    LazyColumn(
                        Modifier.weight(1f),
                        state = nav.listState("favourites"),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                    ) {
                        item(key = "fav_share_import") {
                            if (favTalks.isNotEmpty()) {
                                TextRow(
                                    "↗ " + stringResource(R.string.share_favourites),
                                    secondary = stringResource(R.string.share_for_users_hint),
                                    size = typo.title,
                                ) { activity.offerShareFavourites(favTalks) }
                            }
                            TextRow(
                                "↓ " + stringResource(R.string.import_selection),
                                secondary = stringResource(R.string.import_selection_hint),
                                size = typo.title,
                            ) { activity.beginImportSelection() }
                            Rule(Modifier.padding(vertical = 4.dp))
                        }
                        if (favTalks.isEmpty()) {
                            item { Hint(stringResource(R.string.empty_favourites)) }
                        }
                        items(favTalks, key = { it.id }) { t ->
                            TalkRow(
                                talk = t,
                                app = app,
                                activity = activity,
                                notePreview = true,
                                onClick = { activity.openTalk(t) },
                                onLongPress = { rowMenuTalk = t },
                            )
                        }
                    }
                }

                Prefs.VIEW_COLLECTIONS -> {
                    val notedCount = remember(states) { app.store.notedIds().size }
                    val transcribedCount = remember(states) { app.store.transcribedIds().size }
                    LazyColumn(
                        Modifier.weight(1f),
                        state = nav.listState("collections"),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                    ) {
                        item(key = "create_col") {
                            TextRow("+ " + stringResource(R.string.new_collection), size = typo.title) {
                                creatingCollection = true
                            }
                            TextRow(
                                "↓ " + stringResource(R.string.import_selection),
                                secondary = stringResource(R.string.import_selection_hint),
                                size = typo.title,
                            ) { activity.beginImportSelection() }
                        }
                        if (notedCount > 0) {
                            item(key = "notes_virtual") {
                                TextRow(
                                    "✎ " + stringResource(R.string.personal_notes_list),
                                    secondary = pluralStringResource(R.plurals.talks_n, notedCount, notedCount),
                                ) { nav.push(Screen.NotesList) }
                            }
                        }
                        if (transcribedCount > 0) {
                            item(key = "trans_virtual") {
                                TextRow(
                                    "≡ " + stringResource(R.string.transcribed_talks),
                                    secondary = pluralStringResource(R.plurals.talks_n, transcribedCount, transcribedCount),
                                ) {
                                    nav.showTranscribedInDownloads = true
                                    app.prefs.setView(Prefs.VIEW_DOWNLOADED)
                                }
                            }
                        }
                        item(key = "col_rule") { Rule(Modifier.padding(vertical = 4.dp)) }
                        if (collections.isEmpty()) {
                            item { Hint(stringResource(R.string.empty_collections)) }
                        }
                        items(collections, key = { it.id }) { col ->
                            Box(
                                Modifier.fillMaxWidth().pressable(
                                    onClick = { nav.push(Screen.CollectionDetail(col.id)) },
                                    onLongPress = { collectionMenu = col },
                                )
                            ) {
                                TextRow(
                                    col.name,
                                    secondary = pluralStringResource(R.plurals.talks_n, col.talkIds.size, col.talkIds.size),
                                )
                            }
                        }
                    }
                }

                Prefs.VIEW_DOWNLOADED -> {
                    val audioCount = remember(states) { app.store.downloadedIds().size }
                    val transCount = remember(states) { app.store.transcribedIds().size }
                    val totalMb = remember(states) { (app.store.totalDownloadedBytes() / (1024L * 1024L)).toInt() }
                    val dlLive = com.freedomfighter.readersdharma.net.DownloadService.Live

                    Row(Modifier.fillMaxWidth()) {
                        Box(Modifier.weight(1f)) {
                            Side(end = false) {
                                TextRow(
                                    stringResource(R.string.offline_audio_tab, audioCount),
                                    inverted = !nav.showTranscribedInDownloads,
                                    size = typo.title,
                                ) { nav.showTranscribedInDownloads = false }
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            Side(start = false) {
                                TextRow(
                                    stringResource(R.string.offline_transcribed_tab, transCount),
                                    inverted = nav.showTranscribedInDownloads,
                                    size = typo.title,
                                ) { nav.showTranscribedInDownloads = true }
                            }
                        }
                    }
                    Rule()
                    LazyColumn(
                        Modifier.weight(1f),
                        state = nav.listState(if (nav.showTranscribedInDownloads) "transcribed" else "downloaded"),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                    ) {
                        item(key = "offline_summary") {
                            if (dlLive.id > 0) {
                                val qSub = if (dlLive.waiting.isNotEmpty()) {
                                    stringResource(R.string.downloading_with_queue, dlLive.percent, dlLive.waiting.size)
                                } else {
                                    stringResource(R.string.downloading, dlLive.percent)
                                }
                                TextRow(
                                    qSub,
                                    secondary = stringResource(R.string.stop_download),
                                    size = typo.title,
                                ) { com.freedomfighter.readersdharma.net.DownloadService.cancel(activity, dlLive.id) }
                            }
                            val storageLine = if (audioCount > 0) {
                                pluralStringResource(R.plurals.talks_n, audioCount, audioCount) +
                                    " · " + stringResource(R.string.size_mb, totalMb.coerceAtLeast(1))
                            } else {
                                stringResource(R.string.offline_only_hint)
                            }
                            TextRow(
                                stringResource(
                                    R.string.setting_line,
                                    stringResource(R.string.offline_only_mode),
                                    stringResource(if (settings.offlineOnly) R.string.on else R.string.off),
                                ),
                                inverted = settings.offlineOnly,
                                secondary = storageLine,
                                size = typo.title,
                            ) { app.prefs.setOfflineOnly(!settings.offlineOnly) }
                            if (!nav.showTranscribedInDownloads && dlTalks.isNotEmpty()) {
                                val expLive = Exports.FolderExportLive
                                if (expLive.running) {
                                    TextRow(
                                        stringResource(R.string.export_folder_progress, expLive.current, expLive.total, expLive.percent),
                                        secondary = stringResource(R.string.stop_download),
                                        size = typo.title,
                                    ) { Exports.FolderExportLive.cancel() }
                                } else {
                                    TextRow(
                                        "↗ " + stringResource(R.string.export_folder_mp3),
                                        secondary = stringResource(R.string.retreat_apps_hint),
                                        size = typo.title,
                                    ) { activity.exportTalksFolder(activity.getString(R.string.app_name), dlTalks) }
                                }
                            }
                            Rule(Modifier.padding(vertical = 4.dp))
                        }
                        if (dlTalks.isEmpty()) {
                            item {
                                Hint(
                                    stringResource(
                                        if (nav.showTranscribedInDownloads) R.string.empty_transcribed
                                        else R.string.empty_downloaded
                                    )
                                )
                            }
                        }
                        items(dlTalks, key = { it.id }) { t ->
                            TalkRow(
                                talk = t,
                                app = app,
                                activity = activity,
                                onClick = { activity.openTalk(t) },
                                onLongPress = { rowMenuTalk = t },
                            )
                        }
                    }
                }
            }

            NowPlayingBar(app, activity, nav, onLongPress = { rowMenuTalk = it })
            if (colors.polished) {
                GentleBottomBar(currentView = view, onSelect = { app.prefs.setView(it) })
            }
            Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
        }

        if (views) {
            TextMenu(
                null,
                Prefs.VIEWS.map { v ->
                    MenuItem(viewLabel(v) + if (v == view) "  ✓" else "") { app.prefs.setView(v) }
                },
                onDismiss = { views = false },
            )
        }

        if (menu) {
            TextMenu(
                null,
                items = buildList {
                    add(MenuItem(stringResource(R.string.search)) { nav.push(Screen.Search) })
                    add(
                        MenuItem(
                            stringResource(if (CatalogSyncService.Live.running) R.string.stop else R.string.update_catalog),
                            secondary = stringResource(R.string.update_catalog_hint),
                        ) {
                            if (CatalogSyncService.Live.running) activity.cancelSyncCatalog() else activity.syncCatalog()
                        }
                    )
                    add(MenuItem(stringResource(R.string.export_backup), secondary = Exports.BACKUP_NAME) { activity.exportBackup() })
                    add(MenuItem(stringResource(R.string.import_backup)) { activity.importBackup() })
                    add(MenuItem(stringResource(R.string.dana_dharmaseed)) { activity.openExternalUrl(DHARMASEED_DONATION_URL) })
                },
                footer = listOf(
                    MenuItem(stringResource(R.string.settings)) { nav.push(Screen.Settings) },
                ),
                onDismiss = { menu = false },
            )
        }

        if (langMenu) {
            LanguageFilterMenu(
                current = settings.langFilter,
                onPick = { app.prefs.setLangFilter(it) },
                onDismiss = { langMenu = false },
                counts = langCounts,
            )
        }

        if (typeMenu) {
            TypeFilterMenu(
                current = settings.typeFilter,
                onPick = { app.prefs.setTypeFilter(it) },
                onDismiss = { typeMenu = false },
            )
        }

        rowMenuTalk?.let { t ->
            TalkMenu(
                talk = t,
                app = app,
                activity = activity,
                nav = nav,
                onDismiss = { rowMenuTalk = null },
                onPickCollection = { pickCollectionTalkId = t.id },
                onEditNote = { editNoteTalkId = t.id },
            )
        }

        pickCollectionTalkId?.let { tid ->
            CollectionPickerSheet(talkId = tid, app = app, onDismiss = { pickCollectionTalkId = null })
        }

        editNoteTalkId?.let { tid ->
            val currentNote = app.store.stateOf(tid).note
            TextPrompt(
                title = stringResource(R.string.personal_note),
                initial = currentNote,
                multiline = true,
                allowEmpty = true,
                onDone = { txt ->
                    activity.saveNote(tid, txt)
                    editNoteTalkId = null
                },
                onCancel = { editNoteTalkId = null },
            )
        }

        if (creatingCollection) {
            TextPrompt(
                title = stringResource(R.string.new_collection),
                onDone = { name ->
                    val created = app.store.createCollection(name)
                    creatingCollection = false
                    nav.push(Screen.CollectionDetail(created.id))
                },
                onCancel = { creatingCollection = false },
            )
        }

        collectionMenu?.let { col ->
            TextMenu(
                col.name,
                buildList {
                    if (col.talkIds.isNotEmpty()) {
                        add(
                            MenuItem(
                                stringResource(R.string.share_collection),
                                secondary = stringResource(R.string.share_for_users_hint),
                            ) {
                                scope.launch {
                                    val byId = withContext(Dispatchers.IO) { app.catalog.talksByIds(col.talkIds) }
                                    val ordered = col.talkIds.mapNotNull { byId[it] }
                                    activity.offerShareCollection(col, ordered)
                                }
                            }
                        )
                    }
                    add(MenuItem(stringResource(R.string.rename_collection)) { renamingCollection = col })
                    add(MenuItem(stringResource(R.string.delete_collection)) { app.store.deleteCollection(col.id) })
                },
                onDismiss = { collectionMenu = null },
            )
        }

        renamingCollection?.let { col ->
            TextPrompt(
                title = stringResource(R.string.rename_collection),
                initial = col.name,
                selectAll = true,
                onDone = { name ->
                    app.store.renameCollection(col.id, name)
                    renamingCollection = null
                },
                onCancel = { renamingCollection = null },
            )
        }

        keywordMenu?.let { kw ->
            TextMenu(
                kw,
                listOf(
                    MenuItem(stringResource(R.string.remove_keyword)) { app.store.removeKeyword(kw) },
                ),
                onDismiss = { keywordMenu = null },
            )
        }
    }
}

@Composable
fun TeacherRowCard(
    teacher: Teacher,
    secondary: String,
    showPhoto: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit = {},
) {
    val colors = LocalColors.current
    if (!showPhoto && !colors.polished) {
        Box(Modifier.fillMaxWidth().pressable(onClick = onClick, onLongPress = onLongPress)) {
            TextRow(teacher.name, secondary = secondary)
        }
        return
    }
    val innerH = if (colors.polished) 18.dp else if (colors.tiles) rowPadH - tileGap else rowPadH
    val innerV = if (colors.polished) 12.dp else 10.dp
    Row(
        Modifier
            .fillMaxWidth()
            .tileCard(colors.tile)
            .background(if (colors.tiles) colors.tile else androidx.compose.ui.graphics.Color.Transparent)
            .pressable(onClick = onClick, onLongPress = onLongPress)
            .padding(horizontal = innerH, vertical = innerV),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TeacherAvatar(
            teacherId = teacher.id,
            name = teacher.name,
            photo = teacher.photo,
            size = 48.dp,
            showPhoto = showPhoto,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            T(teacher.name, maxLines = 1, heading = colors.polished)
            if (secondary.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Small(secondary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun GentleBottomBar(currentView: String, onSelect: (String) -> Unit) {
    val colors = LocalColors.current
    val tabs = listOf(
        Prefs.VIEW_DISCOVER to R.string.view_discover,
        Prefs.VIEW_TEACHERS to R.string.view_teachers,
        Prefs.VIEW_FAVOURITES to R.string.view_favourites,
        Prefs.VIEW_COLLECTIONS to R.string.view_collections,
        Prefs.VIEW_DOWNLOADED to R.string.tab_offline_short,
    )
    Column(Modifier.fillMaxWidth().background(colors.bg)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.border))
        Row(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { (v, labelRes) ->
                val selected = currentView == v
                val tint = if (selected) colors.accent else colors.dim
                Column(
                    Modifier
                        .weight(1f)
                        .height(60.dp)
                        .noRippleClickable { onSelect(v) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    when (v) {
                        Prefs.VIEW_DISCOVER -> DharmaWheelMark(Modifier.size(20.dp), color = tint)
                        Prefs.VIEW_TEACHERS -> Canvas(Modifier.size(20.dp)) {
                            val st = Stroke(width = 1.7.dp.toPx())
                            drawCircle(color = tint, radius = size.minDimension * 0.20f, center = Offset(size.width / 2f, size.height * 0.30f), style = st)
                            val arcPath = Path().apply {
                                moveTo(size.width * 0.18f, size.height * 0.84f)
                                quadraticTo(size.width * 0.50f, size.height * 0.50f, size.width * 0.82f, size.height * 0.84f)
                            }
                            drawPath(arcPath, color = tint, style = st)
                        }
                        Prefs.VIEW_FAVOURITES -> T(
                            if (selected) "★" else "☆",
                            size = 17.sp,
                            color = tint,
                            align = TextAlign.Center,
                            maxLines = 1,
                        )
                        Prefs.VIEW_COLLECTIONS -> Canvas(Modifier.size(20.dp)) {
                            val st = Stroke(width = 1.6.dp.toPx())
                            drawRoundRect(
                                color = tint,
                                topLeft = Offset(size.width * 0.14f, size.height * 0.26f),
                                size = Size(size.width * 0.72f, size.height * 0.54f),
                                cornerRadius = CornerRadius(3.dp.toPx()),
                                style = st,
                            )
                            drawLine(
                                color = tint,
                                start = Offset(size.width * 0.24f, size.height * 0.14f),
                                end = Offset(size.width * 0.76f, size.height * 0.14f),
                                strokeWidth = 1.6.dp.toPx(),
                            )
                        }
                        else -> Canvas(Modifier.size(20.dp)) {
                            val st = 1.7.dp.toPx()
                            drawCircle(color = tint, radius = size.minDimension * 0.44f, center = Offset(size.width / 2f, size.height / 2f), style = Stroke(width = st * 0.9f))
                            drawLine(tint, Offset(size.width * 0.50f, size.height * 0.27f), Offset(size.width * 0.50f, size.height * 0.65f), strokeWidth = st)
                            drawLine(tint, Offset(size.width * 0.35f, size.height * 0.50f), Offset(size.width * 0.50f, size.height * 0.66f), strokeWidth = st)
                            drawLine(tint, Offset(size.width * 0.65f, size.height * 0.50f), Offset(size.width * 0.50f, size.height * 0.66f), strokeWidth = st)
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    androidx.compose.foundation.text.BasicText(
                        text = stringResource(labelRes),
                        maxLines = 1,
                        style = androidx.compose.ui.text.TextStyle(
                            color = if (selected) colors.fg else colors.dim,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
fun ThemePickerMenu(current: ThemeMode, onPick: (ThemeMode) -> Unit, onDismiss: () -> Unit) {
    val orderedModes = listOf(
        ThemeMode.DOUCEUR_SYSTEM,
        ThemeMode.DOUCEUR_LIGHT,
        ThemeMode.DOUCEUR_DARK,
        ThemeMode.BODHI_LIGHT,
        ThemeMode.BODHI_NIGHT,
        ThemeMode.DARK,
        ThemeMode.LIGHT,
        ThemeMode.SYSTEM,
        ThemeMode.LAVANDE,
        ThemeMode.SAUGE,
        ThemeMode.NORDIQUE,
        ThemeMode.TERRACOTTA,
        ThemeMode.COQUETTE,
        ThemeMode.MILITANTE,
        ThemeMode.TORRIDE,
        ThemeMode.NATURE,
    )
    val douceurHint = stringResource(R.string.theme_douceur_hint)
    val polishedHint = stringResource(R.string.look_polished)
    val readersHint = stringResource(R.string.theme_readers_series)
    TextMenu(
        title = stringResource(R.string.colours),
        items = orderedModes.map { mode ->
            val sub = when (mode) {
                ThemeMode.DOUCEUR_SYSTEM, ThemeMode.DOUCEUR_LIGHT, ThemeMode.DOUCEUR_DARK -> douceurHint
                ThemeMode.BODHI_LIGHT, ThemeMode.BODHI_NIGHT -> polishedHint
                ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.SYSTEM -> readersHint
                else -> null
            }
            MenuItem(
                label = themeName(mode) + if (mode == current) "  ✓" else "",
                secondary = sub,
            ) { onPick(mode) }
        },
        onDismiss = onDismiss,
    )
}

@Composable
fun SearchScreen(nav: Nav, app: App, activity: MainActivity) {
    val colors = LocalColors.current
    val typo = LocalTypo.current
    val settings by app.prefs.settings.collectAsState()
    val states by app.store.states.collectAsState()
    val savedKeywords by app.store.savedKeywords.collectAsState()
    val catalogVersion by app.catalog.version.collectAsState()

    var query by nav::searchQuery
    var sort by nav::searchSort
    var langMenu by remember { mutableStateOf(false) }
    var typeMenu by remember { mutableStateOf(false) }
    var rowMenuTalk by remember { mutableStateOf<Talk?>(null) }
    var pickCollectionTalkId by remember { mutableStateOf<Int?>(null) }
    var editNoteTalkId by remember { mutableStateOf<Int?>(null) }

    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    BackHandler { nav.pop() }
    LaunchedEffect(Unit) { if (query.isBlank()) focus.requestFocus() }

    val trimmed = query.trim()
    val parsedLink = remember(trimmed) { parseDharmaLink(trimmed) }

    var teachers by remember { mutableStateOf<List<Teacher>>(emptyList()) }
    var retreats by remember { mutableStateOf<List<Retreat>>(emptyList()) }
    var talks by remember { mutableStateOf<List<Talk>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    LaunchedEffect(trimmed, settings.langFilter, settings.typeFilter, settings.hideShort, settings.offlineOnly, sort, states, catalogVersion) {
        if (trimmed.length < 2 || parsedLink != null) {
            teachers = emptyList()
            retreats = emptyList()
            talks = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(120)
        val noteIds = app.store.noteMatchIds(trimmed)
        val dlSet = if (settings.offlineOnly) app.store.downloadedIds().toSet() else emptySet()
        val result = withContext(Dispatchers.IO) {
            val matchedTeachers = app.catalog.teachers(trimmed, TeacherSort.TALKS).take(8)
            val matchedRetreats = app.catalog.retreats(trimmed, limit = 6)
            val matchedTalks = app.catalog.searchTalks(
                rawQuery = trimmed,
                langFilter = settings.langFilter,
                typeFilter = settings.typeFilter,
                sort = sort,
                hideShort = settings.hideShort,
                noteMatchIds = noteIds,
                limit = if (settings.offlineOnly) 1500 else 300,
            ).let { list -> if (settings.offlineOnly) list.filter { it.id in dlSet } else list }
            Triple(matchedTeachers, matchedRetreats, matchedTalks)
        }
        teachers = result.first
        retreats = result.second
        talks = result.third
        searching = false
    }

    val sortLabel = stringResource(
        when (sort) {
            SearchSort.RECENT -> R.string.sort_recent
            SearchSort.RELEVANCE -> R.string.sort_relevance
            SearchSort.LONGEST -> R.string.sort_longest
        }
    )

    Page {
        Column(Modifier.fillMaxSize().imePadding()) {
            ScreenTitle(
                stringResource(R.string.search),
                onBack = { nav.pop() },
                actions = if (query.isNotEmpty()) listOf("×" to { query = "" }) else emptyList(),
            )
            ReaderTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = rowPadH, vertical = 12.dp).focusRequester(focus),
                placeholder = stringResource(R.string.search_hint),
                imeAction = ImeAction.Search,
                onImeAction = {
                    focusManager.clearFocus()
                    if (parsedLink != null) activity.openSharedText(trimmed)
                },
            )
            Rule()
            OfflineFilterBanner(settings.offlineOnly) { app.prefs.setOfflineOnly(false) }
            FilterBar(
                langFilter = settings.langFilter,
                typeFilter = settings.typeFilter,
                onPickLang = { langMenu = true },
                onPickType = { typeMenu = true },
                sortLabel = sortLabel,
                onCycleSort = {
                    sort = when (sort) {
                        SearchSort.RECENT -> SearchSort.RELEVANCE
                        SearchSort.RELEVANCE -> SearchSort.LONGEST
                        SearchSort.LONGEST -> SearchSort.RECENT
                    }
                },
            )

            LazyColumn(
                Modifier.weight(1f),
                state = nav.listState("search"),
                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
            ) {
                if (parsedLink != null) {
                    item(key = "open_link") {
                        TextRow(stringResource(R.string.open_dharma_link), inverted = true, secondary = cut(trimmed)) {
                            focusManager.clearFocus()
                            activity.openSharedText(trimmed)
                        }
                    }
                } else if (trimmed.length < 2) {
                    item(key = "search_explain") {
                        Hint(stringResource(R.string.search_explain))
                    }
                } else {
                    val alreadySaved = savedKeywords.any { it.query.equals(trimmed, ignoreCase = true) }
                    if (!alreadySaved && talks.isNotEmpty()) {
                        item(key = "save_kw") {
                            TextRow("+ " + stringResource(R.string.save_keyword, trimmed), size = typo.title) {
                                app.store.saveKeyword(trimmed)
                                activity.toast(activity.getString(R.string.keyword_saved))
                            }
                            Rule()
                        }
                    }

                    if (!searching && teachers.isEmpty() && retreats.isEmpty() && talks.isEmpty()) {
                        item(key = "empty") { Hint(stringResource(R.string.search_nothing)) }
                    }

                    if (teachers.isNotEmpty()) {
                        item(key = "hdr_t") {
                            Small(
                                stringResource(R.string.view_teachers),
                                Modifier.padding(horizontal = rowPadH, vertical = 8.dp),
                                color = if (colors.polished) colors.accent else colors.dim,
                            )
                        }
                        items(teachers, key = { "st_${it.id}" }) { t ->
                            TeacherRowCard(
                                teacher = t,
                                secondary = pluralStringResource(R.plurals.talks_n, t.talkCount, t.talkCount),
                                showPhoto = settings.showTeacherPhotos,
                                onClick = {
                                    focusManager.clearFocus()
                                    nav.push(Screen.TeacherDetail(t.id))
                                },
                            )
                        }
                        item(key = "rule_t") { Rule(Modifier.padding(vertical = 4.dp)) }
                    }

                    if (retreats.isNotEmpty()) {
                        item(key = "hdr_r") {
                            Small(
                                stringResource(R.string.tab_retreats),
                                Modifier.padding(horizontal = rowPadH, vertical = 8.dp),
                                color = if (colors.polished) colors.accent else colors.dim,
                            )
                        }
                        items(retreats, key = { "sr_${it.id}" }) { r ->
                            TextRow(
                                r.name,
                                maxLines = 2,
                                secondary = listOf(r.startDate, r.venueName, pluralStringResource(R.plurals.talks_n, r.talkCount, r.talkCount))
                                    .filter { it.isNotBlank() }.joinToString(" · "),
                            ) {
                                focusManager.clearFocus()
                                nav.push(Screen.RetreatDetail(r.id))
                            }
                        }
                        item(key = "rule_r") { Rule(Modifier.padding(vertical = 4.dp)) }
                    }

                    if (talks.isNotEmpty()) {
                        item(key = "hdr_tk") {
                            Small(
                                pluralStringResource(R.plurals.talks_n, talks.size, talks.size) + (if (talks.size >= 300) "+" else ""),
                                Modifier.padding(horizontal = rowPadH, vertical = 8.dp),
                                color = if (colors.polished) colors.accent else colors.dim,
                            )
                        }
                        items(talks, key = { "stk_${it.id}" }) { tk ->
                            TalkRow(
                                talk = tk,
                                app = app,
                                activity = activity,
                                notePreview = true,
                                onClick = {
                                    focusManager.clearFocus()
                                    activity.openTalk(tk)
                                },
                                onLongPress = { rowMenuTalk = tk },
                            )
                        }
                    }
                }
            }
            Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
        }

        if (langMenu) {
            LanguageFilterMenu(settings.langFilter, onPick = { app.prefs.setLangFilter(it) }, onDismiss = { langMenu = false })
        }
        if (typeMenu) {
            TypeFilterMenu(settings.typeFilter, onPick = { app.prefs.setTypeFilter(it) }, onDismiss = { typeMenu = false })
        }
        rowMenuTalk?.let { t ->
            TalkMenu(
                talk = t,
                app = app,
                activity = activity,
                nav = nav,
                onDismiss = { rowMenuTalk = null },
                onPickCollection = { pickCollectionTalkId = t.id },
                onEditNote = { editNoteTalkId = t.id },
            )
        }
        pickCollectionTalkId?.let { tid ->
            CollectionPickerSheet(talkId = tid, app = app, onDismiss = { pickCollectionTalkId = null })
        }
        editNoteTalkId?.let { tid ->
            TextPrompt(
                title = stringResource(R.string.personal_note),
                initial = app.store.stateOf(tid).note,
                multiline = true,
                allowEmpty = true,
                onDone = { txt -> activity.saveNote(tid, txt); editNoteTalkId = null },
                onCancel = { editNoteTalkId = null },
            )
        }
    }
}

@Composable
fun ThemeDetailScreen(
    nav: Nav,
    app: App,
    activity: MainActivity,
    themeKey: String,
    customQuery: String,
    customTitle: String,
) {
    val settings by app.prefs.settings.collectAsState()
    val states by app.store.states.collectAsState()
    val offlineIds = remember(states) { app.store.downloadedIds().toSet() }
    val catalogVersion by app.catalog.version.collectAsState()
    var sort by remember { mutableStateOf(SearchSort.RECENT) }
    var langMenu by remember { mutableStateOf(false) }
    var rowMenuTalk by remember { mutableStateOf<Talk?>(null) }
    var pickCollectionTalkId by remember { mutableStateOf<Int?>(null) }
    var editNoteTalkId by remember { mutableStateOf<Int?>(null) }

    BackHandler { nav.pop() }

    val theme = remember(themeKey) { Themes.byKey(themeKey) }
    val title = if (theme != null) stringResource(theme.titleRes) else customTitle.ifBlank { customQuery }

    val rawTalks by produceState<List<Talk>>(emptyList(), themeKey, customQuery, settings.langFilter, settings.hideShort, settings.offlineOnly, sort, catalogVersion) {
        value = withContext(Dispatchers.IO) {
            val lim = if (settings.offlineOnly) 1500 else 300
            if (theme != null) {
                app.catalog.themeTalks(theme, settings.langFilter, sort, settings.hideShort, limit = lim)
            } else {
                app.catalog.searchTalks(
                    rawQuery = customQuery,
                    langFilter = settings.langFilter,
                    sort = sort,
                    hideShort = settings.hideShort,
                    noteMatchIds = app.store.noteMatchIds(customQuery),
                    limit = lim,
                )
            }
        }
    }
    val talks = remember(rawTalks, settings.offlineOnly, offlineIds) {
        if (settings.offlineOnly) rawTalks.filter { it.id in offlineIds } else rawTalks
    }

    val sortLabel = stringResource(
        when (sort) {
            SearchSort.RECENT -> R.string.sort_recent
            SearchSort.LONGEST -> R.string.sort_longest
            SearchSort.RELEVANCE -> R.string.sort_relevance
        }
    )

    Page {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle(title, onBack = { nav.pop() })
            OfflineFilterBanner(settings.offlineOnly) { app.prefs.setOfflineOnly(false) }
            FilterBar(
                langFilter = settings.langFilter,
                typeFilter = "",
                onPickLang = { langMenu = true },
                onPickType = null,
                sortLabel = sortLabel,
                onCycleSort = {
                    sort = if (sort == SearchSort.RECENT) SearchSort.LONGEST else SearchSort.RECENT
                },
            )
            LazyColumn(
                Modifier.weight(1f),
                state = nav.listState("theme_${themeKey}_$customQuery"),
                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
            ) {
                if (theme != null) {
                    item(key = "sub") {
                        Small(
                            stringResource(theme.subtitleRes),
                            Modifier.padding(horizontal = rowPadH, vertical = 8.dp),
                            maxLines = 4,
                        )
                    }
                }
                if (talks.isEmpty()) {
                    item(key = "empty") { Hint(stringResource(R.string.search_nothing)) }
                }
                items(talks, key = { it.id }) { t ->
                    TalkRow(
                        talk = t,
                        app = app,
                        activity = activity,
                        onClick = { activity.openTalk(t) },
                        onLongPress = { rowMenuTalk = t },
                    )
                }
            }
            NowPlayingBar(app, activity, nav, onLongPress = { rowMenuTalk = it })
            Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
        }

        if (langMenu) {
            LanguageFilterMenu(settings.langFilter, onPick = { app.prefs.setLangFilter(it) }, onDismiss = { langMenu = false })
        }
        rowMenuTalk?.let { t ->
            TalkMenu(
                talk = t,
                app = app,
                activity = activity,
                nav = nav,
                onDismiss = { rowMenuTalk = null },
                onPickCollection = { pickCollectionTalkId = t.id },
                onEditNote = { editNoteTalkId = t.id },
            )
        }
        pickCollectionTalkId?.let { tid ->
            CollectionPickerSheet(talkId = tid, app = app, onDismiss = { pickCollectionTalkId = null })
        }
        editNoteTalkId?.let { tid ->
            TextPrompt(
                title = stringResource(R.string.personal_note),
                initial = app.store.stateOf(tid).note,
                multiline = true,
                allowEmpty = true,
                onDone = { txt -> activity.saveNote(tid, txt); editNoteTalkId = null },
                onCancel = { editNoteTalkId = null },
            )
        }
    }
}

@Composable
fun ThemesBrowseScreen(nav: Nav, app: App, activity: MainActivity) {
    val colors = LocalColors.current
    val settings by app.prefs.settings.collectAsState()
    val catalogVersion by app.catalog.version.collectAsState()
    var filterText by remember { mutableStateOf("") }
    var langMenu by remember { mutableStateOf(false) }
    var rowMenuTalk by remember { mutableStateOf<Talk?>(null) }
    var pickCollectionTalkId by remember { mutableStateOf<Int?>(null) }
    var editNoteTalkId by remember { mutableStateOf<Int?>(null) }

    val langCounts by produceState<Map<Int, Int>>(emptyMap(), catalogVersion) {
        value = withContext(Dispatchers.IO) { app.catalog.languageFilterCounts() }
    }

    val needle = remember(filterText) { com.freedomfighter.readersdharma.data.QueryParser.foldAscii(filterText).trim() }
    val canonPairs = Themes.CANONICAL.map { it to (stringResource(it.titleRes) to stringResource(it.subtitleRes)) }
    val emergentPairs = Themes.EMERGENT.map { it to (stringResource(it.titleRes) to stringResource(it.subtitleRes)) }

    val visibleCanon = remember(needle, canonPairs) {
        if (needle.isEmpty()) canonPairs
        else canonPairs.filter { (_, ts) ->
            com.freedomfighter.readersdharma.data.QueryParser.foldAscii(ts.first + " " + ts.second).contains(needle)
        }
    }
    val visibleEmergent = remember(needle, emergentPairs) {
        if (needle.isEmpty()) emergentPairs
        else emergentPairs.filter { (_, ts) ->
            com.freedomfighter.readersdharma.data.QueryParser.foldAscii(ts.first + " " + ts.second).contains(needle)
        }
    }

    BackHandler { nav.pop() }
    Page {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle(
                stringResource(R.string.explore_by_theme),
                onBack = { nav.pop() },
                trailing = "⌕",
                onTrailing = { nav.push(Screen.Search) },
            )
            ReaderTextField(
                value = filterText,
                onValueChange = { filterText = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = rowPadH, vertical = 10.dp),
                placeholder = stringResource(R.string.filter_themes_hint, Themes.ALL.size),
            )
            Rule()
            FilterBar(
                langFilter = settings.langFilter,
                typeFilter = "",
                onPickLang = { langMenu = true },
                onPickType = null,
            )
            LazyColumn(
                Modifier.weight(1f),
                state = nav.listState("themes_browse"),
                contentPadding = PaddingValues(top = 4.dp, bottom = 18.dp),
            ) {
                if (visibleCanon.isEmpty() && visibleEmergent.isEmpty()) {
                    item(key = "empty") { Hint(stringResource(R.string.search_nothing)) }
                }
                if (visibleCanon.isNotEmpty()) {
                    item(key = "hdr_canon") {
                        Small(
                            stringResource(R.string.discover_themes_canon, visibleCanon.size),
                            Modifier.padding(horizontal = rowPadH, vertical = 10.dp),
                            color = if (colors.polished) colors.accent else colors.dim,
                        )
                    }
                    items(visibleCanon, key = { "c_${it.first.key}" }) { (th, ts) ->
                        TextRow(
                            ts.first,
                            maxLines = 2,
                            secondaryMaxLines = 2,
                            secondary = ts.second,
                        ) { nav.push(Screen.ThemeDetail(themeKey = th.key)) }
                    }
                }
                if (visibleEmergent.isNotEmpty()) {
                    item(key = "hdr_emergent") {
                        Spacer(Modifier.height(6.dp))
                        Small(
                            stringResource(R.string.discover_themes_emergent, visibleEmergent.size),
                            Modifier.padding(horizontal = rowPadH, vertical = 10.dp),
                            color = if (colors.polished) colors.accent else colors.dim,
                        )
                    }
                    items(visibleEmergent, key = { "e_${it.first.key}" }) { (th, ts) ->
                        TextRow(
                            ts.first,
                            maxLines = 2,
                            secondaryMaxLines = 2,
                            secondary = ts.second,
                        ) { nav.push(Screen.ThemeDetail(themeKey = th.key)) }
                    }
                }
            }
            NowPlayingBar(app, activity, nav, onLongPress = { rowMenuTalk = it })
            Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
        }

        if (langMenu) {
            LanguageFilterMenu(
                current = settings.langFilter,
                onPick = { app.prefs.setLangFilter(it) },
                onDismiss = { langMenu = false },
                counts = langCounts,
            )
        }
        rowMenuTalk?.let { t ->
            TalkMenu(
                talk = t,
                app = app,
                activity = activity,
                nav = nav,
                onDismiss = { rowMenuTalk = null },
                onPickCollection = { pickCollectionTalkId = t.id },
                onEditNote = { editNoteTalkId = t.id },
            )
        }
        pickCollectionTalkId?.let { tid ->
            CollectionPickerSheet(talkId = tid, app = app, onDismiss = { pickCollectionTalkId = null })
        }
        editNoteTalkId?.let { tid ->
            TextPrompt(
                title = stringResource(R.string.personal_note),
                initial = app.store.stateOf(tid).note,
                multiline = true,
                allowEmpty = true,
                onDone = { txt -> activity.saveNote(tid, txt); editNoteTalkId = null },
                onCancel = { editNoteTalkId = null },
            )
        }
    }
}
