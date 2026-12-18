package com.freedomfighter.readersdharma.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.freedomfighter.readersdharma.App
import com.freedomfighter.readersdharma.MainActivity
import com.freedomfighter.readersdharma.R
import com.freedomfighter.readersdharma.data.Line
import com.freedomfighter.readersdharma.data.Talk
import com.freedomfighter.readersdharma.data.Transcripts
import com.freedomfighter.readersdharma.data.clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Audio-synchronised transcript reader: highlights and auto-scrolls the line currently spoken,
 * with built-in −5 s · ▶/❚❚ · +10 s controls and one-tap jump to any line or to the paginated reader.
 */
@Composable
fun TextScreen(nav: Nav, app: App, activity: MainActivity, talkId: Int) {
    val context = LocalContext.current
    val colors = LocalColors.current
    val typo = LocalTypo.current
    val states by app.store.states.collectAsState()
    val st = states[talkId] ?: app.store.stateOf(talkId)
    val talk by produceState<Talk?>(null, talkId) {
        value = withContext(Dispatchers.IO) { app.catalog.talk(talkId) }
    }
    var showTranslation by remember(talkId) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    BackHandler { nav.pop() }

    val loadedTalk = talk ?: return
    val idStr = talkId.toString()
    val source = remember(idStr, st.transcript) { Transcripts.load(context, idStr) }
    val translation = remember(idStr, st.translation) {
        st.translation.takeIf { it.isNotBlank() }?.let { Transcripts.loadTranslation(context, idStr, it) }
    }
    val lines: List<Line> = (if (showTranslation) translation else source?.second).orEmpty()

    val playingThis = activity.ui.mediaId == talkId
    val position = if (playingThis) activity.ui.positionMs else st.positionMs
    val current = remember(lines, position) { lines.indexOfLast { it.startMs <= position }.coerceAtLeast(0) }

    val listState = rememberLazyListState()
    LaunchedEffect(current, lines.size) {
        if (lines.isNotEmpty() && !listState.isScrollInProgress) {
            runCatching { listState.animateScrollToItem(current.coerceAtMost(lines.lastIndex), -200) }
        }
    }

    Page {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle(
                loadedTalk.title,
                onBack = { nav.pop() },
                trailing = "⋯",
                onTrailing = { menu = true },
            )
            if (translation != null) {
                Row(Modifier.fillMaxWidth()) {
                    Box(Modifier.weight(1f)) {
                        Side(end = false) {
                            TextRow(stringResource(R.string.transcript_word), inverted = !showTranslation, size = typo.title) {
                                showTranslation = false
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        Side(start = false) {
                            TextRow(stringResource(R.string.translation), inverted = showTranslation, size = typo.title) {
                                showTranslation = true
                            }
                        }
                    }
                }
                Rule()
            }
            val sounding = playingThis && activity.ui.playing
            val waiting = playingThis && !sounding && activity.ui.waiting
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    Side(end = false) {
                        TextRow(stringResource(R.string.back5), size = typo.title) { if (playingThis) activity.seekBy(-5_000) }
                    }
                }
                Box(Modifier.weight(1.2f)) {
                    Side(start = false, end = false) {
                        TextRow(
                            (if (sounding) "❚❚" else if (waiting) waitingLabel() else "▶") + "  " + clock(position),
                            inverted = sounding || waiting,
                            size = typo.title,
                        ) { if (playingThis) activity.toggle() else activity.play(loadedTalk) }
                    }
                }
                Box(Modifier.weight(1f)) {
                    Side(start = false) {
                        TextRow(stringResource(R.string.fwd10), size = typo.title) { if (playingThis) activity.seekBy(10_000) }
                    }
                }
            }
            Rule()
            if (lines.isEmpty()) {
                Small(stringResource(R.string.no_text_yet), Modifier.padding(horizontal = rowPadH, vertical = 16.dp), maxLines = 4)
            }
            LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(vertical = 8.dp)) {
                if (loadedTalk.description.isNotBlank()) {
                    item {
                        LinkedText(
                            loadedTalk.description,
                            Modifier.padding(horizontal = rowPadH).padding(top = 4.dp, bottom = 12.dp),
                            size = typo.small,
                            color = colors.dim,
                            maxLines = 6,
                            onCopied = { activity.toast(context.getString(R.string.copied)) },
                        )
                    }
                }
                itemsIndexed(lines) { i, line ->
                    val here = i == current
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(if (here) colors.accent else Color.Transparent)
                            .noRippleClickable { activity.seekOrPlay(loadedTalk, line.startMs) }
                            .padding(horizontal = rowPadH, vertical = 8.dp)
                    ) {
                        T(
                            line.text,
                            size = typo.title,
                            color = if (here) colors.onAccent else colors.fg,
                            align = TextAlign.Start,
                            lineHeightMul = 1.45f,
                        )
                    }
                }
            }
            Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
        }
        if (menu) {
            TextMenu(
                loadedTalk.title,
                buildList {
                    add(MenuItem(stringResource(R.string.read_paged), secondary = stringResource(R.string.read_paged_hint)) {
                        nav.pop()
                        nav.push(Screen.PagedRead(talkId))
                    })
                    add(MenuItem(stringResource(R.string.read_transcript), secondary = stringResource(R.string.read_transcript_hint)) {
                        nav.pop()
                        nav.push(Screen.Read(talkId))
                    })
                    if (st.hasPoints) {
                        add(MenuItem(stringResource(R.string.main_points)) {
                            nav.push(Screen.Points(talkId))
                        })
                    }
                    add(MenuItem(stringResource(R.string.save_epub)) { activity.exportEpub(loadedTalk, showTranslation) })
                    add(MenuItem(stringResource(R.string.save_txt)) { activity.exportTxt(loadedTalk, showTranslation) })
                    add(MenuItem(stringResource(R.string.share_transcript)) { activity.shareTranscript(loadedTalk, showTranslation) })
                    add(MenuItem(stringResource(R.string.transcribe_again)) {
                        nav.pop()
                        activity.askTranscribe(loadedTalk)
                    })
                },
                onDismiss = { menu = false },
            )
        }
    }
}
