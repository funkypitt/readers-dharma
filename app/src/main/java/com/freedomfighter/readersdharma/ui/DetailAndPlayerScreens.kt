package com.freedomfighter.readersdharma.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.freedomfighter.readers.speech.share.ModelFiles
import com.freedomfighter.readers.speech.summary.SummaryModel
import com.freedomfighter.readers.speech.translate.TranslateModel
import com.freedomfighter.readers.speech.whisper.Models
import com.freedomfighter.readersdharma.App
import com.freedomfighter.readersdharma.BuildConfig
import com.freedomfighter.readersdharma.MainActivity
import com.freedomfighter.readersdharma.R
import com.freedomfighter.readersdharma.TranscribeService
import com.freedomfighter.readersdharma.data.CatalogStats
import com.freedomfighter.readersdharma.data.Chapters
import com.freedomfighter.readersdharma.data.DHARMASEED_DONATION_URL
import com.freedomfighter.readersdharma.data.DharmaLanguages
import com.freedomfighter.readersdharma.data.Exports
import com.freedomfighter.readersdharma.data.FontChoice
import com.freedomfighter.readersdharma.data.LookMode
import com.freedomfighter.readersdharma.data.Prefs
import com.freedomfighter.readersdharma.data.Retreat
import com.freedomfighter.readersdharma.data.Talk
import com.freedomfighter.readersdharma.data.TalkState
import com.freedomfighter.readersdharma.data.Teacher
import com.freedomfighter.readersdharma.data.TextSize
import com.freedomfighter.readersdharma.data.Venue
import com.freedomfighter.readersdharma.data.clock
import com.freedomfighter.readersdharma.data.languageChoices
import com.freedomfighter.readersdharma.data.spoken
import com.freedomfighter.readersdharma.net.CatalogSyncService
import com.freedomfighter.readersdharma.net.DownloadService
import com.freedomfighter.readersdharma.net.Shelf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

// ---------------------------------------------------------------------------------------------
// Teacher, Retreat, Venue, Collection & Notes screens
// ---------------------------------------------------------------------------------------------

private data class RetreatGroup(val retreatId: Int, val name: String, val date: String, val talks: List<Talk>)

