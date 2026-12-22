package com.freedomfighter.readersdharma.data

data class Palette(
    val mode: ThemeMode,
    val bg: Long,
    val fg: Long,
    val accent: Long,
    val onAccent: Long,
    val tile: Long = bg,
    val tile2: Long = bg,
    val press: Long = bg,
    val tiles: Boolean = false,
    val polished: Boolean = false,
    val dim: Long? = null,
    val line: Long? = null,
)

object Palettes {
    /** Default gentle parchment & espresso palette inspired by "Les méditations" (enpleineconscience.ch). */
    val DOUCEUR_LIGHT = Palette(
        mode = ThemeMode.DOUCEUR_LIGHT,
        bg = 0xFFFAF7F4,
        fg = 0xFF3A261E,
        accent = 0xFF5C1010,
        onAccent = 0xFFFFFFFF,
        tile = 0xFFF1EDEA,
        tile2 = 0xFFE7DDD3,
        press = 0xFFE2D7CD,
        tiles = true,
        polished = true,
        dim = 0xFF7A635A,
        line = 0xFFE2D7CD,
    )

    val DOUCEUR_DARK = Palette(
        mode = ThemeMode.DOUCEUR_DARK,
        bg = 0xFF1A1412,
        fg = 0xFFF4EDE8,
        accent = 0xFFC95B58,
        onAccent = 0xFFFFFFFF,
        tile = 0xFF251D1A,
        tile2 = 0xFF332824,
        press = 0xFF3A2F2B,
        tiles = true,
        polished = true,
        dim = 0xFFB5A49B,
        line = 0xFF3A2F2B,
    )

    val CLASSIC_DARK = Palette(ThemeMode.DARK, 0xFF000000, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF000000)
    val CLASSIC_LIGHT = Palette(ThemeMode.LIGHT, 0xFFFFFFFF, 0xFF000000, 0xFF000000, 0xFFFFFFFF)

    val ALL = listOf(
        DOUCEUR_LIGHT,
        DOUCEUR_DARK,
        Palette(
            mode = ThemeMode.BODHI_LIGHT,
            bg = 0xFFF5EFE4,
            fg = 0xFF201C17,
            accent = 0xFFB55A2A,
            onAccent = 0xFFFFFDF9,
            tile = 0xFFFFFCF6,
            tile2 = 0xFFEAE1D2,
            press = 0xFFE0D5C3,
            tiles = true,
            polished = true,
            dim = 0xFF6E6254,
            line = 0xFFE4DAC8,
        ),
        Palette(
            mode = ThemeMode.BODHI_NIGHT,
            bg = 0xFF13161A,
            fg = 0xFFEDE7DC,
            accent = 0xFFD69A4E,
            onAccent = 0xFF16130E,
            tile = 0xFF1C2026,
            tile2 = 0xFF262C34,
            press = 0xFF303842,
            tiles = true,
            polished = true,
            dim = 0xFFA59E92,
            line = 0xFF2C323B,
        ),
        CLASSIC_DARK,
        CLASSIC_LIGHT,
    )

    fun of(mode: ThemeMode, systemDark: Boolean): Palette = when (mode) {
        ThemeMode.DOUCEUR_SYSTEM -> if (systemDark) DOUCEUR_DARK else DOUCEUR_LIGHT
        else -> ALL.firstOrNull { it.mode == mode } ?: DOUCEUR_LIGHT
    }

    fun next(mode: ThemeMode): ThemeMode {
        val idx = ALL.indexOfFirst { it.mode == mode }
        return ALL[(idx + 1) % ALL.size].mode
    }

    fun parse(name: String?): ThemeMode = runCatching { ThemeMode.valueOf(name ?: "") }.getOrDefault(ThemeMode.DOUCEUR_SYSTEM)
}
