package com.freedomfighter.readersdharma.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.freedomfighter.readersdharma.MainActivity
import com.freedomfighter.readersdharma.R
import com.freedomfighter.readersdharma.data.Chapters
import com.freedomfighter.readersdharma.data.SharedSelection
import com.freedomfighter.readersdharma.data.parseDharmaLink
import com.freedomfighter.readersdharma.data.teacherInitials
import com.freedomfighter.readersdharma.net.TeacherPhotos
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun T(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = LocalTypo.current.tile,
    color: Color = LocalColors.current.fg,
    align: TextAlign = LocalTypo.current.textAlign,
    maxLines: Int = Int.MAX_VALUE,
    lineHeightMul: Float = 1.28f,
    softWrap: Boolean = true,
    heading: Boolean = false,
) {
    val typo = LocalTypo.current
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontFamily = if (heading) typo.headingFamily else typo.family,
            fontWeight = if (heading) typo.headingWeight else typo.weight,
            fontSize = size,
            lineHeight = size * lineHeightMul,
            textAlign = align,
        ),
        maxLines = maxLines,
        softWrap = softWrap,
        overflow = if (softWrap) TextOverflow.Ellipsis else TextOverflow.Clip,
    )
}

@Composable
fun Small(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalColors.current.dim,
    maxLines: Int = 2,
    align: TextAlign = LocalTypo.current.textAlign,
) {
    val typo = LocalTypo.current
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontFamily = typo.metaFamily,
            fontWeight = typo.weight,
            fontSize = typo.small,
            lineHeight = typo.small * 1.3f,
            textAlign = align,
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Small rounded pill badge used in polished mode for language, format, and personal marks. */
@Composable
fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    invertedParent: Boolean = false,
) {
    val colors = LocalColors.current
    val typo = LocalTypo.current
    val bg = when {
        invertedParent -> colors.onAccent.copy(alpha = 0.16f)
        accent -> colors.accent.copy(alpha = if (colors.isDark) 0.20f else 0.14f)
        else -> colors.tile2
    }
    val fg = when {
        invertedParent -> colors.onAccent
        accent -> colors.accent
        else -> colors.dim
    }
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        BasicText(
            text = text,
            maxLines = 1,
            style = TextStyle(
                color = fg,
                fontFamily = typo.metaFamily,
                fontWeight = typo.weight,
                fontSize = 12.sp,
                lineHeight = 14.sp,
            ),
        )
    }
}

/**
 * Circular portrait medallion for a Dharma Seed teacher: loads lazily on demand and caches
 * permanently on disk for offline viewing, falling back to a calm initials medallion.
 */
@Composable
fun TeacherAvatar(
    teacherId: Int,
    name: String,
    photo: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    showPhoto: Boolean = true,
) {
    val context = LocalContext.current
    val colors = LocalColors.current
    val typo = LocalTypo.current
    val bitmap by produceState(
        initialValue = if (showPhoto && photo.isNotBlank()) TeacherPhotos.peek(teacherId) else null,
        key1 = teacherId,
        key2 = photo,
        key3 = showPhoto,
    ) {
        value = if (showPhoto && photo.isNotBlank()) {
            TeacherPhotos.load(context, teacherId, photo)
        } else null
    }

    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.tile2)
            .border(1.2.dp, colors.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val img = bitmap
        if (img != null) {
            Image(
                bitmap = img,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            BasicText(
                text = teacherInitials(name),
                maxLines = 1,
                style = TextStyle(
                    color = if (colors.polished) colors.accent else colors.fg,
                    fontFamily = typo.headingFamily,
                    fontWeight = typo.headingWeight,
                    fontSize = (size.value * 0.34f).sp,
                    textAlign = TextAlign.Center,
                ),
            )
        }
    }
}

/**
 * Direct 1-tap circular offline download control on talk rows:
 * `↓` ring when online-only, burgundy progress arc when downloading/queued, and soft `✓` disc when stored offline.
 */
