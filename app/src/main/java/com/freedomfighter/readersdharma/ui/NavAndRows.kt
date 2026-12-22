package com.freedomfighter.readersdharma.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.freedomfighter.readersdharma.App
import com.freedomfighter.readersdharma.MainActivity
import com.freedomfighter.readersdharma.R
import com.freedomfighter.readersdharma.data.DharmaLanguages
import com.freedomfighter.readersdharma.data.PlayState
import com.freedomfighter.readersdharma.data.Prefs
import com.freedomfighter.readersdharma.data.SearchSort
import com.freedomfighter.readersdharma.data.Talk
import com.freedomfighter.readersdharma.data.TalkState
import com.freedomfighter.readersdharma.data.TeacherSort
import com.freedomfighter.readersdharma.data.spoken
import com.freedomfighter.readersdharma.net.DownloadService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

sealed class Screen {
    data object Home : Screen()
    data object Search : Screen()
    data object ThemesBrowse : Screen()
    data class ThemeDetail(val themeKey: String = "", val customQuery: String = "", val customTitle: String = "") : Screen()
    data class TeacherDetail(val teacherId: Int) : Screen()
    data class RetreatDetail(val retreatId: Int) : Screen()
    data class VenueDetail(val venueId: Int) : Screen()
    data class CollectionDetail(val collectionId: String) : Screen()
    data object NotesList : Screen()
    data class Player(val talkId: Int) : Screen()
    data class Text(val talkId: Int) : Screen()
    data class PagedRead(val talkId: Int) : Screen()
    data class Read(val talkId: Int) : Screen()
    data class Points(val talkId: Int) : Screen()
    data object Settings : Screen()
}

class Nav {
    var searchQuery by mutableStateOf("")
    var searchSort by mutableStateOf(SearchSort.RECENT)
    var teacherFilter by mutableStateOf("")
    var teacherSort by mutableStateOf(TeacherSort.TALKS)
    var retreatFilter by mutableStateOf("")
    var showCentersInRetreats by mutableStateOf(false)
    var showTranscribedInDownloads by mutableStateOf(false)

    private val lists = HashMap<String, LazyListState>()
    fun listState(key: String): LazyListState = lists.getOrPut(key) { LazyListState() }

    val openTeacherGroups = mutableStateMapOf<Int, Set<Int>>()

    val stack = mutableStateListOf<Screen>(Screen.Home)
    val current: Screen get() = stack.last()
    fun push(s: Screen) {
        if (stack.last() != s) stack.add(s)
    }

    fun pop() {
        if (stack.size > 1) stack.removeAt(stack.size - 1)
    }

    fun home() {
        while (stack.size > 1) stack.removeAt(stack.size - 1)
    }
}

const val STAR = "★"

fun speedLabel(f: Float): String =
    (if (f == f.toInt().toFloat()) f.toInt().toString() else f.toString()) + "×"

@Composable
fun viewLabel(view: String): String = stringResource(
    when (view) {
        Prefs.VIEW_LATEST -> R.string.view_latest
        Prefs.VIEW_TEACHERS -> R.string.view_teachers
        Prefs.VIEW_RETREATS -> R.string.view_retreats
        Prefs.VIEW_FAVOURITES -> R.string.view_favourites
        Prefs.VIEW_COLLECTIONS -> R.string.view_collections
        Prefs.VIEW_DOWNLOADED -> R.string.view_downloaded
        else -> R.string.view_discover
    }
)

@Composable
fun waitingLabel(): String {
    val step by produceState(0) {
        while (true) {
            delay(400)
            value = (value + 1) % 3
        }
    }
    return "▶ " + "· ".repeat(step + 1).trim()
}

