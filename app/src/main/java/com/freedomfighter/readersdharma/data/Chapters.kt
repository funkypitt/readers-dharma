package com.freedomfighter.readersdharma.data

data class Chapter(val startMs: Long, val title: String)

object Chapters {
    private const val MIN = 2
    private val HEAD = Regex("""^[\s\-–—*•>\[(]*(\d{1,2}:)?(\d{1,2}):(\d{2})[\s\-–—:•|)\]]*(.*)$""")
    private val TAIL = Regex("""^(.*?)[\s\-–—:•|(\[]+(\d{1,2}:)?(\d{1,2}):(\d{2})[\s)\]]*$""")

    fun parse(description: String, durationMs: Long = 0): List<Chapter> {
        val found = ArrayList<Chapter>()
        description.lines().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEach
            val head = HEAD.matchEntire(line)
            val match = if (head != null && head.groupValues[4].isNotBlank()) head else TAIL.matchEntire(line)
            if (match == null) return@forEach
            val (title, h, m, sec) =
                if (match === head) listOf(match.groupValues[4], match.groupValues[1], match.groupValues[2], match.groupValues[3])
                else listOf(match.groupValues[1], match.groupValues[2], match.groupValues[3], match.groupValues[4])
            val hours = h.trimEnd(':').toIntOrNull() ?: 0
            val minutes = m.toIntOrNull() ?: return@forEach
            val seconds = sec.toIntOrNull() ?: return@forEach
            if (seconds > 59 || (hours > 0 && minutes > 59)) return@forEach
            val clean = title.trim().trim('-', '–', '—', ':', '•', '|', '.', ' ')
            if (clean.isEmpty()) return@forEach
            found.add(Chapter((hours * 3600L + minutes * 60L + seconds) * 1000L, clean))
        }
        if (found.size < MIN) return emptyList()
        if (found.zipWithNext().any { (a, b) -> b.startMs <= a.startMs }) return emptyList()
        if (durationMs > 0 && found.last().startMs >= durationMs) return emptyList()
        return found
    }

    private val TIME = Regex("""(?<![\d:.])(?:(\d{1,2}):)?(\d{1,2}):(\d{2})(?![\d:])""")

    fun times(text: String, durationMs: Long = 0): List<Pair<IntRange, Long>> =
        TIME.findAll(text).mapNotNull { m ->
            val hours = m.groupValues[1].toIntOrNull() ?: 0
            val minutes = m.groupValues[2].toInt()
            val seconds = m.groupValues[3].toInt()
            if (seconds > 59 || (m.groupValues[1].isNotEmpty() && minutes > 59)) return@mapNotNull null
            val ms = (hours * 3600L + minutes * 60L + seconds) * 1000L
            if (durationMs > 0 && ms >= durationMs) null else m.range to ms
        }.toList()

    fun at(chapters: List<Chapter>, positionMs: Long): Chapter? =
        chapters.lastOrNull { it.startMs <= positionMs }

    fun next(chapters: List<Chapter>, positionMs: Long): Chapter? =
        chapters.firstOrNull { it.startMs > positionMs }
}
