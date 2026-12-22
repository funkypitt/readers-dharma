package com.freedomfighter.readersdharma.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Paint
import android.graphics.text.LineBreaker
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.freedomfighter.readersdharma.App
import com.freedomfighter.readersdharma.MainActivity
import com.freedomfighter.readersdharma.R
import com.freedomfighter.readersdharma.data.FontChoice
import com.freedomfighter.readersdharma.data.Talk
import com.freedomfighter.readersdharma.data.Transcripts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Integrated whole-line StaticLayout paginated reader (inspired by Reader's Books / Launcher):
 * - Single StaticLayout paragraph with em-space indents so line metrics match drawing 1:1.
 * - Paginated strictly against the *measured* canvas height (`onSizeChanged`).
 * - Clipped at `pageBottom - pageTop` (the bottom of the page's last whole line), never at the canvas,
 *   guaranteeing zero half-cut lines and zero repeated lines across page turns.
 * - Both direct tap zones (left third = previous, right third = next, middle third = menu) AND
 *   visible `←` / `→` controls in the footer so the mechanism is immediately obvious.
 */
internal class TranscriptPageLayout(
    val layout: StaticLayout,
    val pageStarts: List<Int>,
    val pageHeight: Int,
) {
    val pageCount: Int get() = pageStarts.size
    fun pageTop(page: Int): Int = layout.getLineTop(pageStarts[page])
    fun pageBottom(page: Int): Int {
        val lastLine = if (page + 1 < pageStarts.size) pageStarts[page + 1] - 1 else layout.lineCount - 1
        return layout.getLineBottom(lastLine)
    }

    fun pageLastLine(page: Int): Int =
        if (page + 1 < pageStarts.size) pageStarts[page + 1] - 1 else layout.lineCount - 1

    fun pageStartChar(page: Int): Int = layout.getLineStart(pageStarts[page])
    fun pageFor(charOffset: Int): Int {
        var p = 0
        for (i in pageStarts.indices) {
            if (pageStartChar(i) <= charOffset) p = i else break
        }
        return p
    }
}

private fun readerLineSpacing(paint: TextPaint): Float {
    val natural = paint.fontMetrics.let { it.descent - it.ascent } / paint.textSize
    return if (natural > 1.3f) 1.7f / natural else 1.45f
}

internal fun buildTranscriptStaticLayout(
    text: CharSequence,
    paint: TextPaint,
    widthPx: Int,
): StaticLayout =
    StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx.coerceAtLeast(1))
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(0f, readerLineSpacing(paint))
        .setIncludePad(false)
        .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
        .setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
        .build()

internal fun paginateTranscriptLayout(layout: StaticLayout, pageHeight: Int): TranscriptPageLayout {
    val safeHeight = pageHeight.coerceAtLeast(1)
    val starts = ArrayList<Int>()
    var line = 0
    while (line < layout.lineCount) {
        starts += line
        val top = layout.getLineTop(line)
        var l = line
        while (l < layout.lineCount && layout.getLineBottom(l) - top <= safeHeight) l++
        if (l == line) l++
        line = l
    }
    if (starts.isEmpty()) starts += 0
    return TranscriptPageLayout(layout, starts, safeHeight)
}

internal fun formatParagraphsForReader(paragraphs: List<String>): String = buildString {
    paragraphs.forEachIndexed { i, p ->
        if (i > 0) append("\n\u2003\u2003")
        append(p.replace("\n", "\n\u2003\u2003"))
    }
}

@Composable
fun defaultReaderSp(): Int {
    val w = LocalConfiguration.current.smallestScreenWidthDp
    return (w / 20).coerceIn(18, 24)
}

@Composable
fun PagedReadScreen(nav: Nav, app: App, activity: MainActivity, talkId: Int) {
    val context = LocalContext.current
    val colors = LocalColors.current
    val settings by app.prefs.settings.collectAsState()
    val states by app.store.states.collectAsState()
    val st = states[talkId] ?: app.store.stateOf(talkId)
    val tick = rememberTick()
    val talk by produceState<Talk?>(null, talkId) {
        value = withContext(Dispatchers.IO) { app.catalog.talk(talkId) }
    }
    var showTranslation by remember(talkId) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    BackHandler { nav.pop() }

    val loadedTalk = talk ?: return
    val idStr = talkId.toString()
    val source = remember(idStr, st.transcript) { Transcripts.load(context, idStr)?.second.orEmpty() }
    val translation = remember(idStr, st.translation) {
        st.translation.takeIf { it.isNotBlank() }?.let { Transcripts.loadTranslation(context, idStr, it) }
    }

    val paragraphs = remember(source, translation, showTranslation) {
        Transcripts.asText(if (showTranslation) translation.orEmpty() else source)
            .split(Regex("\n\\s*\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }
    val fullText = remember(paragraphs) { formatParagraphsForReader(paragraphs) }
    val readerSp = if (settings.readerSp > 0) settings.readerSp else defaultReaderSp()

    var lastTurn by remember { mutableLongStateOf(System.currentTimeMillis()) }
    KeepScreenOn(lastTurn)

    var wantedChar by remember(talkId, showTranslation) {
        mutableIntStateOf(if (showTranslation) 0 else st.readerCharOffset)
    }
    var page by remember(talkId, showTranslation) { mutableIntStateOf(0) }
    val density = LocalDensity.current

    Page {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle(
                title = loadedTalk.title,
                onBack = { nav.pop() },
                trailing = "⋯",
                onTrailing = { menu = true },
            )
            if (translation != null) {
                Row(Modifier.fillMaxWidth()) {
                    Box(Modifier.weight(1f)) {
                        Side(end = false) {
                            TextRow(stringResource(R.string.transcript_word), inverted = !showTranslation, size = LocalTypo.current.title) {
                                showTranslation = false
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        Side(start = false) {
                            TextRow(stringResource(R.string.translation), inverted = showTranslation, size = LocalTypo.current.title) {
                                showTranslation = true
                            }
                        }
                    }
                }
                Rule()
            }
            if (fullText.isEmpty()) {
                Small(stringResource(R.string.no_text_yet), Modifier.padding(horizontal = rowPadH, vertical = 16.dp), maxLines = 4)
            } else {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val hPad = 24.dp
                    val topPad = 12.dp
                    val footerHeight = 44.dp
                    val navBar = WindowInsets.navigationBars.asPaddingBottom()
                    val estimatedWidthPx = with(density) { (maxWidth - hPad * 2).roundToPx().coerceAtLeast(64) }
                    val estimatedHeightPx = with(density) {
                        (maxHeight - topPad - footerHeight - navBar).toPx().coerceAtLeast(100f)
                    }
                    var canvasWidth by remember { mutableIntStateOf(0) }
                    var canvasHeight by remember { mutableIntStateOf(0) }
                    val widthPx = if (canvasWidth > 0) canvasWidth else estimatedWidthPx
                    val pageHeightPx = if (canvasHeight > 0) canvasHeight else estimatedHeightPx.toInt()
                    val fgArgb = colors.fg.toArgb()

                    val paint = remember(readerSp, settings.bookSerif, settings.font, fgArgb, density) {
                        TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                            color = fgArgb
                            textSize = with(density) { readerSp.sp.toPx() }
                            typeface = when {
                                settings.bookSerif -> context.resources.getFont(R.font.literata)
                                settings.font == FontChoice.MONO -> context.resources.getFont(R.font.roboto_mono)
                                else -> context.resources.getFont(R.font.roboto)
                            }
                        }
                    }

                    val paged = remember(fullText, widthPx, paint, pageHeightPx) {
                        paginateTranscriptLayout(buildTranscriptStaticLayout(fullText, paint, widthPx), pageHeightPx)
                    }

                    LaunchedEffect(paged) {
                        page = paged.pageFor(wantedChar).coerceIn(0, paged.pageCount - 1)
                    }
                    LaunchedEffect(page, paged, showTranslation) {
                        if (!showTranslation && page in 0 until paged.pageCount) {
                            val chOffset = paged.pageStartChar(page)
                            if (chOffset != st.readerCharOffset) {
                                app.store.updateTalk(talkId) { it.copy(readerCharOffset = chOffset) }
                            }
                        }
                    }

                    val safePage = page.coerceIn(0, paged.pageCount - 1)
                    fun next() {
                        lastTurn = System.currentTimeMillis()
                        if (safePage + 1 < paged.pageCount) {
                            page = safePage + 1
                            wantedChar = paged.pageStartChar(page)
                        }
                    }
                    fun prev() {
                        lastTurn = System.currentTimeMillis()
                        if (safePage > 0) {
                            page = safePage - 1
                            wantedChar = paged.pageStartChar(page)
                        }
                    }

                    val progress = ((paged.pageStartChar(safePage).toFloat() / fullText.length.coerceAtLeast(1)) * 100).toInt()

                    Column(
                        Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = hPad)
                    ) {
                        VSpace(topPad)
                        Canvas(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .onSizeChanged {
                                    canvasWidth = it.width
                                    canvasHeight = it.height
                                }
                                .pointerInput(paged, safePage) {
                                    detectTapGestures(
                                        onTap = { pos ->
                                            when {
                                                pos.x < size.width / 3f -> prev()
                                                pos.x > size.width * 2f / 3f -> next()
                                                else -> menu = true
                                            }
                                        },
                                        onLongPress = { tick(); menu = true },
                                    )
                                }
                        ) {
                            drawIntoCanvas { c ->
                                val n = c.nativeCanvas
                                val top = paged.pageTop(safePage)
                                val bottom = paged.pageBottom(safePage)
                                n.save()
                                n.clipRect(0f, 0f, size.width, (bottom - top).toFloat().coerceAtMost(size.height))
                                n.translate(0f, -top.toFloat())
                                paged.layout.draw(n)
                                n.restore()
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().height(footerHeight),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(44.dp).noRippleClickable(enabled = safePage > 0) { prev() },
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Small("←", color = if (safePage > 0) colors.fg else colors.rule, maxLines = 1, align = TextAlign.Start)
                            }
                            Small(
                                loadedTalk.teacherName,
                                Modifier.weight(1f),
                                maxLines = 1,
                                align = TextAlign.Start,
                            )
                            Small(
                                "${safePage + 1}/${paged.pageCount} · $progress%",
                                maxLines = 1,
                                align = TextAlign.End,
                            )
                            Box(
                                Modifier.size(44.dp).noRippleClickable(enabled = safePage + 1 < paged.pageCount) { next() },
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                Small("→", color = if (safePage + 1 < paged.pageCount) colors.fg else colors.rule, maxLines = 1, align = TextAlign.End)
                            }
                        }
                    }
                }
            }
        }

        if (menu) {
            TextMenu(
                title = loadedTalk.title,
                items = buildList {
                    add(MenuItem(stringResource(R.string.reader_larger), "$readerSp → ${(readerSp + 2).coerceAtMost(40)}") {
                        app.prefs.setReaderSp((readerSp + 2).coerceAtMost(40))
                    })
                    add(MenuItem(stringResource(R.string.reader_smaller), "$readerSp → ${(readerSp - 2).coerceAtLeast(14)}") {
                        app.prefs.setReaderSp((readerSp - 2).coerceAtLeast(14))
                    })
                    val serifLabel = stringResource(if (settings.bookSerif) R.string.font_serif else R.string.font_sans) +
                        " → " + stringResource(if (settings.bookSerif) R.string.font_sans else R.string.font_serif)
                    add(MenuItem(stringResource(R.string.font), serifLabel) {
                        app.prefs.setBookSerif(!settings.bookSerif)
                    })
                    add(MenuItem(stringResource(R.string.read_text), secondary = stringResource(R.string.read_text_hint)) {
                        nav.pop()
                        nav.push(Screen.Text(talkId))
                    })
                    add(MenuItem(stringResource(R.string.read_selectable), secondary = stringResource(R.string.read_transcript_hint)) {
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
                },
                onDismiss = { menu = false },
            )
        }
    }
}

/**
 * Scrollable, selectable paragraph reader (for copying quotes/passages cleanly).
 */
@Composable
fun ReadScreen(nav: Nav, app: App, activity: MainActivity, talkId: Int) {
    val context = LocalContext.current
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

    val source = remember(idStr, st.transcript) { Transcripts.load(context, idStr)?.second.orEmpty() }
    val translation = remember(idStr, st.translation) {
        st.translation.takeIf { it.isNotBlank() }?.let { Transcripts.loadTranslation(context, idStr, it) }
    }
    val paragraphs = remember(source, translation, showTranslation) {
        Transcripts.asText(if (showTranslation) translation.orEmpty() else source)
            .split(Regex("\n\\s*\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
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
            if (paragraphs.isEmpty()) {
                Small(stringResource(R.string.no_text_yet), Modifier.padding(horizontal = rowPadH, vertical = 16.dp), maxLines = 4)
            }
            SelectionContainer(Modifier.weight(1f)) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)) {
                    items(paragraphs) { paragraph ->
                        T(
                            paragraph,
                            Modifier.fillMaxWidth().padding(horizontal = rowPadH, vertical = 8.dp),
                            size = typo.title,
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
                    add(MenuItem(stringResource(R.string.read_text), secondary = stringResource(R.string.read_text_hint)) {
                        nav.pop()
                        nav.push(Screen.Text(talkId))
                    })
                    if (st.hasPoints) {
                        add(MenuItem(stringResource(R.string.main_points)) {
                            nav.push(Screen.Points(talkId))
                        })
                    }
                    add(MenuItem(stringResource(R.string.save_epub)) { activity.exportEpub(loadedTalk, showTranslation) })
                    add(MenuItem(stringResource(R.string.save_txt)) { activity.exportTxt(loadedTalk, showTranslation) })
                    add(MenuItem(stringResource(R.string.share_transcript)) { activity.shareTranscript(loadedTalk, showTranslation) })
                },
                onDismiss = { menu = false },
            )
        }
    }
}

/**
 * Main points screen (theme + bullet points produced locally by Qwen 2.5 3B).
 */
@Composable
fun PointsScreen(nav: Nav, app: App, activity: MainActivity, talkId: Int) {
    val context = LocalContext.current
    val typo = LocalTypo.current
    val states by app.store.states.collectAsState()
    val st = states[talkId] ?: app.store.stateOf(talkId)
    val talk by produceState<Talk?>(null, talkId) {
        value = withContext(Dispatchers.IO) { app.catalog.talk(talkId) }
    }
    BackHandler { nav.pop() }
    val loadedTalk = talk ?: return
    val pointsText = remember(talkId, st.hasPoints) { Transcripts.loadPoints(context, talkId.toString()).orEmpty() }
    val blocks = remember(pointsText) {
        pointsText.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
    }

    Page {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle(
                stringResource(R.string.main_points),
                onBack = { nav.pop() },
            )
            SelectionContainer(Modifier.weight(1f)) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)) {
                    item {
                        T(
                            loadedTalk.title,
                            Modifier.padding(horizontal = rowPadH, vertical = 6.dp),
                            size = typo.tile,
                            align = TextAlign.Start,
                        )
                        Small(
                            loadedTalk.teacherName,
                            Modifier.padding(horizontal = rowPadH).padding(bottom = 10.dp),
                            maxLines = 1,
                        )
                        Rule(Modifier.padding(bottom = 8.dp))
                    }
                    items(blocks) { line ->
                        T(
                            line,
                            Modifier.fillMaxWidth().padding(horizontal = rowPadH, vertical = 7.dp),
                            size = typo.title,
                            align = TextAlign.Start,
                            lineHeightMul = 1.4f,
                        )
                    }
                    item {
                        Rule(Modifier.padding(vertical = 10.dp))
                        TextRow(stringResource(R.string.read_paged), size = typo.title) {
                            nav.pop()
                            nav.push(Screen.PagedRead(talkId))
                        }
                        TextRow(stringResource(R.string.rewrite_points), size = typo.title) {
                            activity.makePoints(loadedTalk)
                            nav.pop()
                        }
                    }
                }
            }
            Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
        }
    }
}

@Composable
private fun WindowInsets.asPaddingBottom(): Dp =
    with(LocalDensity.current) { getBottom(this).toDp() }

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun KeepScreenOn(lastTurn: Long) {
    val view = LocalView.current
    val window = view.context.findActivity()?.window
    DisposableEffect(window) {
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    LaunchedEffect(lastTurn, window) {
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        delay(15 * 60_000L)
        window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