@Composable
fun Progress(fraction: Float, modifier: Modifier = Modifier) {
    val colors = LocalColors.current
    val clamped = fraction.coerceIn(0f, 1f)
    if (colors.polished) {
        Canvas(modifier.fillMaxWidth().height(16.dp)) {
            val trackH = 4.5.dp.toPx()
            val y = (size.height - trackH) / 2f
            val r = CornerRadius(trackH / 2f, trackH / 2f)
            drawRoundRect(color = colors.tile2, topLeft = Offset(0f, y), size = Size(size.width, trackH), cornerRadius = r)
            val fillW = (size.width * clamped).coerceAtLeast(trackH)
            if (clamped > 0f) {
                drawRoundRect(color = colors.accent, topLeft = Offset(0f, y), size = Size(fillW.coerceAtMost(size.width), trackH), cornerRadius = r)
            }
            val thumbR = 6.dp.toPx()
            val thumbX = (size.width * clamped).coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR))
            drawCircle(color = colors.accent, radius = thumbR, center = Offset(thumbX, size.height / 2f))
        }
    } else {
        Canvas(modifier.fillMaxWidth().height(3.dp)) {
            drawRect(colors.rule, topLeft = Offset(0f, size.height / 3), size = Size(size.width, size.height / 3))
            drawRect(colors.fg, size = Size(size.width * clamped, size.height))
        }
    }
}

@Composable
fun OfflineFilterBanner(offlineOnly: Boolean, onDisable: () -> Unit) {
    if (!offlineOnly) return
    val colors = LocalColors.current
    if (colors.polished) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .noRippleClickable(onClick = onDisable)
        ) {
            Pill("✓ " + stringResource(R.string.offline_mode_banner), accent = true)
        }
    } else {
        TextRow(
            "✓ " + stringResource(R.string.offline_mode_banner),
            size = LocalTypo.current.small,
            onClick = onDisable,
        )
        Rule()
    }
}

@Composable
fun Hint(text: String) =
    Small(text, Modifier.padding(horizontal = rowPadH, vertical = 16.dp), maxLines = 6)