@Composable
fun TeacherScreen(nav: Nav, app: App, activity: MainActivity, teacherId: Int) {
    val context = LocalContext.current
    val typo = LocalTypo.current
    val colors = LocalColors.current
    val settings by app.prefs.settings.collectAsState()
    val followed by app.store.followedTeachers.collectAsState()
    val catalogVersion by app.catalog.version.collectAsState()

    var query by remember(teacherId) { mutableStateOf("") }
    var groupByRetreat by remember(teacherId) { mutableStateOf(true) }
    var bioUnfolded by remember(teacherId) { mutableStateOf(false) }
    var bioOverflows by remember(teacherId) { mutableStateOf(false) }
    var teacherLangMenu by remember { mutableStateOf(false) }
    var teacherLangFilter by remember(teacherId) { mutableIntStateOf(settings.langFilter) }
    var rowMenuTalk by remember { mutableStateOf<Talk?>(null) }
    var pickCollectionTalkId by remember { mutableStateOf<Int?>(null) }
    var editNoteTalkId by remember { mutableStateOf<Int?>(null) }

    BackHandler { nav.pop() }

    val teacher by produceState<Teacher?>(null, teacherId, catalogVersion) {
        value = withContext(Dispatchers.IO) { app.catalog.teacher(teacherId) }
    }
    val teacherLangCounts by produceState<Map<Int, Int>>(emptyMap(), teacherId, catalogVersion) {
        val counts = withContext(Dispatchers.IO) { app.catalog.teacherLanguageCounts(teacherId) }
        if (teacherLangFilter != 0 && (counts[teacherLangFilter] ?: 0) == 0) {
            teacherLangFilter = 0
        }
        value = counts
    }
    val states by app.store.states.collectAsState()
    val offlineIds = remember(states) { app.store.downloadedIds().toSet() }
    val rawTalks by produceState<List<Talk>>(emptyList(), teacherId, query, settings.hideShort, teacherLangFilter, catalogVersion) {
        value = withContext(Dispatchers.IO) { app.catalog.talksOfTeacher(teacherId, query, settings.hideShort, teacherLangFilter) }
    }
    val talks = remember(rawTalks, settings.offlineOnly, offlineIds) {
        if (settings.offlineOnly) rawTalks.filter { it.id in offlineIds } else rawTalks
    }

    val loadedTeacher = teacher ?: return
    val isFollowed = teacherId in followed

    val groups = remember(talks, groupByRetreat, query) {
        if (!groupByRetreat || query.isNotBlank()) emptyList()
        else {
            val byRetreat = talks.groupBy { if (it.retreatId > 1 && it.retreatName.isNotBlank()) it.retreatId else 0 }
            val named = byRetreat.filterKeys { it != 0 }.map { (rid, list) ->
                val chronological = list.sortedWith(compareBy<Talk> { it.recSec }.thenBy { it.id })
                RetreatGroup(rid, list.first().retreatName, chronological.first().recDate, chronological)
            }.sortedByDescending { it.talks.maxOfOrNull { tk -> tk.recSec } ?: 0L }
            val standalone = byRetreat[0].orEmpty()
            if (named.size < 2) emptyList()
            else if (standalone.isEmpty()) named
            else named + RetreatGroup(0, "", "", standalone)
        }
    }

    Page {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle(
                loadedTeacher.name,
                onBack = { nav.pop() },
                actions = listOf((if (isFollowed) STAR else "☆") to { app.store.toggleFollowTeacher(teacherId) }),
            )
            OfflineFilterBanner(settings.offlineOnly) { app.prefs.setOfflineOnly(false) }
            LazyColumn(
                Modifier.weight(1f),
                state = nav.listState("teacher_$teacherId"),
                contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
            ) {
                item(key = "header") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = rowPadH)
                            .padding(bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (settings.showTeacherPhotos || colors.polished) {
                            TeacherAvatar(
                                teacherId = loadedTeacher.id,
                                name = loadedTeacher.name,
                                photo = loadedTeacher.photo,
                                size = 76.dp,
                                showPhoto = settings.showTeacherPhotos,
                            )
                            Spacer(Modifier.width(16.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            T(loadedTeacher.name, align = TextAlign.Start, maxLines = 2, heading = colors.polished)
                            Small(
                                pluralStringResource(R.plurals.talks_n, talks.size, talks.size),
                                Modifier.padding(top = 3.dp),
                            )
                        }
                    }
                    if (loadedTeacher.bio.isNotBlank()) {
                        LinkedText(
                            loadedTeacher.bio,
                            Modifier.padding(horizontal = rowPadH, vertical = 4.dp),
                            size = typo.title,
                            maxLines = if (bioUnfolded) Int.MAX_VALUE else 5,
                            onOverflow = { if (!bioUnfolded) bioOverflows = it },
                            onCopied = { activity.toast(context.getString(R.string.copied)) },
                        )
                        if (bioOverflows && !bioUnfolded) {
                            Small(
                                stringResource(R.string.read_on),
                                Modifier.fillMaxWidth().tileCard().noRippleClickable { bioUnfolded = true }
                                    .padding(horizontal = if (colors.tiles) rowPadH - tileGap else rowPadH, vertical = 8.dp),
                                maxLines = 1,
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Box(Modifier.weight(1f)) {
                            Side(end = BuildConfig.PLAY_STORE) {
                                TextRow(
                                    stringResource(if (isFollowed) R.string.teacher_followed else R.string.follow_teacher),
                                    inverted = isFollowed,
                                    size = typo.title,
                                ) { app.store.toggleFollowTeacher(teacherId) }
                            }
                        }
                        if (!BuildConfig.PLAY_STORE) Box(Modifier.weight(1f)) {
                            Side(start = false) {
                                TextRow(
                                    stringResource(R.string.dana_short),
                                    secondary = if (loadedTeacher.hasDirectDana) loadedTeacher.name else "Dharma Seed",
                                    size = typo.title,
                                ) { activity.openExternalUrl(loadedTeacher.effectiveDanaUrl) }
                            }
                        }
                    }
                    if (loadedTeacher.website.isNotBlank()) {
                        TextRow(stringResource(R.string.website), secondary = cut(loadedTeacher.website), size = typo.title) {
                            activity.openExternalUrl(loadedTeacher.website)
                        }
                    }
                    Rule(Modifier.padding(vertical = 4.dp))
                    ReaderTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = rowPadH, vertical = 10.dp),
                        placeholder = stringResource(R.string.search_in_teacher_hint),
                    )
                    Rule()
                    val multiLang = teacherLangCounts.keys.count { it != 0 } > 1 || teacherLangFilter != 0
                    val showGroupToggle = talks.size > 8 && query.isBlank()
                    if (multiLang || showGroupToggle) {
                        val tLangName = if (teacherLangFilter == 0) stringResource(R.string.lang_all)
                        else DharmaLanguages.FILTERS.firstOrNull { it.id == teacherLangFilter }?.name.orEmpty().ifBlank { stringResource(R.string.lang_all) }
                        Row(Modifier.fillMaxWidth()) {
                            if (multiLang) {
                                Box(Modifier.weight(1f)) {
                                    Side(end = !showGroupToggle) {
                                        TextRow(
                                            tLangName,
                                            secondary = stringResource(R.string.filter_language),
                                            size = typo.title,
                                        ) { teacherLangMenu = true }
                                    }
                                }
                            }
                            if (showGroupToggle) {
                                Box(Modifier.weight(1f)) {
                                    Side(start = !multiLang, end = true) {
                                        TextRow(
                                            stringResource(if (groupByRetreat && groups.isNotEmpty()) R.string.by_retreat else R.string.by_date),
                                            secondary = stringResource(R.string.presentation),
                                            size = typo.title,
                                        ) { groupByRetreat = !groupByRetreat }
                                    }
                                }
                            }
                        }
                        Rule()
                    }
                }

                if (groups.isNotEmpty()) {
                    val openSet = nav.openTeacherGroups[teacherId] ?: setOf(groups.first().retreatId)
                    groups.forEach { g ->
                        val isOpen = g.retreatId in openSet
                        item(key = "grp_${g.retreatId}") {
                            val heading = if (g.retreatId == 0) stringResource(R.string.standalone_talks) else g.name
                            val sub = listOf(g.date, pluralStringResource(R.plurals.talks_n, g.talks.size, g.talks.size))
                                .filter { it.isNotBlank() }.joinToString(" · ")
                            TextRow((if (isOpen) "▾ " else "▸ ") + heading, maxLines = 2, secondary = sub) {
                                nav.openTeacherGroups[teacherId] = if (isOpen) openSet - g.retreatId else openSet + g.retreatId
                            }
                        }
                        if (isOpen) {
                            items(g.talks, key = { "gtk_${g.retreatId}_${it.id}" }) { tk ->
                                TalkRow(
                                    talk = tk,
                                    app = app,
                                    activity = activity,
                                    withTeacher = false,
                                    onClick = { activity.openTalk(tk) },
                                    onLongPress = { rowMenuTalk = tk },
                                )
                            }
                        }
                    }
                } else {
                    if (talks.isEmpty()) item(key = "empty") { Hint(stringResource(R.string.search_nothing)) }
                    items(talks, key = { it.id }) { tk ->
                        TalkRow(
                            talk = tk,
                            app = app,
                            activity = activity,
                            withTeacher = false,
                            onClick = { activity.openTalk(tk) },
                            onLongPress = { rowMenuTalk = tk },
                        )
                    }
                }
            }
            NowPlayingBar(app, activity, nav, onLongPress = { rowMenuTalk = it })
            Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
        }

        if (teacherLangMenu) {
            LanguageFilterMenu(
                current = teacherLangFilter,
                onPick = { teacherLangFilter = it },
                onDismiss = { teacherLangMenu = false },
                counts = teacherLangCounts,
                onlyAvailable = true,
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

@Composable
fun RetreatScreen(nav: Nav, app: App, activity: MainActivity, retreatId: Int) {
    val typo = LocalTypo.current
    val states by app.store.states.collectAsState()
    val catalogVersion by app.catalog.version.collectAsState()
    var rowMenuTalk by remember { mutableStateOf<Talk?>(null) }
    var pickCollectionTalkId by remember { mutableStateOf<Int?>(null) }
    var editNoteTalkId by remember { mutableStateOf<Int?>(null) }
    var confirmBatchDownload by remember { mutableStateOf(false) }
    BackHandler { nav.pop() }

    val retreat by produceState<Retreat?>(null, retreatId, catalogVersion) {
        value = withContext(Dispatchers.IO) { app.catalog.retreat(retreatId) }
    }
    val talks by produceState<List<Talk>>(emptyList(), retreatId, catalogVersion) {
        value = withContext(Dispatchers.IO) { app.catalog.talksOfRetreat(retreatId) }
    }
    val r = retreat ?: return
    val missingOffline = remember(talks, states) { talks.filter { states[it.id]?.downloaded != true } }
    val readyOfflineCount = remember(talks, states) { talks.count { states[it.id]?.downloaded == true } }

    Page {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle(r.name, onBack = { nav.pop() })
            LazyColumn(
                Modifier.weight(1f),
                state = nav.listState("retreat_$retreatId"),
                contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
            ) {
                item(key = "hdr") {
                    T(r.name, Modifier.padding(horizontal = rowPadH), align = TextAlign.Start, maxLines = 4)
                    val dates = listOf(r.startDate, r.endDate.takeIf { it != r.startDate }.orEmpty())
                        .filter { it.isNotBlank() }.joinToString(" → ")
                    Small(
                        listOf(dates, pluralStringResource(R.plurals.talks_n, talks.size, talks.size))
                            .filter { it.isNotBlank() }.joinToString(" · "),
                        Modifier.padding(horizontal = rowPadH).padding(top = 4.dp, bottom = 8.dp),
                    )
                    if (r.venueId > 0 && r.venueName.isNotBlank()) {
                        TextRow(r.venueName, secondary = stringResource(R.string.go_to_center), size = typo.title) {
                            nav.push(Screen.VenueDetail(r.venueId))
                        }
                    }
                    if (talks.isNotEmpty()) {
                        if (missingOffline.isEmpty()) {
                            TextRow("✓ " + stringResource(R.string.all_ready_offline), size = typo.title)
                        } else {
                            TextRow(
                                "↓ " + stringResource(R.string.download_all_offline),
                                secondary = pluralStringResource(R.plurals.talks_n, missingOffline.size, missingOffline.size),
                                size = typo.title,
                            ) {
                                if (missingOffline.size == 1) activity.downloadMany(missingOffline)
                                else confirmBatchDownload = true
                            }
                        }
                        val expLive = Exports.FolderExportLive
                        val exportSub = when {
                            missingOffline.isEmpty() ->
                                pluralStringResource(R.plurals.retreat_apps_count_hint, readyOfflineCount, readyOfflineCount)
                            readyOfflineCount == 0 ->
                                stringResource(R.string.retreat_apps_direct_hint, talks.size)
                            else ->
                                stringResource(R.string.retreat_apps_mixed_hint, readyOfflineCount, missingOffline.size)
                        }
                        if (expLive.running) {
                            TextRow(
                                stringResource(R.string.export_folder_progress, expLive.current, expLive.total, expLive.percent),
                                secondary = stringResource(R.string.stop_download),
                                size = typo.title,
                            ) { Exports.FolderExportLive.cancel() }
                        } else {
                            TextRow(
                                "↗ " + stringResource(R.string.export_folder_mp3),
                                secondary = exportSub,
                                size = typo.title,
                            ) { activity.exportTalksFolder(r.name, talks) }
                        }
                    }
                    if (r.description.isNotBlank()) {
                        LinkedText(
                            r.description,
                            Modifier.padding(horizontal = rowPadH, vertical = 6.dp),
                            size = typo.title,
                            maxLines = 10,
                        )
                    }
                    Rule(Modifier.padding(vertical = 6.dp))
                }
                items(talks, key = { it.id }) { tk ->
                    TalkRow(
                        talk = tk,
                        app = app,
                        activity = activity,
                        onClick = { activity.openTalk(tk) },
                        onLongPress = { rowMenuTalk = tk },
                    )
                }
            }
            NowPlayingBar(app, activity, nav, onLongPress = { rowMenuTalk = it })
            Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
        }
        if (confirmBatchDownload) {
            TextMenu(
                r.name,
                listOf(
                    MenuItem(
                        "↓ " + stringResource(R.string.download_all_offline),
                        secondary = pluralStringResource(R.plurals.talks_n, missingOffline.size, missingOffline.size),
                        inverted = true,
                    ) { activity.downloadMany(missingOffline) },
                ),
                onDismiss = { confirmBatchDownload = false },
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

@Composable
fun VenueScreen(nav: Nav, app: App, activity: MainActivity, venueId: Int) {
    val typo = LocalTypo.current
    val catalogVersion by app.catalog.version.collectAsState()
    var showTalks by remember(venueId) { mutableStateOf(false) }
    var rowMenuTalk by remember { mutableStateOf<Talk?>(null) }
    var pickCollectionTalkId by remember { mutableStateOf<Int?>(null) }
    var editNoteTalkId by remember { mutableStateOf<Int?>(null) }
    BackHandler { nav.pop() }

    val venue by produceState<Venue?>(null, venueId, catalogVersion) {
        value = withContext(Dispatchers.IO) { app.catalog.venue(venueId) }
    }
    val initialLists by produceState<Pair<List<Retreat>, List<Talk>>?>(null, venueId, catalogVersion) {
        value = withContext(Dispatchers.IO) {
            val r = app.catalog.retreatsOfVenue(venueId)
            val t = if (r.isEmpty()) app.catalog.talksOfVenue(venueId) else emptyList()
            r to t
        }
    }
    val retreats = initialLists?.first.orEmpty()
    val extraTalks by produceState<List<Talk>>(emptyList(), venueId, showTalks, retreats.isNotEmpty(), catalogVersion) {
        value = if (showTalks && retreats.isNotEmpty()) {
            withContext(Dispatchers.IO) { app.catalog.talksOfVenue(venueId) }
        } else emptyList()
    }
    val talks = if (retreats.isEmpty()) initialLists?.second.orEmpty() else extraTalks
    val v = venue ?: return

    Page {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle(v.name, onBack = { nav.pop() })
            LazyColumn(
                Modifier.weight(1f),
                state = nav.listState("venue_$venueId"),
                contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
            ) {
                item(key = "hdr") {
                    T(v.name, Modifier.padding(horizontal = rowPadH), align = TextAlign.Start, maxLines = 3)
                    Small(
                        listOf(v.location, pluralStringResource(R.plurals.talks_n, v.talkCount, v.talkCount))
                            .filter { it.isNotBlank() }.joinToString(" · "),
                        Modifier.padding(horizontal = rowPadH).padding(top = 4.dp, bottom = 8.dp),
                    )
                    if (v.description.isNotBlank()) {
                        LinkedText(v.description, Modifier.padding(horizontal = rowPadH, vertical = 6.dp), size = typo.title, maxLines = 8)
                    }
                    if (v.website.isNotBlank()) {
                        TextRow(stringResource(R.string.website), secondary = cut(v.website), size = typo.title) {
                            activity.openExternalUrl(v.website)
                        }
                    }
                    if (retreats.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                            Box(Modifier.weight(1f)) {
                                Side(end = false) {
                                    TextRow(stringResource(R.string.tab_retreats), inverted = !showTalks, size = typo.title) { showTalks = false }
                                }
                            }
                            Box(Modifier.weight(1f)) {
                                Side(start = false) {
                                    TextRow(stringResource(R.string.view_latest), inverted = showTalks, size = typo.title) { showTalks = true }
                                }
                            }
                        }
                    }
                    Rule(Modifier.padding(vertical = 4.dp))
                }
                if (!showTalks && retreats.isNotEmpty()) {
                    items(retreats, key = { "vr_${it.id}" }) { r ->
                        TextRow(
                            r.name,
                            maxLines = 2,
                            secondary = listOf(r.startDate, pluralStringResource(R.plurals.talks_n, r.talkCount, r.talkCount))
                                .filter { it.isNotBlank() }.joinToString(" · "),
                        ) { nav.push(Screen.RetreatDetail(r.id)) }
                    }
                } else {
                    items(talks, key = { "vt_${it.id}" }) { tk ->
                        TalkRow(
                            talk = tk,
                            app = app,
                            activity = activity,
                            onClick = { activity.openTalk(tk) },
                            onLongPress = { rowMenuTalk = tk },
                        )
                    }
                }
            }
            NowPlayingBar(app, activity, nav, onLongPress = { rowMenuTalk = it })
            Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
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
fun CollectionDetailScreen(nav: Nav, app: App, activity: MainActivity, collectionId: String) {
    val typo = LocalTypo.current
    val collections by app.store.collections.collectAsState()
    val states by app.store.states.collectAsState()
    val catalogVersion by app.catalog.version.collectAsState()
    val col = collections.firstOrNull { it.id == collectionId }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmBatchDownload by remember { mutableStateOf(false) }
    var rowMenuTalk by remember { mutableStateOf<Talk?>(null) }
    var pickCollectionTalkId by remember { mutableStateOf<Int?>(null) }
    var editNoteTalkId by remember { mutableStateOf<Int?>(null) }

    BackHandler { nav.pop() }
    if (col == null) {
        LaunchedEffect(Unit) { nav.pop() }
        return
    }

    val talks by produceState<List<Talk>>(emptyList(), col.talkIds, catalogVersion) {
        value = withContext(Dispatchers.IO) {
            val map = app.catalog.talksByIds(col.talkIds)
            col.talkIds.mapNotNull { map[it] }
        }
    }
    val missingOffline = remember(talks, states) { talks.filter { states[it.id]?.downloaded != true } }
    val readyOfflineCount = remember(talks, states) { talks.count { states[it.id]?.downloaded == true } }

    Page {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle(
                col.name,
                onBack = { nav.pop() },
                trailing = "⋯",
                onTrailing = { menu = true },
            )
            LazyColumn(
                Modifier.weight(1f),
                state = nav.listState("col_$collectionId"),
                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
            ) {
                if (talks.isEmpty()) {
                    item { Hint(stringResource(R.string.empty_collection_detail)) }
                } else {
                    item(key = "col_offline") {
                        TextRow(
                            "↗ " + stringResource(R.string.share_collection),
                            secondary = stringResource(R.string.share_for_users_hint),
                            size = typo.title,
                        ) { activity.offerShareCollection(col, talks) }
                        if (missingOffline.isEmpty()) {
                            TextRow("✓ " + stringResource(R.string.all_ready_offline), size = typo.title)
                        } else {
                            TextRow(
                                "↓ " + stringResource(R.string.download_all_offline),
                                secondary = pluralStringResource(R.plurals.talks_n, missingOffline.size, missingOffline.size),
                                size = typo.title,
                            ) {
                                if (missingOffline.size == 1) activity.downloadMany(missingOffline)
                                else confirmBatchDownload = true
                            }
                        }
                        val expLive = Exports.FolderExportLive
                        val exportSub = when {
                            missingOffline.isEmpty() ->
                                pluralStringResource(R.plurals.retreat_apps_count_hint, readyOfflineCount, readyOfflineCount)
                            readyOfflineCount == 0 ->
                                stringResource(R.string.retreat_apps_direct_hint, talks.size)
                            else ->
                                stringResource(R.string.retreat_apps_mixed_hint, readyOfflineCount, missingOffline.size)
                        }
                        if (expLive.running) {
                            TextRow(
                                stringResource(R.string.export_folder_progress, expLive.current, expLive.total, expLive.percent),
                                secondary = stringResource(R.string.stop_download),
                                size = typo.title,
                            ) { Exports.FolderExportLive.cancel() }
                        } else {
                            TextRow(
                                "↗ " + stringResource(R.string.export_folder_mp3),
                                secondary = exportSub,
                                size = typo.title,
                            ) { activity.exportTalksFolder(col.name, talks) }
                        }
                        Rule(Modifier.padding(vertical = 4.dp))
                    }
                }
                items(talks, key = { it.id }) { tk ->
                    TalkRow(
                        talk = tk,
                        app = app,
                        activity = activity,
                        notePreview = true,
                        onClick = { activity.openTalk(tk) },
                        onLongPress = { rowMenuTalk = tk },
                    )
                }
            }
            NowPlayingBar(app, activity, nav, onLongPress = { rowMenuTalk = it })
            Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
        }

        if (confirmBatchDownload) {
            TextMenu(
                col.name,
                listOf(
                    MenuItem(
                        "↓ " + stringResource(R.string.download_all_offline),
                        secondary = pluralStringResource(R.plurals.talks_n, missingOffline.size, missingOffline.size),
                        inverted = true,
                    ) { activity.downloadMany(missingOffline) },
                ),
                onDismiss = { confirmBatchDownload = false },
            )
        }
        if (menu) {
            TextMenu(
                col.name,
                buildList {
                    if (talks.isNotEmpty()) {
                        add(
                            MenuItem(
                                stringResource(R.string.share_collection),
                                secondary = stringResource(R.string.share_for_users_hint),
                            ) { activity.offerShareCollection(col, talks) }
                        )
                        val exportSub = when {
                            missingOffline.isEmpty() ->
                                pluralStringResource(R.plurals.retreat_apps_count_hint, readyOfflineCount, readyOfflineCount)
                            readyOfflineCount == 0 ->
                                stringResource(R.string.retreat_apps_direct_hint, talks.size)
                            else ->
                                stringResource(R.string.retreat_apps_mixed_hint, readyOfflineCount, missingOffline.size)
                        }
                        add(
                            MenuItem(
                                stringResource(R.string.export_folder_mp3),
                                secondary = exportSub,
                            ) { activity.exportTalksFolder(col.name, talks) }
                        )
                    }
                    if (missingOffline.isNotEmpty()) {
                        add(
                            MenuItem(
                                stringResource(R.string.download_all_offline),
                                secondary = pluralStringResource(R.plurals.talks_n, missingOffline.size, missingOffline.size),
                            ) { activity.downloadMany(missingOffline) }
                        )
                    }
                    add(MenuItem(stringResource(R.string.rename_collection)) { renaming = true })
                    add(MenuItem(stringResource(R.string.delete_collection)) {
                        app.store.deleteCollection(col.id)
                        nav.pop()
                    })
                },
                onDismiss = { menu = false },
            )
        }
        if (renaming) {
            TextPrompt(
                title = stringResource(R.string.rename_collection),
                initial = col.name,
                selectAll = true,
                onDone = { name -> app.store.renameCollection(col.id, name); renaming = false },
                onCancel = { renaming = false },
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

@Composable
fun NotesListScreen(nav: Nav, app: App, activity: MainActivity) {
    val states by app.store.states.collectAsState()
    val catalogVersion by app.catalog.version.collectAsState()
    var rowMenuTalk by remember { mutableStateOf<Talk?>(null) }
    var pickCollectionTalkId by remember { mutableStateOf<Int?>(null) }
    var editNoteTalkId by remember { mutableStateOf<Int?>(null) }
    BackHandler { nav.pop() }

    val notedIds = remember(states) { app.store.notedIds() }
    val talks by produceState<List<Talk>>(emptyList(), notedIds, catalogVersion) {
        value = withContext(Dispatchers.IO) {
            val map = app.catalog.talksByIds(notedIds)
            notedIds.mapNotNull { map[it] }
        }
    }

    Page {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle(stringResource(R.string.personal_notes_list), onBack = { nav.pop() })
            LazyColumn(
                Modifier.weight(1f),
                state = nav.listState("notes_list"),
                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
            ) {
                items(talks, key = { it.id }) { tk ->
                    TalkRow(
                        talk = tk,
                        app = app,
                        activity = activity,
                        notePreview = true,
                        onClick = { activity.openTalk(tk) },
                        onLongPress = { rowMenuTalk = tk },
                    )
                }
            }
            NowPlayingBar(app, activity, nav, onLongPress = { rowMenuTalk = it })
            Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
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

// ---------------------------------------------------------------------------------------------
// PlayerScreen + TranscribeSheet + SettingsScreen
// ---------------------------------------------------------------------------------------------

@Composable
fun PlayerScreen(nav: Nav, app: App, activity: MainActivity, talkId: Int) {
    val context = LocalContext.current
    val typo = LocalTypo.current
    val colors = LocalColors.current
    val tick = rememberTick()
    val settings by app.prefs.settings.collectAsState()
    val states by app.store.states.collectAsState()
    val collections by app.store.collections.collectAsState()
    val catalogVersion by app.catalog.version.collectAsState()

    val talk by produceState<Talk?>(null, talkId, catalogVersion) {
        value = withContext(Dispatchers.IO) { app.catalog.talk(talkId) }
    }
    val loadedTalk = talk
    val teacher by produceState<Teacher?>(null, loadedTalk?.teacherId, catalogVersion) {
        val tid = loadedTalk?.teacherId ?: 0
        value = if (tid > 0) withContext(Dispatchers.IO) { app.catalog.teacher(tid) } else null
    }

    var menu by remember { mutableStateOf(false) }
    var showChapters by remember { mutableStateOf(false) }
    var pickCollection by remember { mutableStateOf(false) }
    var editNote by remember { mutableStateOf(false) }

    BackHandler { nav.pop() }
    if (loadedTalk == null) return

    val st = states[talkId] ?: app.store.stateOf(talkId)
    val inCollections = remember(collections, talkId) { app.store.collectionsContaining(talkId) }
    val ui = activity.ui
    val current = ui.mediaId == talkId
    val playing = current && ui.playing

    var tapped by remember(talkId) { mutableStateOf(false) }
    LaunchedEffect(tapped, playing) {
        if (tapped) {
            if (!playing) delay(2500)
            tapped = false
        }
    }
    val waiting = !playing && ((current && ui.waiting) || tapped)
    val pos = if (current) ui.positionMs else st.positionMs
    val dur = when {
        current && ui.durationMs > 0 -> ui.durationMs
        st.durationMs > 0 -> st.durationMs
        else -> loadedTalk.durationMs
    }
    val live = DownloadService.Live

    Page {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle(
                title = loadedTalk.teacherName.ifBlank { stringResource(R.string.app_name) },
                onBack = { nav.pop() },
                onTitle = if (loadedTalk.teacherId > 0) ({ nav.push(Screen.TeacherDetail(loadedTalk.teacherId)) }) else null,
                showChevron = false,
                trailing = "⋯",
                onTrailing = { menu = true },
                actions = listOf((if (st.starred) STAR else "☆") to { activity.star(talkId, !st.starred) }),
            )
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                VSpace(10.dp)
                if ((settings.showTeacherPhotos || colors.polished) && loadedTalk.teacherName.isNotBlank()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = rowPadH)
                            .padding(bottom = 10.dp)
                            .then(
                                if (loadedTalk.teacherId > 0) {
                                    Modifier.noRippleClickable { nav.push(Screen.TeacherDetail(loadedTalk.teacherId)) }
                                } else Modifier
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TeacherAvatar(
                            teacherId = loadedTalk.teacherId,
                            name = loadedTalk.teacherName,
                            photo = teacher?.photo.orEmpty(),
                            size = 40.dp,
                            showPhoto = settings.showTeacherPhotos,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            T(loadedTalk.teacherName, size = typo.title, maxLines = 1, heading = colors.polished)
                            Small(stringResource(R.string.go_to_teacher), maxLines = 1)
                        }
                    }
                }
                T(loadedTalk.title, Modifier.padding(horizontal = rowPadH), align = TextAlign.Start, maxLines = 5, heading = colors.polished)
                val metaParts = listOf(
                    if (loadedTalk.recMs > 0) relativeDate(context, loadedTalk.recMs) else loadedTalk.recDate,
                    if (dur > 0) spoken(context, dur) else "",
                    if (loadedTalk.languageId != 1) DharmaLanguages.labelOf(loadedTalk.languageId) else "",
                    if (loadedTalk.recordingType != "Talk" && loadedTalk.recordingType.isNotBlank()) recordingTypeLabel(loadedTalk.recordingType) else "",
                ).filter { it.isNotBlank() }
                Small(
                    metaParts.joinToString(" · "),
                    Modifier.padding(horizontal = rowPadH).padding(top = 4.dp),
                    maxLines = 2,
                )

                if ((loadedTalk.retreatId > 1 && loadedTalk.retreatName.isNotBlank()) || loadedTalk.venueName.isNotBlank()) {
                    val contextLine = listOf(loadedTalk.venueName, loadedTalk.retreatName.takeIf { loadedTalk.retreatId > 1 }.orEmpty())
                        .filter { it.isNotBlank() }.joinToString(" · ")
                    if (colors.polished) {
                        Box(
                            Modifier
                                .padding(horizontal = rowPadH, vertical = 8.dp)
                                .noRippleClickable {
                                    if (loadedTalk.retreatId > 1 && loadedTalk.retreatName.isNotBlank()) {
                                        nav.push(Screen.RetreatDetail(loadedTalk.retreatId))
                                    } else if (loadedTalk.venueId > 0) {
                                        nav.push(Screen.VenueDetail(loadedTalk.venueId))
                                    }
                                }
                        ) {
                            Pill(contextLine + " →", accent = true)
                        }
                    } else {
                        Small(
                            contextLine + " →",
                            Modifier.fillMaxWidth()
                                .noRippleClickable {
                                    if (loadedTalk.retreatId > 1 && loadedTalk.retreatName.isNotBlank()) {
                                        nav.push(Screen.RetreatDetail(loadedTalk.retreatId))
                                    } else if (loadedTalk.venueId > 0) {
                                        nav.push(Screen.VenueDetail(loadedTalk.venueId))
                                    }
                                }
                                .padding(horizontal = rowPadH, vertical = 6.dp),
                            maxLines = 2,
                        )
                    }
                }

                VSpace(8.dp)
                Row(Modifier.fillMaxWidth().padding(horizontal = rowPadH), verticalAlignment = Alignment.CenterVertically) {
                    T(clock(pos), Modifier.weight(1f), size = typo.big, align = TextAlign.Start, maxLines = 1)
                    val chipShape = RoundedCornerShape(if (colors.polished) 12.dp else tileCorner)
                    val chip = if (colors.tiles) {
                        Modifier
                            .clip(chipShape)
                            .background(if (colors.polished) colors.tile2 else colors.tile)
                            .then(if (colors.polished) Modifier.border(1.dp, colors.border, chipShape) else Modifier)
                    } else Modifier
                    T(
                        speedLabel(settings.speed),
                        Modifier.padding(start = if (colors.tiles) 8.dp else 0.dp).then(chip).noRippleClickable {
                            tick()
                            val i = Prefs.SPEEDS.indexOf(settings.speed).let { if (it < 0) 1 else it }
                            activity.setSpeed(Prefs.SPEEDS[(i + 1) % Prefs.SPEEDS.size])
                        }.padding(horizontal = if (colors.tiles) 14.dp else 0.dp).padding(start = if (colors.tiles) 0.dp else 14.dp, top = 12.dp, bottom = 12.dp),
                        size = typo.title,
                        align = TextAlign.End,
                        maxLines = 1,
                    )
                    val dlChipLabel = when {
                        live.id == talkId -> "${live.percent}%"
                        talkId in live.waiting -> "…"
                        st.downloaded -> "✓ " + stringResource(R.string.tab_offline_short)
                        else -> "↓ " + stringResource(R.string.tab_offline_short)
                    }
                    T(
                        dlChipLabel,
                        Modifier.padding(start = if (colors.tiles) 8.dp else 0.dp).then(chip).noRippleClickable {
                            tick()
                            when {
                                live.id == talkId || talkId in live.waiting -> activity.cancelDownload(loadedTalk)
                                !st.downloaded -> activity.download(loadedTalk)
                                else -> menu = true
                            }
                        }.padding(horizontal = if (colors.tiles) 14.dp else 0.dp).padding(start = if (colors.tiles) 0.dp else 14.dp, top = 12.dp, bottom = 12.dp),
                        size = typo.title,
                        color = if (st.downloaded) colors.accent else colors.fg,
                        align = TextAlign.End,
                        maxLines = 1,
                    )
                    if (st.transcript) {
                        T(
                            stringResource(R.string.transcript_word),
                            Modifier.padding(start = if (colors.tiles) 8.dp else 0.dp).then(chip).noRippleClickable {
                                nav.push(Screen.Text(talkId))
                            }.padding(horizontal = if (colors.tiles) 14.dp else 0.dp).padding(start = if (colors.tiles) 0.dp else 18.dp, top = 12.dp, bottom = 12.dp),
                            size = typo.title,
                            align = TextAlign.End,
                            maxLines = 1,
                        )
                        T(
                            stringResource(R.string.read_short),
                            Modifier.padding(start = if (colors.tiles) 8.dp else 0.dp).then(chip).noRippleClickable {
                                nav.push(Screen.PagedRead(talkId))
                            }.padding(horizontal = if (colors.tiles) 14.dp else 0.dp).padding(start = if (colors.tiles) 0.dp else 18.dp, top = 12.dp, bottom = 12.dp),
                            size = typo.title,
                            align = TextAlign.End,
                            maxLines = 1,
                        )
                    }
                }

                var width by remember { mutableIntStateOf(1) }
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = rowPadH).height(44.dp)
                        .onSizeChanged { width = it.width }
                        .pointerInput(dur, current, talkId) {
                            detectTapGestures { o: Offset ->
                                if (dur > 0) {
                                    val p = (o.x / width * dur).toLong().coerceIn(0, dur)
                                    activity.seekOrPlay(loadedTalk, p)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Progress(if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f)
                }
                if (colors.polished && dur > 0) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = rowPadH).padding(bottom = 6.dp)) {
                        Small(clock(pos), Modifier.weight(1f), align = TextAlign.Start, maxLines = 1)
                        Small(clock(dur), align = TextAlign.End, maxLines = 1)
                    }
                }

                Row(Modifier.fillMaxWidth()) {
                    Box(Modifier.weight(1f)) {
                        Side(end = false) {
                            PlayerControl(stringResource(R.string.back5), Modifier.fillMaxWidth()) {
                                tick()
                                if (current) activity.seekBy(-5_000)
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        Side(start = false, end = false) {
                            PlayerControl(
                                when {
                                    playing -> "❚❚"
                                    waiting -> waitingLabel()
                                    else -> "▶"
                                },
                                Modifier.fillMaxWidth(),
                                inverted = playing || waiting,
                                primaryIdle = !playing && !waiting,
                            ) {
                                tick()
                                if (!playing && (st.downloaded || !settings.offlineOnly)) tapped = true
                                if (current) activity.toggle() else activity.play(loadedTalk)
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        Side(start = false, end = false) {
                            PlayerControl(stringResource(R.string.fwd10), Modifier.fillMaxWidth()) {
                                tick()
                                if (current) activity.seekBy(10_000)
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        Side(start = false) {
                            PlayerControl(stringResource(R.string.fwd30), Modifier.fillMaxWidth()) {
                                tick()
                                if (current) activity.seekBy(30_000)
                            }
                        }
                    }
                }

                val chapters = remember(loadedTalk.description, dur) { Chapters.parse(loadedTalk.description, dur) }
                if (chapters.isNotEmpty()) {
                    val here = Chapters.at(chapters, pos)
                    TextRow(
                        here?.title ?: stringResource(R.string.chapters),
                        secondary = stringResource(R.string.chapters_of, chapters.size),
                        size = typo.title,
                    ) { showChapters = true }
                    Chapters.next(chapters, pos)?.let { next ->
                        TextRow(
                            stringResource(R.string.next_chapter),
                            secondary = clock(next.startMs) + " · " + next.title,
                            size = typo.title,
                        ) { tick(); activity.seekOrPlay(loadedTalk, next.startMs) }
                    }
                }

                if (loadedTalk.description.isNotBlank()) {
                    Rule(Modifier.padding(vertical = 8.dp))
                    var unfolded by remember(talkId) { mutableStateOf(false) }
                    var overflows by remember(talkId) { mutableStateOf(false) }
                    LinkedText(
                        loadedTalk.description,
                        Modifier.padding(horizontal = rowPadH, vertical = 6.dp),
                        size = typo.title,
                        maxLines = if (unfolded) Int.MAX_VALUE else 8,
                        onOverflow = { if (!unfolded) overflows = it },
                        onCopied = { activity.toast(context.getString(R.string.copied)) },
                        durationMs = dur,
                        onTime = { ms -> tick(); activity.seekOrPlay(loadedTalk, ms) },
                    )
                    if (overflows && !unfolded) {
                        Small(
                            stringResource(R.string.read_on),
                            Modifier.fillMaxWidth().tileCard().noRippleClickable { unfolded = true }
                                .padding(horizontal = if (colors.tiles) rowPadH - tileGap else rowPadH, vertical = 10.dp),
                            maxLines = 1,
                        )
                    }
                }

                Rule(Modifier.padding(vertical = 8.dp))

                // Collections & personal note right on the talk page
                TextRow(
                    if (inCollections.isEmpty()) stringResource(R.string.add_to_collection)
                    else inCollections.joinToString(", ") { it.name },
                    secondary = if (inCollections.isEmpty()) stringResource(R.string.collections_hint) else stringResource(R.string.collections_title),
                    size = typo.title,
                ) { pickCollection = true }

                TextRow(
                    if (st.note.isBlank()) stringResource(R.string.add_note) else st.note,
                    maxLines = if (st.note.isBlank()) 1 else 6,
                    secondary = if (st.note.isBlank()) stringResource(R.string.note_hint) else stringResource(R.string.personal_note),
                    size = typo.title,
                ) { editNote = true }

                Rule(Modifier.padding(vertical = 6.dp))

                // Offline download
                when {
                    live.id == talkId -> TextRow(
                        stringResource(R.string.downloading, live.percent),
                        secondary = stringResource(R.string.stop_download),
                        size = typo.title,
                    ) { activity.cancelDownload(loadedTalk) }
                    talkId in live.waiting -> TextRow(
                        stringResource(R.string.download_waiting),
                        secondary = stringResource(R.string.stop_download),
                        size = typo.title,
                    ) { activity.cancelDownload(loadedTalk) }
                    st.downloaded -> TextRow(
                        stringResource(R.string.remove_from_phone),
                        secondary = stringResource(R.string.on_the_phone) + (if (st.bytes > 0) " · ${st.bytes / 1_000_000} MB" else ""),
                        size = typo.title,
                    ) { activity.deleteFile(loadedTalk) }
                    else -> TextRow(
                        stringResource(R.string.download),
                        secondary = stringResource(R.string.streaming_hint),
                        size = typo.title,
                    ) { activity.download(loadedTalk) }
                }

                // Local speech: transcription, paginated reader, audio-follow, main points, translation
                SpeechRows(loadedTalk, st, activity, nav)

                if (live.errorId == talkId && live.error.isNotBlank() && live.id != talkId) {
                    Small(live.error, Modifier.padding(horizontal = rowPadH, vertical = 8.dp), maxLines = 8)
                }

                // Dana support
                if (!BuildConfig.PLAY_STORE) {
                    val danaUrl = teacher?.effectiveDanaUrl ?: DHARMASEED_DONATION_URL
                    val danaWho = if (teacher?.hasDirectDana == true) loadedTalk.teacherName else "Dharma Seed"
                    Rule(Modifier.padding(vertical = 6.dp))
                    TextRow(
                        stringResource(R.string.dana_for, danaWho),
                        secondary = stringResource(R.string.dana_player_hint),
                        size = typo.title,
                    ) { activity.openExternalUrl(danaUrl) }
                }

                VSpace(16.dp)
            }
            Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
        }

        if (menu) {
            TalkMenu(
                talk = loadedTalk,
                app = app,
                activity = activity,
                nav = nav,
                onDismiss = { menu = false },
                onPickCollection = { pickCollection = true },
                onEditNote = { editNote = true },
                inPlayer = true,
            )
        }
        if (showChapters) {
            val chapters = Chapters.parse(loadedTalk.description, dur)
            val here = Chapters.at(chapters, pos)
            TextMenu(
                stringResource(R.string.chapters),
                chapters.map { c ->
                    MenuItem(c.title, secondary = clock(c.startMs) + (if (c == here) "  ✓" else "")) {
                        activity.seekOrPlay(loadedTalk, c.startMs)
                    }
                },
                onDismiss = { showChapters = false },
            )
        }
        if (pickCollection) {
            CollectionPickerSheet(talkId = talkId, app = app, onDismiss = { pickCollection = false })
        }
        if (editNote) {
            TextPrompt(
                title = stringResource(R.string.personal_note),
                initial = st.note,
                multiline = true,
                allowEmpty = true,
                onDone = { txt -> activity.saveNote(talkId, txt); editNote = false },
                onCancel = { editNote = false },
            )
        }
        activity.transcribing?.let { asked ->
            TranscribeSheet(asked, app, activity, onDismiss = { activity.closeTranscribeSheet() })
        }
    }
}

@Composable
private fun SpeechRows(talk: Talk, st: TalkState, activity: MainActivity, nav: Nav) {
    val context = LocalContext.current
    val typo = LocalTypo.current
    val live = TranscribeService.Live
    val mine = live.id == talk.id
    val doubt = live.doubts[talk.id]
    val reading = Prefs.deviceLanguage()

    if (st.transcript) {
        TextRow(
            stringResource(R.string.read_paged),
            secondary = if (st.transcriptLanguage.isNotBlank()) {
                stringResource(R.string.language_heard, spokenName(st.transcriptLanguage))
            } else stringResource(R.string.read_paged_hint),
            size = typo.title,
        ) { nav.push(Screen.PagedRead(talk.id)) }

        TextRow(
            stringResource(R.string.follow_with_sound),
            secondary = stringResource(R.string.read_text_hint),
            size = typo.title,
        ) { nav.push(Screen.Text(talk.id)) }
    }

    when {
        mine -> TextRow(
            TranscribeService.phaseLabel(context, live.phase, live.percent),
            secondary = stringResource(R.string.stop_transcription),
            size = typo.title,
        ) { activity.cancelTranscription() }

        talk.id in live.waiting -> TextRow(
            stringResource(R.string.phase_waiting),
            secondary = stringResource(R.string.stop_transcription),
            size = typo.title,
        ) { activity.cancelTranscription() }

        doubt != null && !st.transcript -> LanguageQuestion(talk, doubt, activity)

        st.transcript -> {
            if (doubt != null) LanguageQuestion(talk, doubt, activity)
            PointsRow(talk, st, activity, nav)
            TranslateRow(talk, st, activity, reading)
        }

        !st.downloaded -> TextRow(
            stringResource(R.string.transcribe),
            secondary = stringResource(R.string.transcribe_needs_file),
            size = typo.title,
        ) { activity.download(talk) }

        else -> TextRow(
            stringResource(R.string.transcribe),
            secondary = stringResource(R.string.transcribe_hint),
            size = typo.title,
        ) { activity.askTranscribe(talk) }
    }

    if (live.errorId == talk.id && live.error.isNotBlank() && !mine) {
        Small(live.error, Modifier.padding(horizontal = rowPadH, vertical = 8.dp), maxLines = 8)
    }
}

@Composable
private fun PointsRow(talk: Talk, st: TalkState, activity: MainActivity, nav: Nav) {
    val context = LocalContext.current
    val typo = LocalTypo.current
    if (st.hasPoints) {
        TextRow(
            stringResource(R.string.main_points),
            secondary = stringResource(R.string.open_points_hint),
            size = typo.title,
        ) { nav.push(Screen.Points(talk.id)) }
        return
    }
    val dl by SummaryModel.downloading.collectAsState()
    val roomy = remember { SummaryModel.phoneCanHoldIt(context) }
    val here = remember(activity.modelRefreshTick, dl, st.hasPoints) { SummaryModel.isDownloaded(context) }
    val secondary = when {
        !roomy -> stringResource(R.string.summary_needs_memory, SummaryModel.phoneMemoryGb(context))
        here -> stringResource(R.string.summary_hint)
        else -> "${SummaryModel.MB} MB · " + stringResource(R.string.model_not_yet)
    }
    TextRow(
        stringResource(R.string.main_points),
        secondary = secondary,
        size = typo.title,
        onClick = if (!roomy) null else ({ activity.makePoints(talk) }),
    )
}

@Composable
private fun TranslateRow(talk: Talk, st: TalkState, activity: MainActivity, reading: String) {
    val context = LocalContext.current
    val typo = LocalTypo.current
    if (st.transcriptLanguage.isNotBlank() && st.transcriptLanguage == reading) return
    if (st.translation == reading) return
    val dl by TranslateModel.downloading.collectAsState()
    val roomy = remember { TranslateModel.phoneCanHoldIt(context) }
    val here = remember(activity.modelRefreshTick, dl, st.translation) { TranslateModel.isDownloaded(context) }
    val secondary = when {
        !roomy -> stringResource(R.string.translate_needs_memory, TranslateModel.phoneMemoryGb(context))
        here -> stringResource(R.string.translate_hint)
        else -> "${TranslateModel.MB} MB · " + stringResource(R.string.model_not_yet)
    }
    TextRow(
        stringResource(R.string.translate_into, languageName(reading)),
        secondary = secondary,
        size = typo.title,
        onClick = if (!roomy) null else ({ activity.translate(talk, reading) }),
    )
}

@Composable
fun TranscribeSheet(talk: Talk, app: App, activity: MainActivity, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalColors.current
    val typo = LocalTypo.current
    val settings by app.prefs.settings.collectAsState()

    val suggested by produceState<String?>(null, talk.teacherId, talk.languageId) {
        value = withContext(Dispatchers.IO) {
            app.store.lastLanguageForTeacher(app.catalog, talk.teacherId)
                ?: DharmaLanguages.whisperHint(talk.languageId)
        }
    }
    // Always default to automatic multi-passage listening ("" = recognised automatically).
    var language by remember { mutableStateOf("") }
    var quality by remember { mutableStateOf(Models.DEFAULT) }
    var withSummary by remember { mutableStateOf(settings.summaryOnTranscribe) }
    var picking by remember { mutableStateOf(false) }
    val downloading by Models.downloading.collectAsState()
    val canSummarise = remember { SummaryModel.phoneCanHoldIt(context) }

    BackHandler(onBack = onDismiss)
    val tiles = colors.tiles
    Box(Modifier.fillMaxSize().background(colors.bg.copy(alpha = 0.6f)).noRippleClickable(onClick = onDismiss)) {
        CompositionLocalProvider(LocalInTile provides true) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .then(if (tiles) Modifier.padding(horizontal = tileGap).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) else Modifier)
                    .background(if (tiles) colors.tile else colors.bg)
                    .noRippleClickable { }
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                if (tiles) Spacer(Modifier.height(10.dp)) else Rule(color = colors.fg)
                Small(talk.title, Modifier.padding(horizontal = rowPadH).padding(top = 14.dp, bottom = 2.dp), maxLines = 1)
                TextRow(
                    spokenLanguage(language),
                    secondary = stringResource(R.string.language),
                    size = typo.title,
                ) { picking = true }
                Rule(Modifier.padding(vertical = 4.dp))
                val modelTick = activity.modelRefreshTick
                Models.ALL.forEach { m ->
                    val sharedPkg = remember(modelTick, downloading) { Models.sharedFrom(context, m) }
                    val downloaded = remember(modelTick, downloading) { Models.isDownloaded(context, m) }
                    val state = when {
                        sharedPkg != null -> " · " + stringResource(R.string.model_shared_from, ModelFiles.siblingDisplayName(context, sharedPkg))
                        downloaded -> ""
                        downloading >= 0 -> " · " + stringResource(R.string.phase_model, downloading)
                        else -> " · " + stringResource(R.string.model_not_yet)
                    }
                    val note = when {
                        m == Models.NORMAL -> " · " + stringResource(R.string.recommended)
                        m == Models.HIGH -> " · " + stringResource(R.string.quality_high_hint)
                        else -> ""
                    }
                    TextRow(
                        stringResource(if (m == Models.HIGH) R.string.quality_high else R.string.quality_normal),
                        inverted = quality == m.key,
                        secondary = stringResource(R.string.size_mb, m.mb) + note + state,
                        size = typo.title,
                    ) { quality = m.key }
                }
                val anyWhisperMissing = remember(modelTick, downloading) {
                    Models.ALL.any { !Models.isDownloaded(context, it) }
                }
                if (anyWhisperMissing) {
                    TextRow(
                        "↓ " + stringResource(if (activity.importingLocalModel) R.string.importing_local_model else R.string.import_local_model),
                        secondary = stringResource(R.string.import_local_model_hint),
                        size = typo.title,
                    ) { activity.importLocalModelFile() }
                }
                if (canSummarise) {
                    TextRow(
                        stringResource(R.string.setting_line, stringResource(R.string.main_points), stringResource(if (withSummary) R.string.on else R.string.off)),
                        size = typo.title,
                    ) {
                        withSummary = !withSummary
                        app.prefs.setSummaryOnTranscribe(withSummary)
                    }
                }
                if (tiles) {
                    Canvas(Modifier.fillMaxWidth().padding(horizontal = rowPadH, vertical = 6.dp).height(1.dp)) { drawRect(colors.press) }
                } else {
                    Rule(color = colors.fg)
                }
                TextRow(
                    stringResource(R.string.action_start),
                    inverted = true,
                    secondary = stringResource(R.string.language_named, spokenName(language)),
                    size = typo.title,
                ) {
                    activity.transcribe(talk, language, quality, withSummary = withSummary)
                    onDismiss()
                }
                TextRow(stringResource(R.string.action_cancel), size = typo.title, onClick = onDismiss)
                if (tiles) Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (picking) {
        TextMenu(
            stringResource(R.string.language),
            languageChoices(suggested, Prefs.deviceLanguage()).map { code ->
                val ticked = code == language
                val last = if (code.isNotBlank() && code == suggested) stringResource(R.string.language_last_time) else null
                MenuItem(
                    spokenLanguage(code),
                    secondary = when {
                        ticked && last != null -> "✓ · $last"
                        ticked -> "✓"
                        else -> last
                    },
                ) { language = code }
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun LanguageQuestion(talk: Talk, doubt: TranscribeService.Doubt, activity: MainActivity) {
    val typo = LocalTypo.current
    Small(
        stringResource(R.string.language_doubt, spokenName(doubt.heard), spokenName(doubt.chosen)),
        Modifier.padding(horizontal = rowPadH, vertical = 8.dp),
        color = LocalColors.current.fg,
        maxLines = 4,
    )
    for (code in listOf(doubt.heard, doubt.chosen)) {
        TextRow(
            stringResource(R.string.transcribe_lang, spokenName(code)),
            inverted = code == doubt.heard,
            size = typo.title,
        ) {
            TranscribeService.Live.doubts.remove(talk.id)
            activity.transcribe(talk, code, doubt.model, withSummary = doubt.withSummary, sure = true)
        }
    }
}

@Composable
fun spokenLanguage(code: String): String =
    if (code.isBlank()) stringResource(R.string.language_auto) else languageName(code)

@Composable
fun spokenName(code: String): String {
    if (code.isBlank()) return stringResource(R.string.language_auto)
    val here = LocalContext.current.resources.configuration.locales[0]
    return Locale.forLanguageTag(code).getDisplayLanguage(here).ifBlank { code }
}

fun languageName(code: String): String {
    val loc = Locale.forLanguageTag(code)
    return loc.getDisplayLanguage(loc).replaceFirstChar { it.lowercase(loc) }
}

@Composable
private fun PlayerControl(
    label: String,
    modifier: Modifier,
    inverted: Boolean = false,
    primaryIdle: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = LocalColors.current
    val typo = LocalTypo.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg = when {
        inverted -> colors.accent
        primaryIdle && colors.polished -> colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.13f)
        colors.tiles && pressed -> colors.press
        colors.tiles -> colors.tile
        else -> Color.Transparent
    }
    val fg = when {
        inverted -> colors.onAccent
        primaryIdle && colors.polished -> colors.accent
        else -> colors.fg
    }
    Box(
        modifier
            .height(if (colors.polished) 64.dp else if (colors.tiles) 84.dp else 76.dp)
            .tileCard(bg, inverted = inverted || (primaryIdle && colors.polished))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        T(label, size = typo.title, color = fg, align = TextAlign.Center, maxLines = 1)
    }
}

// ---------------------------------------------------------------------------------------------
// SettingsScreen
// ---------------------------------------------------------------------------------------------

@Composable
fun SettingsScreen(nav: Nav, app: App, activity: MainActivity) {
    val context = LocalContext.current
    val s by app.prefs.settings.collectAsState()
    val states by app.store.states.collectAsState()
    val catalogVersion by app.catalog.version.collectAsState()
    val typo = LocalTypo.current
    var prompt by remember { mutableStateOf<String?>(null) }
    var themePicker by remember { mutableStateOf(false) }

    val stats by produceState<CatalogStats?>(null, catalogVersion) {
        value = withContext(Dispatchers.IO) { app.catalog.stats() }
    }

    BackHandler { nav.pop() }
    Page {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle(stringResource(R.string.settings), onBack = { nav.pop() })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
                SettingRow(R.string.opens_on, viewLabel(s.defaultView)) {
                    val i = Prefs.VIEWS.indexOf(s.defaultView).let { if (it < 0) 0 else it }
                    app.prefs.setDefaultView(Prefs.VIEWS[(i + 1) % Prefs.VIEWS.size])
                }

                // Manual offline catalogue sync
                val syncLive = CatalogSyncService.Live
                val stLine = stats?.let {
                    stringResource(R.string.catalog_stats_line, it.talks, it.teachers, it.editionTalks.take(10))
                } ?: stringResource(R.string.update_catalog_hint)
                TextRow(
                    if (syncLive.running) syncLive.phase.ifBlank { stringResource(R.string.sync_phase_talks) }
                    else stringResource(R.string.update_catalog),
                    secondary = if (syncLive.running) stringResource(R.string.stop) else stLine,
                    size = typo.title,
                ) {
                    if (syncLive.running) activity.cancelSyncCatalog() else activity.syncCatalog()
                }
                SettingRow(
                    R.string.auto_update_catalog,
                    onOff(s.autoUpdateCatalog),
                    secondary = R.string.auto_update_catalog_hint,
                ) { app.prefs.setAutoUpdateCatalog(!s.autoUpdateCatalog) }

                SettingRow(R.string.wifi_only, onOff(s.wifiOnly)) { app.prefs.setWifiOnly(!s.wifiOnly) }
                SettingRow(
                    R.string.uninterrupted_playback,
                    onOff(s.uninterrupted),
                    secondary = R.string.uninterrupted_playback_hint,
                ) { app.prefs.setUninterrupted(!s.uninterrupted) }
                SettingRow(
                    R.string.delete_when_played,
                    onOff(s.deleteWhenPlayed),
                    secondary = R.string.delete_when_played_hint,
                ) { app.prefs.setDeleteWhenPlayed(!s.deleteWhenPlayed) }
                SettingRow(
                    R.string.hide_short,
                    onOff(s.hideShort),
                    secondary = R.string.hide_short_hint,
                ) { app.prefs.setHideShort(!s.hideShort) }

                Rule(Modifier.padding(vertical = 8.dp))
                Small(stringResource(R.string.backup_hint), Modifier.padding(horizontal = rowPadH).padding(bottom = 6.dp), maxLines = 6)
                TextRow(stringResource(R.string.export_backup), secondary = Exports.BACKUP_NAME, size = typo.title) { activity.exportBackup() }
                TextRow(stringResource(R.string.import_backup), size = typo.title) { activity.importBackup() }

                Rule(Modifier.padding(vertical = 8.dp))
                val modelContext = androidx.compose.ui.platform.LocalContext.current
                var confirmRemoveModel by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
                val modelTick = activity.modelRefreshTick
                val whisperDl by Models.downloading.collectAsState()
                val summaryDl by SummaryModel.downloading.collectAsState()
                val translateDl by TranslateModel.downloading.collectAsState()
                Small(stringResource(R.string.local_models_section_hint), Modifier.padding(horizontal = rowPadH).padding(bottom = 6.dp), maxLines = 8)
                Models.ALL.forEach { m ->
                    val qLabel = stringResource(if (m == Models.HIGH) R.string.quality_high else R.string.quality_normal)
                    val label = stringResource(R.string.transcribe) + " · " + qLabel
                    val ownF = Models.file(modelContext, m)
                    val hasOwn = remember(modelTick, whisperDl) { ownF.isFile && ownF.length() >= (m.mb * 900_000L) }
                    val sharedPkg = remember(modelTick, whisperDl) { Models.sharedFrom(modelContext, m) }
                    val sub = when {
                        hasOwn -> stringResource(R.string.size_mb, m.mb) + " · " + stringResource(R.string.model_installed_tap_remove)
                        sharedPkg != null -> stringResource(R.string.size_mb, m.mb) + " · " +
                            stringResource(R.string.model_shared_from, ModelFiles.siblingDisplayName(modelContext, sharedPkg))
                        else -> stringResource(R.string.size_mb, m.mb) + " · " + stringResource(R.string.model_on_demand_mirrors)
                    }
                    TextRow(label, secondary = sub, size = typo.title) {
                        if (hasOwn) {
                            confirmRemoveModel = label to {
                                Models.remove(modelContext, m)
                                activity.modelRefreshTick++
                            }
                        }
                    }
                }
                run {
                    val sumLabel = stringResource(R.string.main_points)
                    val sumOwn = SummaryModel.file(modelContext)
                    val sumHasOwn = remember(modelTick, summaryDl) { sumOwn.isFile && sumOwn.length() >= 1_500_000_000L }
                    val sumShared = remember(modelTick, summaryDl) { SummaryModel.sharedFrom(modelContext) }
                    val sumCanHold = remember { SummaryModel.phoneCanHoldIt(modelContext) }
                    val sumSub = when {
                        sumHasOwn -> stringResource(R.string.size_mb, SummaryModel.MB) + " · " + stringResource(R.string.model_installed_tap_remove)
                        sumShared != null -> stringResource(R.string.size_mb, SummaryModel.MB) + " · " +
                            stringResource(R.string.model_shared_from, ModelFiles.siblingDisplayName(modelContext, sumShared))
                        !sumCanHold -> stringResource(R.string.size_mb, SummaryModel.MB) + " · " +
                            stringResource(R.string.summary_needs_memory, SummaryModel.phoneMemoryGb(modelContext))
                        else -> stringResource(R.string.size_mb, SummaryModel.MB) + " · " + stringResource(R.string.model_on_demand_mirrors)
                    }
                    TextRow(sumLabel, secondary = sumSub, size = typo.title) {
                        if (sumHasOwn) {
                            confirmRemoveModel = sumLabel to {
                                SummaryModel.remove(modelContext)
                                File(sumOwn.parentFile, sumOwn.name + ".part").delete()
                                activity.modelRefreshTick++
                            }
                        }
                    }

                    val trLabel = stringResource(R.string.translation)
                    val trOwn = TranslateModel.file(modelContext)
                    val trHasOwn = remember(modelTick, translateDl) { trOwn.isFile && trOwn.length() >= 2_000_000_000L }
                    val trShared = remember(modelTick, translateDl) { TranslateModel.sharedFrom(modelContext) }
                    val trCanHold = remember { TranslateModel.phoneCanHoldIt(modelContext) }
                    val trSub = when {
                        trHasOwn -> stringResource(R.string.size_mb, TranslateModel.MB) + " · " + stringResource(R.string.model_installed_tap_remove)
                        trShared != null -> stringResource(R.string.size_mb, TranslateModel.MB) + " · " +
                            stringResource(R.string.model_shared_from, ModelFiles.siblingDisplayName(modelContext, trShared))
                        !trCanHold -> stringResource(R.string.size_mb, TranslateModel.MB) + " · " +
                            stringResource(R.string.translate_needs_memory, TranslateModel.phoneMemoryGb(modelContext))
                        else -> stringResource(R.string.size_mb, TranslateModel.MB) + " · " + stringResource(R.string.model_on_demand_mirrors)
                    }
                    TextRow(trLabel, secondary = trSub, size = typo.title) {
                        if (trHasOwn) {
                            confirmRemoveModel = trLabel to {
                                TranslateModel.remove(modelContext)
                                File(trOwn.parentFile, trOwn.name + ".part").delete()
                                activity.modelRefreshTick++
                            }
                        }
                    }
                }
                TextRow(
                    "↓ " + stringResource(if (activity.importingLocalModel) R.string.importing_local_model else R.string.import_local_model),
                    secondary = stringResource(R.string.import_local_model_hint),
                    size = typo.title,
                ) { activity.importLocalModelFile() }

                confirmRemoveModel?.let { (mLabel, doRemove) ->
                    TextMenu(
                        mLabel,
                        listOf(MenuItem(stringResource(R.string.remove_local_model), inverted = true) { doRemove() }),
                        onDismiss = { confirmRemoveModel = null },
                    )
                }

                Rule(Modifier.padding(vertical = 8.dp))
                Small(stringResource(R.string.shelf_hint), Modifier.padding(horizontal = rowPadH).padding(bottom = 6.dp), maxLines = 12)
                TextRow(s.shelfUrl.ifBlank { stringResource(R.string.shelf_url) }, secondary = stringResource(R.string.shelf_url), size = typo.title) { prompt = "url" }
                TextRow(s.shelfUsername.ifBlank { stringResource(R.string.shelf_username) }, secondary = stringResource(R.string.shelf_username), size = typo.title) { prompt = "username" }
                TextRow(if (s.shelfPassword.isEmpty()) stringResource(R.string.shelf_password) else "••••••••", secondary = stringResource(R.string.shelf_password), size = typo.title) { prompt = "password" }
                TextRow(stringResource(R.string.shelf_import), size = typo.title) { activity.importShelf() }
                if (Shelf.configured(s)) {
                    val waiting = remember(states) { Shelf.pending(app).size }
                    val made = remember(states) { states.values.count { it.transcript } }
                    TextRow(
                        if (waiting > 0) pluralStringResource(R.plurals.shelf_waiting, waiting, waiting)
                        else pluralStringResource(R.plurals.shelf_sent, made, made),
                        secondary = when {
                            s.shelfError == "login" -> stringResource(R.string.shelf_refused)
                            s.shelfError.isNotBlank() -> stringResource(R.string.shelf_failed, s.shelfError)
                            waiting > 0 -> stringResource(R.string.shelf_send)
                            else -> null
                        },
                        size = typo.title,
                    ) {
                        if (s.offlineOnly) activity.toast(context.getString(R.string.offline_only_mode))
                        else Shelf.send(app, manual = true)
                    }
                }

                Rule(Modifier.padding(vertical = 8.dp))
                SettingRow(R.string.colours, themeName(s.theme), secondary = R.string.choose_theme_hint) { themePicker = true }
                SettingRow(R.string.look_label, lookName(s.look)) {
                    app.prefs.setLook(
                        when (s.look) {
                            LookMode.AUTO -> LookMode.POLISHED
                            LookMode.POLISHED -> LookMode.MINIMAL
                            LookMode.MINIMAL -> LookMode.AUTO
                        }
                    )
                }
                SettingRow(
                    R.string.text_size,
                    when (s.textSize) {
                        TextSize.SMALL -> "S"
                        TextSize.MEDIUM -> "M"
                        TextSize.LARGE -> "L"
                    },
                ) {
                    app.prefs.setTextSize(
                        when (s.textSize) {
                            TextSize.SMALL -> TextSize.MEDIUM
                            TextSize.MEDIUM -> TextSize.LARGE
                            TextSize.LARGE -> TextSize.SMALL
                        }
                    )
                }
                SettingRow(
                    R.string.font,
                    when (s.font) {
                        FontChoice.SANS -> stringResource(R.string.font_sans)
                        FontChoice.SERIF -> stringResource(R.string.font_serif)
                        FontChoice.MONO -> stringResource(R.string.font_mono)
                    },
                ) {
                    app.prefs.setFont(
                        when (s.font) {
                            FontChoice.SANS -> FontChoice.SERIF
                            FontChoice.SERIF -> FontChoice.MONO
                            FontChoice.MONO -> FontChoice.SANS
                        }
                    )
                }
                SettingRow(R.string.haptics, onOff(s.haptics)) { app.prefs.setHaptics(!s.haptics) }
                SettingRow(R.string.teacher_photos_setting, onOff(s.showTeacherPhotos)) {
                    app.prefs.setShowTeacherPhotos(!s.showTeacherPhotos)
                }

                Rule(Modifier.padding(vertical = 8.dp))
                TextRow(
                    stringResource(R.string.dana_dharmaseed),
                    secondary = stringResource(if (BuildConfig.PLAY_STORE) R.string.dana_player_hint else R.string.dana_dharmaseed_hint),
                    size = typo.title,
                ) { activity.openExternalUrl(DHARMASEED_DONATION_URL) }

                Rule(Modifier.padding(vertical = 8.dp))
                TextRow(
                    stringResource(R.string.app_name) + "  " + BuildConfig.VERSION_NAME,
                    secondary = stringResource(R.string.about_short),
                    size = typo.title,
                ) { }
                Small(
                    stringResource(R.string.about_license),
                    Modifier.padding(horizontal = rowPadH, vertical = 8.dp),
                    maxLines = 10,
                )
                VSpace(16.dp)
            }
            Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
        }

        if (themePicker) {
            ThemePickerMenu(
                current = s.theme,
                onPick = { app.prefs.setTheme(it) },
                onDismiss = { themePicker = false },
            )
        }

        prompt?.let { field ->
            TextPrompt(
                title = stringResource(
                    when (field) {
                        "url" -> R.string.shelf_url
                        "username" -> R.string.shelf_username
                        else -> R.string.shelf_password
                    }
                ),
                initial = when (field) {
                    "url" -> s.shelfUrl
                    "username" -> s.shelfUsername
                    else -> ""
                },
                password = field == "password",
                keyboard = if (field == "url") KeyboardType.Uri else KeyboardType.Text,
                onDone = { v ->
                    when (field) {
                        "url" -> app.prefs.setShelf(v, s.shelfUsername, s.shelfPassword)
                        "username" -> app.prefs.setShelf(s.shelfUrl, v, s.shelfPassword)
                        else -> app.prefs.setShelf(s.shelfUrl, s.shelfUsername, v)
                    }
                    prompt = null
                    Shelf.send(app, manual = true)
                },
                onCancel = { prompt = null },
            )
        }
    }
}

@Composable
private fun onOff(v: Boolean) = stringResource(if (v) R.string.on else R.string.off)

@Composable
private fun SettingRow(label: Int, value: String, secondary: Int? = null, onClick: () -> Unit) =
    TextRow(
        stringResource(R.string.setting_line, stringResource(label), value),
        secondary = secondary?.let { stringResource(it) },
        size = LocalTypo.current.title,
        onClick = onClick,
    )
