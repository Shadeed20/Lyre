package io.ymusic.ui.lyrics

/** LRC (`[mm:ss.xx]line`) and plain lyric text. */
internal object Lrc {
    private val STAMP = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val WORD_STAMP = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")
    private val TAG = Regex("""^\[[a-zA-Z#]+:.*]$""")
    private val OFFSET = Regex("""^\[offset:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)

    /** Lines in time order, or null when [text] carries no time stamps. */
    fun parse(text: String): List<LyricLine>? {
        var offset = 0L
        val lines = mutableListOf<LyricLine>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            OFFSET.matchEntire(line)?.let { offset = it.groupValues[1].toLong() }
            val starts = mutableListOf<Long>()
            var at = 0
            while (true) {
                val stamp = STAMP.matchAt(line, at) ?: break
                starts += stamp.toMillis()
                at = stamp.range.last + 1
            }
            if (starts.isEmpty()) continue
            val words = line.substring(at).replace(WORD_STAMP, "").trim().asLyric()
            starts.mapTo(lines) { LyricLine((it - offset).coerceAtLeast(0L), words) }
        }
        return lines.sortedBy { it.startMs }.takeIf { it.any { line -> line.text.isNotBlank() } }
    }

    fun plain(text: String): List<LyricLine> =
        text.lines().map { it.trim() }.filterNot { TAG.matches(it) }.dropWhile { it.isEmpty() }.dropLastWhile { it.isEmpty() }
            .map { LyricLine(0L, it) }

    fun format(lines: List<LyricLine>): String = lines.joinToString("\n") { line ->
        val minutes = (line.startMs / 60_000).toString().padStart(2, '0')
        val seconds = (line.startMs / 1_000 % 60).toString().padStart(2, '0')
        val millis = (line.startMs % 1_000).toString().padStart(3, '0')
        "[$minutes:$seconds.$millis]${line.text}"
    }

    private fun MatchResult.toMillis(): Long {
        val fraction = groupValues[3].takeIf { it.isNotEmpty() }?.padEnd(3, '0')?.toLong() ?: 0L
        return groupValues[1].toLong() * 60_000 + groupValues[2].toLong() * 1_000 + fraction
    }
}

private val BREAK_MARKS = setOf("♪", "♫", "♪♪", "🎵", "🎶", "...", "…")

/** Sources mark an instrumental break with a note; here it is a blank line. */
internal fun String.asLyric(): String = if (trim() in BREAK_MARKS) "" else trim()