fun cut(text: String, max: Int = 48): String =
    if (text.length <= max) text else text.take(max - 1).trimEnd() + "…"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TalkRow(
    talk: Talk,
    app: App,
    activity: MainActivity,
    inverted: Boolean = false,
    withTeacher: Boolean = true,
    notePreview: Boolean = false,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalColors.current
    val tiles = colors.tiles
    val polished = colors.polished
    val states by app.store.states.collectAsState()
    val st = states[talk.id]
    val fg = if (inverted) colors.onAccent else colors.fg
    val dim = if (inverted) colors.onAccent.copy(alpha = 0.68f) else colors.dim
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg = when {
        inverted -> colors.accent
        tiles && pressed -> colors.press
        tiles -> colors.tile
        else -> Color.Transparent
    }
    val innerH = when {
        polished -> 18.dp
        tiles -> rowPadH - tileGap
        else -> rowPadH
    }
    val innerV = if (polished) 14.dp else rowPadV * 0.7f
    val isCurrent = activity.ui.mediaId == talk.id
    val isPlaying = isCurrent && activity.ui.playing
    var rowTappedPlay by remember(talk.id) { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(rowTappedPlay, isPlaying) {
        if (rowTappedPlay) {
            if (!isPlaying) delay(2500)
            rowTappedPlay = false
        }
    }
    val isWaiting = !isPlaying && ((isCurrent && activity.ui.waiting) || rowTappedPlay)

    Column(
        Modifier
            .fillMaxWidth()
            .tileCard(bg, inverted = inverted)
            .background(bg)
            .pressable(onClick = onClick, onLongPress = onLongPress, interaction = interaction)
            .padding(horizontal = innerH, vertical = innerV)
    ) {
        if (polished) {
            val position = if (isCurrent) activity.ui.positionMs else (st?.positionMs ?: 0L)
            val duration = when {
                isCurrent && activity.ui.durationMs > 0 -> activity.ui.durationMs
                st != null && st.durationMs > 0 -> st.durationMs
                else -> talk.durationMs
            }
            val whenStr = if (talk.recMs > 0) relativeDate(context, talk.recMs) else talk.recDate
            val lenStr = when {
                DownloadService.Live.id == talk.id -> stringResource(R.string.downloading, DownloadService.Live.percent)
                talk.id in DownloadService.Live.waiting -> stringResource(R.string.download_waiting)
                DownloadService.Live.errorId == talk.id && DownloadService.Live.error.isNotBlank() -> DownloadService.Live.error
                st?.state == PlayState.PLAYED -> stringResource(R.string.played)
                position > 0 && duration > 0 -> stringResource(R.string.left_to_hear, spoken(context, (duration - position).coerceAtLeast(0)))
                duration > 0 -> spoken(context, duration)
                else -> ""
            }
            val metaLine = listOf(if (withTeacher) talk.teacherName else "", whenStr, lenStr)
                .filter { it.isNotBlank() }
                .joinToString(" · ")

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T(talk.title, color = fg, maxLines = 3, heading = true)
                    if (metaLine.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Small(metaLine, color = dim, maxLines = 1)
                    }
                }
                if (!inverted) {
                    val live = DownloadService.Live
                    val isDownloading = live.id == talk.id
                    val isQueued = talk.id in live.waiting
                    val isDownloaded = st?.downloaded == true
                    Spacer(Modifier.width(10.dp))
                    SoftDownloadDisc(
                        downloaded = isDownloaded,
                        downloading = isDownloading,
                        queued = isQueued,
                        percent = if (isDownloading) live.percent else 0,
                        size = 36.dp,
                    ) {
                        when {
                            isDownloading || isQueued -> activity.cancelDownload(talk)
                            !isDownloaded -> activity.download(talk)
                            else -> onLongPress()
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    SoftPlayDisc(
                        playing = isPlaying,
                        waiting = isWaiting,
                        size = 40.dp,
                    ) {
                        if (!isPlaying && (st?.downloaded == true || !app.prefs.settings.value.offlineOnly)) {
                            rowTappedPlay = true
                        }
                        if (isCurrent) activity.toggle() else activity.play(talk)
                    }
                }
            }

            val badges = buildList {
                if (st?.starred == true) add(STAR to true)
                if (talk.languageId != 1) {
                    val lb = DharmaLanguages.labelOf(talk.languageId)
                    if (lb.isNotBlank()) add(lb to true)
                }
                if (talk.recordingType != "Talk" && talk.recordingType.isNotBlank()) {
                    add(recordingTypeLabel(talk.recordingType) to false)
                }
                if (st?.downloaded == true) add(stringResource(R.string.on_the_phone) to false)
                if (st?.transcript == true) add("≡ " + stringResource(R.string.transcript_word) to true)
                if (st?.note?.isNotBlank() == true) add("✎" to false)
            }
            if (badges.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    badges.forEach { (label, isAcc) ->
                        Pill(label, accent = isAcc, invertedParent = inverted)
                    }
                }
            }
            if (notePreview && st != null && st.note.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                Small("✎ " + st.note.replace('\n', ' '), color = fg.copy(alpha = 0.85f), maxLines = 2)
            }
            if (position > 0 && duration > 0 && st?.state != PlayState.PLAYED) {
                val frac = (position.toFloat() / duration).coerceIn(0.02f, 1f)
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (inverted) colors.onAccent.copy(alpha = 0.25f) else colors.tile2)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(frac)
                            .height(3.dp)
                            .background(if (inverted) colors.onAccent else colors.accent)
                    )
                }
            }
        } else {
            val live = DownloadService.Live
            val isDownloading = live.id == talk.id
            val isQueued = talk.id in live.waiting
            val isDownloaded = st?.downloaded == true
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T(talk.title, color = fg, maxLines = 2, heading = false)
                    val status = talkStatus(talk, st, activity, withTeacher)
                    if (status.isNotBlank()) Small(status, color = dim, maxLines = 1)
                }
                if (!inverted) {
                    val dlGlyph = when {
                        isDownloading -> "${live.percent}%"
                        isQueued -> "…"
                        isDownloaded -> "✓"
                        else -> "↓"
                    }
                    T(
                        dlGlyph,
                        Modifier
                            .padding(start = 10.dp)
                            .noRippleClickable {
                                when {
                                    isDownloading || isQueued -> activity.cancelDownload(talk)
                                    !isDownloaded -> activity.download(talk)
                                    else -> onLongPress()
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        size = LocalTypo.current.title,
                        color = if (isDownloaded) colors.accent else dim,
                    )
                }
            }
            if (notePreview && st != null && st.note.isNotBlank()) {
                Small("✎ " + st.note.replace('\n', ' '), color = fg.copy(alpha = 0.8f), maxLines = 2)
            }
        }
    }
}