@Composable
fun SoftDownloadDisc(
    downloaded: Boolean,
    downloading: Boolean,
    queued: Boolean,
    percent: Int,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    onClick: () -> Unit,
) {
    val colors = LocalColors.current
    val active = downloading || queued
    val bg = when {
        downloaded -> colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.13f)
        active -> colors.tile2
        else -> Color.Transparent
    }
    val ring = when {
        downloaded -> colors.accent.copy(alpha = 0.38f)
        active -> colors.border
        else -> colors.fg.copy(alpha = if (colors.isDark) 0.30f else 0.25f)
    }
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .border(1.2.dp, ring, CircleShape)
            .noRippleClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            if (active) {
                val stroke = 2.2.dp.toPx()
                val pad = stroke / 2f + 1.dp.toPx()
                val sweep = 360f * ((if (downloading) percent.coerceIn(8, 100) else 12) / 100f)
                drawArc(
                    color = colors.accent,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = androidx.compose.ui.geometry.Size(w - pad * 2, h - pad * 2),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                val sq = w * 0.24f
                drawRoundRect(
                    color = colors.accent,
                    topLeft = Offset((w - sq) / 2f, (h - sq) / 2f),
                    size = androidx.compose.ui.geometry.Size(sq, sq),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
                )
            } else if (downloaded) {
                val st = 1.9.dp.toPx()
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.30f, h * 0.52f)
                    lineTo(w * 0.45f, h * 0.67f)
                    lineTo(w * 0.72f, h * 0.36f)
                }
                drawPath(path, color = colors.accent, style = Stroke(width = st, cap = StrokeCap.Round))
            } else {
                val fg = colors.dim
                val st = 1.6.dp.toPx()
                // Vertical shaft + arrow head + subtle base tray
                drawLine(fg, Offset(w * 0.50f, h * 0.27f), Offset(w * 0.50f, h * 0.62f), strokeWidth = st, cap = StrokeCap.Round)
                drawLine(fg, Offset(w * 0.36f, h * 0.49f), Offset(w * 0.50f, h * 0.63f), strokeWidth = st, cap = StrokeCap.Round)
                drawLine(fg, Offset(w * 0.64f, h * 0.49f), Offset(w * 0.50f, h * 0.63f), strokeWidth = st, cap = StrokeCap.Round)
                drawLine(fg, Offset(w * 0.33f, h * 0.73f), Offset(w * 0.67f, h * 0.73f), strokeWidth = st, cap = StrokeCap.Round)
            }
        }
    }
}

/**
 * Soft circular play/pause disc inspired by "Les méditations" (enpleineconscience.ch):
 * warm hairline ring when idle, filling with deep burgundy accent immediately on tap/play.
 */
@Composable
fun SoftPlayDisc(
    playing: Boolean,
    waiting: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    onClick: () -> Unit,
) {
    val colors = LocalColors.current
    val active = playing || waiting
    val bg = if (active) colors.accent else Color.Transparent
    val fg = if (active) colors.onAccent else colors.fg
    val ringColor = colors.fg.copy(alpha = if (colors.isDark) 0.45f else 0.38f)
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .then(if (!active) Modifier.border(1.4.dp, ringColor, CircleShape) else Modifier)
            .noRippleClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size * 0.44f)) {
            val w = this.size.width
            val h = this.size.height
            if (playing) {
                val barW = w * 0.22f
                val barH = h * 0.72f
                val top = (h - barH) / 2f
                drawRoundRect(
                    color = fg,
                    topLeft = Offset(w * 0.20f, top),
                    size = androidx.compose.ui.geometry.Size(barW, barH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2f),
                )
                drawRoundRect(
                    color = fg,
                    topLeft = Offset(w * 0.58f, top),
                    size = androidx.compose.ui.geometry.Size(barW, barH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2f),
                )
            } else if (waiting) {
                val dotR = w * 0.095f
                val cy = h / 2f
                drawCircle(color = fg, radius = dotR, center = Offset(w * 0.22f, cy))
                drawCircle(color = fg, radius = dotR, center = Offset(w * 0.50f, cy))
                drawCircle(color = fg, radius = dotR, center = Offset(w * 0.78f, cy))
            } else {
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.28f, h * 0.16f)
                    lineTo(w * 0.84f, h * 0.50f)
                    lineTo(w * 0.28f, h * 0.84f)
                    close()
                }
                drawPath(path = path, color = fg)
            }
        }
    }
}

