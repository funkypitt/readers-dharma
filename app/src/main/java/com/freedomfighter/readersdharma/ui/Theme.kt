package com.freedomfighter.readersdharma.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.freedomfighter.readersdharma.R
import com.freedomfighter.readersdharma.data.Align
import com.freedomfighter.readersdharma.data.FontChoice
import com.freedomfighter.readersdharma.data.LookMode
import com.freedomfighter.readersdharma.data.Palettes
import com.freedomfighter.readersdharma.data.Settings
import com.freedomfighter.readersdharma.data.TextSize

data class ReaderColors(
    val bg: Color,
    val fg: Color,
    val accent: Color = fg,
    val onAccent: Color = bg,
    val tile: Color = bg,
    val tile2: Color = bg,
    val press: Color = bg,
    val tiles: Boolean = false,
    val polished: Boolean = false,
    val dimOverride: Color? = null,
    val lineOverride: Color? = null,
) {
    val dim: Color get() = dimOverride ?: fg.copy(alpha = if (polished) 0.62f else 0.55f)
    val rule: Color get() = lineOverride ?: fg.copy(alpha = if (polished) 0.16f else 0.25f)
    val border: Color get() = lineOverride ?: fg.copy(alpha = if (isDark) 0.11f else 0.10f)
    val isDark: Boolean get() = bg.luminance() < 0.5f
}

private fun Color.luminance(): Float = 0.299f * red + 0.587f * green + 0.114f * blue

internal val BundledFraunces = FontFamily(
    Font(R.font.fraunces_semibold, FontWeight.SemiBold),
    Font(R.font.fraunces_semibold, FontWeight.Normal),
)
internal val BundledSans = FontFamily(
    Font(R.font.roboto_light, FontWeight.Light),
    Font(R.font.roboto_light, FontWeight.Normal),
    Font(R.font.roboto_bold, FontWeight.Bold),
)
internal val BundledSerif = FontFamily(
    Font(R.font.literata_regular, FontWeight.Normal),
    Font(R.font.literata_bold, FontWeight.Bold),
)
internal val BundledMono = FontFamily(
    Font(R.font.roboto_mono_regular, FontWeight.Normal),
    Font(R.font.roboto_mono_bold, FontWeight.Bold),
)

data class ReaderTypography(
    val family: FontFamily,
    val headingFamily: FontFamily,
    val metaFamily: FontFamily,
    val weight: FontWeight,
    val headingWeight: FontWeight,
    val tile: TextUnit,
    val alignLeft: Boolean,
    val polished: Boolean = false,
) {
    val small: TextUnit get() = if (polished) tile * 0.72f else tile * 0.62f
    val title: TextUnit get() = if (polished) tile * 0.86f else tile * 0.8f
    val big: TextUnit get() = if (polished) tile * 2.2f else tile * 2.2f
    val textAlign: TextAlign get() = if (alignLeft) TextAlign.Start else TextAlign.Center
}

val LocalColors = compositionLocalOf { ReaderColors(Color(0xFFFAF7F4), Color(0xFF3A261E)) }
val LocalTypo = compositionLocalOf {
    ReaderTypography(
        family = FontFamily.SansSerif,
        headingFamily = FontFamily.SansSerif,
        metaFamily = FontFamily.SansSerif,
        weight = FontWeight.Normal,
        headingWeight = FontWeight.SemiBold,
        tile = 20.sp,
        alignLeft = true,
    )
}
val LocalHaptics = compositionLocalOf { true }

@Composable
fun ReaderTheme(settings: Settings, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val p = Palettes.of(settings.theme, systemDark)
    val usePolished = when (settings.look) {
        LookMode.POLISHED -> true
        LookMode.MINIMAL -> false
        LookMode.AUTO -> p.polished
    }
    val effectiveTiles = if (usePolished) true else p.tiles
    val tileColor = when {
        p.tiles -> Color(p.tile)
        !usePolished -> Color(p.bg)
        Color(p.bg).luminance() < 0.5f -> Color(0xFF141518)
        else -> Color(0xFFF7F6F3)
    }
    val tile2Color = when {
        p.tiles -> Color(p.tile2)
        !usePolished -> Color(p.bg)
        Color(p.bg).luminance() < 0.5f -> Color(0xFF222429)
        else -> Color(0xFFEBE8E2)
    }
    val pressColor = when {
        p.tiles -> Color(p.press)
        !usePolished -> Color(p.bg)
        Color(p.bg).luminance() < 0.5f -> Color(0xFF282B32)
        else -> Color(0xFFE1DDD5)
    }

    val colors = ReaderColors(
        bg = Color(p.bg),
        fg = Color(p.fg),
        accent = Color(p.accent),
        onAccent = Color(p.onAccent),
        tile = tileColor,
        tile2 = tile2Color,
        press = pressColor,
        tiles = effectiveTiles,
        polished = usePolished,
        dimOverride = if (usePolished && p.dim != null) Color(p.dim) else null,
        lineOverride = if (usePolished && p.line != null) Color(p.line) else null,
    )
    // In the gentle "Les méditations" polished style, titles are set in Fraunces SemiBold and
    // body/secondary text uses clean regular-weight platform sans (unless the user explicitly
    // picks Serif or Monospace). Classic Reader's minimal mode keeps Roboto-Light.
    val family = when (settings.font) {
        FontChoice.SERIF -> BundledSerif
        FontChoice.SANS -> if (usePolished) FontFamily.SansSerif else BundledSans
        FontChoice.MONO -> BundledMono
    }
    val headingFamily = if (usePolished && settings.font != FontChoice.MONO) BundledFraunces else family
    val metaFamily = if (usePolished && settings.font != FontChoice.MONO) FontFamily.SansSerif else family
    val weight = if (!usePolished && settings.font == FontChoice.SANS) FontWeight.Light else FontWeight.Normal
    val headingWeight = if (usePolished && settings.font != FontChoice.MONO) FontWeight.SemiBold else weight

    val size = if (usePolished) {
        when (settings.textSize) {
            TextSize.SMALL -> 17.5.sp
            TextSize.MEDIUM -> 19.5.sp
            TextSize.LARGE -> 22.5.sp
        }
    } else {
        when (settings.textSize) {
            TextSize.SMALL -> 24.sp
            TextSize.MEDIUM -> 28.sp
            TextSize.LARGE -> 32.sp
        }
    }
    val typo = ReaderTypography(
        family = family,
        headingFamily = headingFamily,
        metaFamily = metaFamily,
        weight = weight,
        headingWeight = headingWeight,
        tile = size,
        alignLeft = settings.align == Align.LEFT,
        polished = usePolished,
    )
    CompositionLocalProvider(
        LocalColors provides colors,
        LocalTypo provides typo,
        LocalHaptics provides settings.haptics,
        content = content,
    )
}