@Composable
fun talkStatus(
    talk: Talk,
    st: TalkState?,
    activity: MainActivity,
    withTeacher: Boolean,
): String {
    val context = LocalContext.current
    val live = DownloadService.Live
    val playing = activity.ui.mediaId == talk.id
    val position = if (playing) activity.ui.positionMs else (st?.positionMs ?: 0L)
    val duration = when {
        playing && activity.ui.durationMs > 0 -> activity.ui.durationMs
        st != null && st.durationMs > 0 -> st.durationMs
        else -> talk.durationMs
    }

    val marks = buildString {
        if (st?.starred == true) append(STAR)
        if (st?.note?.isNotBlank() == true) append(if (isNotEmpty()) " ✎" else "✎")
        if (st?.transcript == true) append(if (isNotEmpty()) " ≡" else "≡")
    }
    val who = if (withTeacher) talk.teacherName else ""
    val whenStr = if (talk.recMs > 0) relativeDate(context, talk.recMs) else talk.recDate
    val langBadge = if (talk.languageId != 1) DharmaLanguages.labelOf(talk.languageId) else ""
    val typeBadge = if (talk.recordingType != "Talk" && talk.recordingType.isNotBlank()) recordingTypeLabel(talk.recordingType) else ""
    val length = if (duration > 0) spoken(context, duration) else ""

    val stateStr = when {
        live.id == talk.id -> stringResource(R.string.downloading, live.percent)
        talk.id in live.waiting -> stringResource(R.string.download_waiting)
        live.errorId == talk.id && live.error.isNotBlank() -> live.error
        st?.state == PlayState.PLAYED -> stringResource(R.string.played)
        position > 0 && duration > 0 -> stringResource(R.string.left_to_hear, spoken(context, (duration - position).coerceAtLeast(0)))
        position > 0 -> stringResource(R.string.begun)
        st?.downloaded == true -> stringResource(R.string.on_the_phone)
        else -> ""
    }

    return listOf(marks, who, whenStr, langBadge, typeBadge, stateStr.ifBlank { length })
        .filter { it.isNotBlank() }
        .joinToString(" · ")
}

@Composable
fun NowPlayingBar(app: App, activity: MainActivity, nav: Nav, onLongPress: (Talk) -> Unit) {
    val mediaId = activity.ui.mediaId
    if (mediaId <= 0) return
    val current by produceState<Talk?>(null, mediaId) {
        value = withContext(Dispatchers.IO) { app.catalog.talk(mediaId) }
    }
    val talk = current ?: return
    val colors = LocalColors.current
    if (colors.polished) {
        val pos = activity.ui.positionMs
        val dur = activity.ui.durationMs.takeIf { it > 0 } ?: talk.durationMs
        val frac = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        Column(
            Modifier
                .fillMaxWidth()
                .background(colors.bg)
                .pressable(onClick = { nav.push(Screen.Player(talk.id)) }, onLongPress = { onLongPress(talk) })
        ) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.border))
            Box(Modifier.fillMaxWidth().height(3.dp).background(colors.tile2)) {
                if (frac > 0f) {
                    Box(Modifier.fillMaxWidth(frac).height(3.dp).background(colors.accent))
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    T(talk.title, size = LocalTypo.current.title, maxLines = 1, heading = true)
                    if (talk.teacherName.isNotBlank()) {
                        Small(talk.teacherName, maxLines = 1)
                    }
                }
                Spacer(Modifier.width(14.dp))
                SoftPlayDisc(
                    playing = activity.ui.playing,
                    waiting = activity.ui.waiting,
                    size = 42.dp,
                ) { activity.toggle() }
            }
        }
        return
    }
    Rule()
    TalkRow(
        talk = talk,
        app = app,
        activity = activity,
        inverted = true,
        withTeacher = true,
        onClick = { nav.push(Screen.Player(talk.id)) },
        onLongPress = { onLongPress(talk) },
    )
}