/** Delicate 8-spoked Dharma wheel drawn cleanly on Canvas for the polished theme. */
@Composable
fun DharmaWheelMark(modifier: Modifier = Modifier, color: Color = LocalColors.current.accent) {
    Canvas(modifier) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        val outerR = r * 0.78f
        val hubR = r * 0.22f
        val tipR = r * 0.94f
        val strokeW = (size.minDimension * 0.065f).coerceAtLeast(1.8f)

        drawCircle(color = color, radius = outerR, center = c, style = Stroke(width = strokeW))
        drawCircle(color = color, radius = hubR, center = c, style = Stroke(width = strokeW * 0.85f))
        for (i in 0 until 8) {
            val angle = Math.toRadians(i * 45.0)
            val dx = cos(angle).toFloat()
            val dy = sin(angle).toFloat()
            drawLine(
                color = color,
                start = Offset(c.x + dx * hubR, c.y + dy * hubR),
                end = Offset(c.x + dx * tipR, c.y + dy * tipR),
                strokeWidth = strokeW * 0.8f,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
fun Rule(modifier: Modifier = Modifier, color: Color = LocalColors.current.rule) {
    val colors = LocalColors.current
    if (colors.tiles) {
        Spacer(modifier.height(if (colors.polished) 3.dp else 4.dp))
        return
    }
    val c = color
    Canvas(modifier.fillMaxWidth().height(1.dp)) { drawRect(c) }
}

val rowPadH = 28.dp
val rowPadV = 20.dp
val tileGap = 12.dp
val tileCorner = 18.dp
val polishedCorner = 18.dp

val LocalInTile = compositionLocalOf { false }

data class CardEdges(val start: Boolean = true, val end: Boolean = true)
val LocalCardEdges = compositionLocalOf { CardEdges() }

@Composable
fun Side(start: Boolean = true, end: Boolean = true, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalCardEdges provides CardEdges(start, end), content = content)

@Composable
fun cardMargins(): Pair<Dp, Dp> {
    val e = LocalCardEdges.current
    val gap = if (LocalColors.current.polished) 16.dp else tileGap
    return Pair(if (e.start) gap else gap / 2, if (e.end) gap else gap / 2)
}

@Composable
fun Modifier.tileCard(
    bg: Color = LocalColors.current.tile,
    vertical: Dp = if (LocalColors.current.polished) 4.5.dp else 4.dp,
    inverted: Boolean = false,
): Modifier {
    val colors = LocalColors.current
    val (start, end) = cardMargins()
    if (!colors.tiles || LocalInTile.current) return this
    val corner = RoundedCornerShape(if (colors.polished) polishedCorner else tileCorner)
    val base = this
        .padding(start = start, end = end, top = vertical, bottom = vertical)
        .clip(corner)
        .background(bg)
    return if (colors.polished) {
        base.border(1.2.dp, if (inverted) colors.accent else colors.border, corner)
    } else base
}

fun Modifier.noRippleClickable(enabled: Boolean = true, onClick: () -> Unit): Modifier = this.then(
    Modifier.clickable(
        interactionSource = MutableInteractionSource(),
        indication = null,
        enabled = enabled,
        onClick = onClick,
    )
)

@Composable
fun TextRow(
    text: String,
    modifier: Modifier = Modifier,
    inverted: Boolean = false,
    secondary: String? = null,
    maxLines: Int = 1,
    secondaryMaxLines: Int = 1,
    size: TextUnit = LocalTypo.current.tile,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalColors.current
    val tiles = colors.tiles
    val polished = colors.polished
    val inTile = LocalInTile.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg = when {
        inverted -> colors.accent
        tiles && pressed && onClick != null -> colors.press
        tiles && !inTile -> colors.tile
        else -> Color.Transparent
    }
    val fg = if (inverted) colors.onAccent else colors.fg
    val dim = if (inverted) colors.onAccent.copy(alpha = 0.68f) else colors.dim
    val (marginStart, marginEnd) = cardMargins()
    val corner = RoundedCornerShape(if (inTile) 0.dp else if (polished) polishedCorner else tileCorner)
    val vGap = if (polished) 4.5.dp else 4.dp
    val shape = if (tiles) {
        Modifier
            .padding(
                start = if (inTile) 0.dp else marginStart,
                end = if (inTile) 0.dp else marginEnd,
                top = if (inTile) 0.dp else vGap,
                bottom = if (inTile) 0.dp else vGap,
            )
            .clip(corner)
            .then(if (polished && !inTile) Modifier.border(1.2.dp, if (inverted) colors.accent else colors.border, corner) else Modifier)
    } else Modifier
    val innerH = when {
        polished && !inTile -> 18.dp
        tiles && !inTile -> rowPadH - tileGap
        else -> rowPadH
    }
    val innerV = if (polished) 13.dp else rowPadV * 0.7f
    Column(
        modifier
            .fillMaxWidth()
            .then(shape)
            .background(bg)
            .then(if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick) else Modifier)
            .padding(horizontal = innerH, vertical = innerV)
    ) {
        T(text, size = size, color = fg, maxLines = maxLines, heading = polished && size == LocalTypo.current.tile)
        if (secondary != null) {
            if (polished) Spacer(Modifier.height(2.dp))
            Small(secondary, color = dim, maxLines = secondaryMaxLines)
        }
    }
}

private val glyphTarget = 44.dp
private val glyphGap = 12.dp

@Composable
fun ScreenTitle(
    title: String,
    onBack: (() -> Unit)?,
    trailing: String? = null,
    onTrailing: (() -> Unit)? = null,
    onTitle: (() -> Unit)? = null,
    actions: List<Pair<String, () -> Unit>> = emptyList(),
    prominent: Boolean = false,
    showChevron: Boolean = onTitle != null,
) {
    val colors = LocalColors.current
    val card = prominent && colors.tiles && onTitle != null
    Row(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .heightIn(min = if (prominent) 64.dp else 56.dp)
            .padding(start = if (card) 0.dp else rowPadH, end = rowPadH, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(
                Modifier.size(glyphTarget).noRippleClickable(onClick = onBack),
                contentAlignment = Alignment.CenterStart,
            ) { T("←", size = LocalTypo.current.title, color = colors.dim, align = TextAlign.Start) }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            Row(
                Modifier
                    .then(if (prominent) Modifier else Modifier.fillMaxWidth())
                    .then(if (card) Modifier.tileCard() else Modifier)
                    .then(
                        when {
                            onTitle != null -> Modifier.noRippleClickable(onClick = onTitle)
                            onBack != null -> Modifier.noRippleClickable(onClick = onBack)
                            else -> Modifier
                        }
                    )
                    .then(
                        if (card) Modifier.padding(horizontal = if (colors.polished) 16.dp else rowPadH - tileGap, vertical = 10.dp)
                        else if (prominent) Modifier.padding(vertical = 10.dp)
                        else Modifier
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                T(
                    title,
                    Modifier.weight(1f, fill = false),
                    size = if (prominent) LocalTypo.current.tile else LocalTypo.current.title,
                    color = if (prominent) colors.fg else if (colors.polished) colors.fg.copy(alpha = 0.85f) else colors.dim,
                    maxLines = 1,
                    align = TextAlign.Start,
                    heading = colors.polished && prominent,
                )
                if (showChevron) {
                    T(
                        "  ▾",
                        size = LocalTypo.current.title,
                        color = if (colors.polished) colors.accent else colors.dim,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        actions.forEachIndexed { i, (label, action) ->
            if (i > 0) Spacer(Modifier.width(glyphGap))
            val actionShape = RoundedCornerShape(12.dp)
            Box(
                Modifier
                    .size(glyphTarget)
                    .then(
                        if (colors.polished) {
                            Modifier.clip(actionShape).background(colors.tile).border(1.dp, colors.border, actionShape)
                        } else Modifier
                    )
                    .noRippleClickable(onClick = action),
                contentAlignment = Alignment.Center,
            ) {
                val starColored = colors.polished && label == "★"
                T(
                    label,
                    size = LocalTypo.current.title,
                    color = if (starColored) colors.accent else if (colors.polished) colors.fg else colors.dim,
                    align = TextAlign.Center,
                )
            }
        }
        if (trailing != null) {
            if (actions.isNotEmpty()) Spacer(Modifier.width(glyphGap))
            val trailShape = RoundedCornerShape(12.dp)
            Box(
                Modifier
                    .size(glyphTarget)
                    .then(
                        if (colors.polished) {
                            Modifier.clip(trailShape).background(colors.tile).border(1.dp, colors.border, trailShape)
                        } else Modifier
                    )
                    .then(if (onTrailing != null) Modifier.noRippleClickable(onClick = onTrailing) else Modifier),
                contentAlignment = if (colors.polished) Alignment.Center else Alignment.CenterEnd,
            ) {
                T(trailing, size = LocalTypo.current.title, align = if (colors.polished) TextAlign.Center else TextAlign.End)
            }
        }
    }
    if (!colors.polished) Rule()
}

val LINK = Regex("""(https?://[^\s<>"')\]]+|www\.[^\s<>"')\]]+)""", RegexOption.IGNORE_CASE)

@Composable
fun LinkedText(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = LocalTypo.current.tile,
    color: Color = LocalColors.current.fg,
    maxLines: Int = Int.MAX_VALUE,
    onOverflow: (Boolean) -> Unit = {},
    onCopied: (String) -> Unit = {},
    durationMs: Long = 0,
    onTime: ((Long) -> Unit)? = null,
) {
    val context = LocalContext.current
    val colors = LocalColors.current
    val typo = LocalTypo.current
    val clipboard = LocalClipboardManager.current
    val spans = remember(text) {
        LINK.findAll(text).map { m ->
            val clean = m.value.trimEnd('.', ',', ';', ':', '!', '?', '…')
            (m.range.first until m.range.first + clean.length) to clean
        }.filter { it.second.length > 4 }.toList()
    }
    val times = remember(text, spans, durationMs, onTime != null) {
        if (onTime == null) emptyList()
        else Chapters.times(text, durationMs)
            .filter { (range, _) -> spans.none { (r, _) -> range.first <= r.last && range.last >= r.first } }
    }
    val linkColor = if (colors.polished) colors.accent else colors.fg
    val annotated = remember(text, spans, times, linkColor) {
        buildAnnotatedString {
            append(text)
            (spans.map { it.first } + times.map { it.first }).forEach { range ->
                addStyle(
                    SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                    range.first,
                    range.last + 1,
                )
            }
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    fun linkAt(offset: Offset): String? {
        val l = layout ?: return null
        val i = l.getOffsetForPosition(offset)
        return spans.firstOrNull { (range, _) -> i >= range.first && i <= range.last + 1 }?.second
    }
    BasicText(
        text = annotated,
        modifier = modifier.pointerInput(spans, times) {
            detectTapGestures(
                onTap = { where ->
                    val i = layout?.getOffsetForPosition(where)
                    val time = if (i == null) null else times.firstOrNull { (range, _) -> i >= range.first && i <= range.last + 1 }
                    if (time != null && onTime != null) {
                        onTime(time.second)
                        return@detectTapGestures
                    }
                    val url = linkAt(where) ?: return@detectTapGestures
                    val full = if (url.startsWith("http", true)) url else "https://$url"
                    if (context is MainActivity && (SharedSelection.parseAny(full) != null || parseDharmaLink(full) != null)) {
                        context.openSharedText(full)
                    } else {
                        openBrowserUrl(context, full)
                    }
                },
                onLongPress = { where ->
                    val what = linkAt(where) ?: text
                    clipboard.setText(AnnotatedString(what))
                    if (android.os.Build.VERSION.SDK_INT < 33) onCopied(what)
                },
            )
        },
        style = TextStyle(
            color = color,
            fontFamily = typo.family,
            fontWeight = typo.weight,
            fontSize = size,
            lineHeight = size * 1.45f,
            textAlign = TextAlign.Start,
        ),
        maxLines = maxLines,
        onTextLayout = { layout = it; onOverflow(it.hasVisualOverflow) },
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun Notice(text: String, onDismiss: () -> Unit) {
    if (text.isBlank()) return
    val colors = LocalColors.current
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().background(colors.bg).padding(top = 4.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .then(if (colors.polished) Modifier.padding(horizontal = 14.dp, vertical = 6.dp).clip(RoundedCornerShape(14.dp)) else Modifier)
                    .background(colors.accent)
                    .noRippleClickable(onClick = onDismiss)
                    .padding(horizontal = rowPadH, vertical = 14.dp)
            ) {
                T(text, size = LocalTypo.current.small * 1.15f, color = colors.onAccent, align = TextAlign.Start, maxLines = 6)
            }
        }
    }
}

@Composable
fun Page(content: @Composable () -> Unit) {
    val colors = LocalColors.current
    Box(Modifier.fillMaxSize().background(colors.bg)) {
        content()
    }
}

data class MenuItem(val label: String, val secondary: String? = null, val inverted: Boolean = false, val action: () -> Unit)

@Composable
fun TextMenu(
    title: String?,
    items: List<MenuItem>,
    onDismiss: () -> Unit,
    footer: List<MenuItem> = emptyList(),
    dismissOnSelect: Boolean = true,
) {
    val colors = LocalColors.current
    BackHandler(onBack = onDismiss)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (colors.polished) 0.52f else 0.6f))
            .noRippleClickable(onClick = onDismiss)
    ) {
        val tiles = colors.tiles
        val sheetShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        CompositionLocalProvider(LocalInTile provides true) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 16.dp)
                    .fillMaxWidth()
                    .then(
                        if (tiles) {
                            Modifier
                                .padding(horizontal = if (colors.polished) 10.dp else tileGap)
                                .clip(sheetShape)
                                .then(if (colors.polished) Modifier.border(1.dp, colors.border, sheetShape) else Modifier)
                        } else Modifier
                    )
                    .background(if (tiles) colors.tile else colors.bg)
                    .noRippleClickable { }
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                if (tiles) Spacer(Modifier.height(10.dp)) else Rule(color = colors.fg)
                if (title != null) {
                    Small(
                        title,
                        Modifier.padding(horizontal = rowPadH).padding(top = 12.dp, bottom = 4.dp),
                        color = if (colors.polished) colors.accent else colors.dim,
                        maxLines = 1,
                    )
                }
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    items.forEach { item ->
                        TextRow(item.label, inverted = item.inverted, secondary = item.secondary, onClick = {
                            if (dismissOnSelect) onDismiss()
                            item.action()
                        })
                    }
                    if (footer.isNotEmpty()) {
                        if (tiles) {
                            if (items.isNotEmpty()) {
                                Canvas(Modifier.fillMaxWidth().padding(horizontal = rowPadH, vertical = 6.dp).height(1.dp)) {
                                    drawRect(if (colors.polished) colors.border else colors.press)
                                }
                            }
                        } else {
                            Rule(Modifier.padding(vertical = 6.dp))
                        }
                        footer.forEach { item ->
                            TextRow(item.label, inverted = item.inverted, secondary = item.secondary, size = LocalTypo.current.title, onClick = {
                                onDismiss()
                                item.action()
                            })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
fun TextPrompt(
    title: String,
    initial: String = "",
    confirm: String = stringResource(R.string.action_ok),
    password: Boolean = false,
    multiline: Boolean = false,
    allowEmpty: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text,
    selectAll: Boolean = false,
    onDone: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val colors = LocalColors.current
    var field by remember {
        mutableStateOf(
            TextFieldValue(
                initial,
                selection = if (selectAll) TextRange(0, initial.length) else TextRange(initial.length),
            )
        )
    }
    val value = field.text
    val canConfirm = allowEmpty || value.isNotBlank()
    val focus = remember { FocusRequester() }
    BackHandler(onBack = onCancel)
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (colors.polished) 0.52f else 0.6f))
            .noRippleClickable(onClick = onCancel)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .imePadding()
    ) {
        val tiles = colors.tiles
        val promptShape = RoundedCornerShape(24.dp)
        CompositionLocalProvider(LocalInTile provides true) {
            Column(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .then(
                        if (tiles) {
                            Modifier
                                .padding(horizontal = 14.dp)
                                .clip(promptShape)
                                .then(if (colors.polished) Modifier.border(1.dp, colors.border, promptShape) else Modifier)
                        } else Modifier
                    )
                    .background(if (tiles) colors.tile else colors.bg)
                    .noRippleClickable { }
            ) {
                if (tiles) Spacer(Modifier.height(10.dp)) else Rule(color = colors.fg)
                Small(
                    title,
                    Modifier.padding(horizontal = rowPadH).padding(top = 14.dp),
                    color = if (colors.polished) colors.accent else colors.dim,
                )
                ReaderTextField(
                    value = field,
                    onValueChange = { field = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = rowPadH, vertical = 10.dp).focusRequester(focus),
                    imeAction = if (multiline) ImeAction.Default else ImeAction.Done,
                    onImeAction = { if (!multiline && canConfirm) onDone(value.trim()) },
                    password = password,
                    singleLine = !multiline,
                    keyboard = keyboard,
                )
                Rule()
                Row(Modifier.fillMaxWidth()) {
                    Box(Modifier.weight(1f)) { TextRow(stringResource(R.string.action_cancel), onClick = onCancel) }
                    Box(Modifier.weight(1f)) {
                        TextRow(confirm, inverted = canConfirm, onClick = { if (canConfirm) onDone(value.trim()) })
                    }
                }
                if (tiles) Spacer(Modifier.height(6.dp)) else Rule(color = colors.fg)
            }
        }
    }
}

@Composable
fun ReaderTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    imeAction: ImeAction = ImeAction.Search,
    onImeAction: () -> Unit = {},
    password: Boolean = false,
    singleLine: Boolean = true,
    keyboard: KeyboardType = KeyboardType.Text,
) {
    val colors = LocalColors.current
    val typo = LocalTypo.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else 6,
        textStyle = TextStyle(
            color = colors.fg,
            fontFamily = typo.family,
            fontWeight = typo.weight,
            fontSize = if (singleLine) typo.tile else typo.title,
            lineHeight = (if (singleLine) typo.tile else typo.title) * 1.35f,
        ),
        cursorBrush = SolidColor(if (colors.polished) colors.accent else colors.fg),
        keyboardOptions = KeyboardOptions(
            imeAction = imeAction,
            keyboardType = if (password) KeyboardType.Password else keyboard,
        ),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardActions = KeyboardActions(onAny = { onImeAction() }),
        decorationBox = { inner ->
            Box {
                if (value.text.isEmpty()) T(placeholder, size = if (singleLine) typo.tile else typo.title, color = colors.dim, align = TextAlign.Start)
                inner()
            }
        },
    )
}

@Composable
fun ReaderTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    imeAction: ImeAction = ImeAction.Search,
    onImeAction: () -> Unit = {},
    password: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text,
) {
    val colors = LocalColors.current
    val typo = LocalTypo.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = true,
        textStyle = TextStyle(color = colors.fg, fontFamily = typo.family, fontWeight = typo.weight, fontSize = typo.tile),
        cursorBrush = SolidColor(if (colors.polished) colors.accent else colors.fg),
        keyboardOptions = KeyboardOptions(imeAction = imeAction, keyboardType = if (password) KeyboardType.Password else keyboard),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardActions = KeyboardActions(onAny = { onImeAction() }),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) T(placeholder, color = colors.dim, align = TextAlign.Start)
                inner()
            }
        },
    )
}

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.pressable(
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    interaction: MutableInteractionSource = MutableInteractionSource(),
): Modifier = this.then(
    Modifier.combinedClickable(
        interactionSource = interaction,
        indication = null,
        onLongClick = onLongPress,
        onClick = onClick,
    )
)

