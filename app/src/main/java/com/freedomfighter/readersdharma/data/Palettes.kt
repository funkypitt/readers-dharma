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
        // Classic Reader's inks & Plume colour palettes (accessible in Settings)
        CLASSIC_DARK,
        CLASSIC_LIGHT,
        Palette(ThemeMode.LAVANDE, 0xFF1F1A2E, 0xFFF4EFFF, 0xFFB8A4FF, 0xFF1F1A2E, 0xFF3B3352, 0xFF2B2540, 0xFF5A4F78, true),
        Palette(ThemeMode.SAUGE, 0xFFD9E0D4, 0xFF1E2A21, 0xFF4C7A5B, 0xFFFFFFFF, 0xFFF7F9F4, 0xFFB5C2B2, 0xFFB5C2B2, true),
        Palette(ThemeMode.NORDIQUE, 0xFF2E3440, 0xFFECEFF4, 0xFF88C0D0, 0xFF2E3440, 0xFF3B4252, 0xFF353B4A, 0xFF4C566A, true),
        Palette(ThemeMode.TERRACOTTA, 0xFFE6D9CC, 0xFF2B211B, 0xFFC25E38, 0xFFFFFFFF, 0xFFFCF7F1, 0xFFC8B6A5, 0xFFC8B6A5, true),
        Palette(ThemeMode.COQUETTE, 0xFFF3D9DC, 0xFF4A1F2B, 0xFFD2455E, 0xFFFFFFFF, 0xFFFFF7F5, 0xFFE7BFC6, 0xFFE7BFC6, true),
        Palette(ThemeMode.MILITANTE, 0xFFF2EEE4, 0xFF121212, 0xFFE8412E, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFD8D3C6, 0xFFD8D3C6, true),
        Palette(ThemeMode.TORRIDE, 0xFF1E0D13, 0xFFF8E9E6, 0xFFE02A50, 0xFFFFF4F2, 0xFF561A2C, 0xFF34121D, 0xFF7A2A42, true),
        Palette(ThemeMode.NATURE, 0xFF2B2A24, 0xFFF2EFE4, 0xFFD19A4E, 0xFF2B2A24, 0xFF3A4733, 0xFF2F3A2B, 0xFF566650, true),
    )

    fun of(mode: ThemeMode, systemDark: Boolean): Palette = when (mode) {
        ThemeMode.DOUCEUR_SYSTEM -> if (systemDark) DOUCEUR_DARK else DOUCEUR_LIGHT
        ThemeMode.SYSTEM -> if (systemDark) CLASSIC_DARK else CLASSIC_LIGHT
        else -> ALL.firstOrNull { it.mode == mode } ?: DOUCEUR_LIGHT
    }

    fun next(mode: ThemeMode): ThemeMode {
        val idx = ALL.indexOfFirst { it.mode == mode }
        return ALL[(idx + 1) % ALL.size].mode
    }

    fun parse(name: String?): ThemeMode = runCatching { ThemeMode.valueOf(name ?: "") }.getOrDefault(ThemeMode.DOUCEUR_SYSTEM)
}