@Composable
fun TalkMenu(
    talk: Talk,
    app: App,
    activity: MainActivity,
    nav: Nav,
    onDismiss: () -> Unit,
    onPickCollection: () -> Unit,
    onEditNote: () -> Unit,
    inPlayer: Boolean = false,
) {
    val states by app.store.states.collectAsState()
    val st = states[talk.id] ?: app.store.stateOf(talk.id)
    val inCols = app.store.collectionsContaining(talk.id)
    val live = DownloadService.Live
    val busy = live.busy(talk.id)

    TextMenu(
        title = talk.title,
        items = buildList {
            if (!inPlayer) {
                add(MenuItem(stringResource(R.string.play)) {
                    activity.openTalk(talk)
                    activity.play(talk)
                })
            }
            when {
                busy -> add(MenuItem(stringResource(R.string.stop_download)) { activity.cancelDownload(talk) })
                st.downloaded -> {
                    add(MenuItem(stringResource(R.string.save_audio_copy), secondary = stringResource(R.string.retreat_apps_hint)) {
                        activity.exportAudioCopy(talk)
                    })
                    add(MenuItem(stringResource(R.string.share_audio_file)) {
                        activity.shareAudioFile(talk)
                    })
                    add(MenuItem(stringResource(R.string.remove_from_phone), secondary = stringResource(R.string.kept_in_list)) {
                        activity.deleteFile(talk)
                    })
                }
                else -> add(MenuItem(stringResource(R.string.download)) { activity.download(talk) })
            }
            add(MenuItem(stringResource(if (st.starred) R.string.unstar else R.string.star)) {
                activity.star(talk.id, !st.starred)
            })
            add(
                MenuItem(
                    stringResource(R.string.add_to_collection),
                    secondary = if (inCols.isEmpty()) null else inCols.joinToString(", ") { it.name },
                ) { onPickCollection() }
            )
            add(
                MenuItem(
                    stringResource(if (st.note.isBlank()) R.string.add_note else R.string.edit_note),
                    secondary = st.note.takeIf { it.isNotBlank() }?.let { cut(it.replace('\n', ' '), 40) },
                ) { onEditNote() }
            )
            if (st.state == PlayState.PLAYED) {
                add(MenuItem(stringResource(R.string.mark_unplayed)) { activity.markPlayed(talk, false) })
            } else {
                add(MenuItem(stringResource(R.string.mark_played)) { activity.markPlayed(talk, true) })
            }
            if (talk.teacherId > 0 && nav.current != Screen.TeacherDetail(talk.teacherId)) {
                add(MenuItem(stringResource(R.string.go_to_teacher), secondary = talk.teacherName) {
                    nav.push(Screen.TeacherDetail(talk.teacherId))
                })
            }
            if (talk.retreatId > 1 && talk.retreatName.isNotBlank() && nav.current != Screen.RetreatDetail(talk.retreatId)) {
                add(MenuItem(stringResource(R.string.go_to_retreat), secondary = talk.retreatName) {
                    nav.push(Screen.RetreatDetail(talk.retreatId))
                })
            }
            add(MenuItem(stringResource(R.string.share_episode)) { activity.shareTalkLink(talk) })
            if (inPlayer) {
                val settings = app.prefs.settings.value
                add(
                    MenuItem(
                        stringResource(
                            R.string.setting_line,
                            stringResource(R.string.uninterrupted_playback),
                            stringResource(if (settings.uninterrupted) R.string.on else R.string.off),
                        ),
                        secondary = stringResource(R.string.uninterrupted_playback_hint),
                    ) { app.prefs.setUninterrupted(!settings.uninterrupted) }
                )
                add(MenuItem(stringResource(R.string.stop)) {
                    activity.stopPlayback()
                    nav.pop()
                })
            }
        },
        onDismiss = onDismiss,
    )
}