fun openBrowserUrl(context: Context, rawUrl: String) {
    val clean = rawUrl.trim()
    if (clean.isEmpty()) return
    val full = if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) clean else "https://$clean"
    val uri = Uri.parse(full)
    val base = Intent(Intent.ACTION_VIEW, uri)
        .addCategory(Intent.CATEGORY_BROWSABLE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val pm = context.packageManager
    val handlers = runCatching { pm.queryIntentActivities(base, 0) }.getOrDefault(emptyList())
    val selfMatches = handlers.any { it.activityInfo?.packageName == context.packageName }
    if (!selfMatches) {
        runCatching { context.startActivity(base) }
        return
    }
    val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org")).addCategory(Intent.CATEGORY_BROWSABLE)
    val defaultBrowser = runCatching {
        pm.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    }.getOrNull()?.takeIf {
        it.isNotBlank() && it != context.packageName && it != "android" &&
            handlers.any { h -> h.activityInfo?.packageName == it }
    }
    if (defaultBrowser != null) {
        val direct = Intent(base).setPackage(defaultBrowser)
        if (runCatching { context.startActivity(direct) }.isSuccess) return
    }
    val externalPackages = handlers.mapNotNull { it.activityInfo?.packageName }.filter { it != context.packageName }.distinct()
    if (externalPackages.size == 1) {
        val direct = Intent(base).setPackage(externalPackages.single())
        if (runCatching { context.startActivity(direct) }.isSuccess) return
    }
    val chooser = Intent.createChooser(base, null)
        .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, MainActivity::class.java)))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(chooser) }
}

@Composable
fun rememberTick(): () -> Unit {
    val haptic = LocalHapticFeedback.current
    val enabled = LocalHaptics.current
    return remember(enabled) { { if (enabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress) } }
}