@Composable
fun CollectionPickerSheet(
    talkId: Int,
    app: App,
    onDismiss: () -> Unit,
) {
    val collections by app.store.collections.collectAsState()
    var creating by remember { mutableStateOf(false) }

    if (creating) {
        TextPrompt(
            title = stringResource(R.string.new_collection),
            onDone = { name ->
                app.store.createCollection(name, initialTalkId = talkId)
                creating = false
                onDismiss()
            },
            onCancel = { creating = false },
        )
        return
    }

    TextMenu(
        title = stringResource(R.string.collections_title),
        items = buildList {
            add(MenuItem("+ " + stringResource(R.string.new_collection)) { creating = true })
            collections.forEach { col ->
                val inside = talkId in col.talkIds
                add(
                    MenuItem(
                        col.name + if (inside) "  ✓" else "",
                        secondary = col.talkIds.size.toString(),
                    ) {
                        app.store.toggleInCollection(col.id, talkId)
                    }
                )
            }
        },
        footer = listOf(MenuItem(stringResource(R.string.action_ok)) { }),
        dismissOnSelect = false,
        onDismiss = onDismiss,
    )
}

@Composable
fun FilterBar(
    langFilter: Int,
    typeFilter: String,
    onPickLang: () -> Unit,
    onPickType: (() -> Unit)? = null,
    sortLabel: String? = null,
    onCycleSort: (() -> Unit)? = null,
) {
    val typo = LocalTypo.current
    val langLabel = if (langFilter == 0) stringResource(R.string.lang_all)
    else DharmaLanguages.FILTERS.firstOrNull { it.id == langFilter }?.name.orEmpty().ifBlank { stringResource(R.string.lang_all) }

    val count = 1 + (if (onPickType != null) 1 else 0) + (if (onCycleSort != null && sortLabel != null) 1 else 0)
    Row(Modifier.fillMaxWidth()) {
        Box(Modifier.weight(1f)) {
            Side(end = count == 1) {
                TextRow(langLabel, secondary = stringResource(R.string.filter_language), size = typo.title, onClick = onPickLang)
            }
        }
        if (onPickType != null) {
            val tLabel = if (typeFilter.isBlank()) stringResource(R.string.type_all) else recordingTypeLabel(typeFilter)
            Box(Modifier.weight(1f)) {
                Side(start = false, end = onCycleSort == null) {
                    TextRow(tLabel, secondary = stringResource(R.string.filter_format), size = typo.title, onClick = onPickType)
                }
            }
        }
        if (onCycleSort != null && sortLabel != null) {
            Box(Modifier.weight(1f)) {
                Side(start = false, end = true) {
                    TextRow(sortLabel, secondary = stringResource(R.string.filter_sort), size = typo.title, onClick = onCycleSort)
                }
            }
        }
    }
    Rule()
}

@Composable
fun LanguageFilterMenu(
    current: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
    counts: Map<Int, Int>? = null,
    onlyAvailable: Boolean = false,
) {
    val allLabel = stringResource(R.string.lang_all)
    val filters = if (onlyAvailable && counts != null) {
        DharmaLanguages.FILTERS.filter { it.id == 0 || (counts[it.id] ?: 0) > 0 }
    } else {
        DharmaLanguages.FILTERS
    }
    TextMenu(
        title = stringResource(R.string.filter_language),
        items = filters.map { f ->
            val label = if (f.id == 0) allLabel else f.name
            val cnt = counts?.get(f.id)
            val sub = if (cnt != null && cnt > 0) pluralStringResource(R.plurals.talks_n, cnt, cnt) else null
            MenuItem(label + if (f.id == current) "  ✓" else "", secondary = sub) { onPick(f.id) }
        },
        onDismiss = onDismiss,
    )
}

@Composable
fun TypeFilterMenu(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val options = listOf(
        "" to stringResource(R.string.type_all),
        "Talk" to stringResource(R.string.type_talk),
        "Meditation" to stringResource(R.string.type_meditation),
        "Q & A" to stringResource(R.string.type_qa),
        "Chanting" to stringResource(R.string.type_chanting),
    )
    TextMenu(
        title = stringResource(R.string.filter_format),
        items = options.map { (code, name) ->
            MenuItem(name + if (code == current) "  ✓" else "") { onPick(code) }
        },
        onDismiss = onDismiss,
    )
}
