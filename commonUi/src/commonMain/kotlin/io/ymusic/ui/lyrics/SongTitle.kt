package io.ymusic.ui.lyrics

/** A song as a lyrics database names it. */
internal data class SongName(val title: String, val artist: String?)

/** Turns what YouTube calls a video into the song names worth asking a lyrics database for, best first. */
internal object SongTitle {
    private val BRACKETED = Regex("""\s*[(\[【「『\{][^()\[\]【】「」『』\{\}]*[)\]】」』\}]""")
    private val NOISE = Regex(
        """\b(official|video|audio|lyrics?|lyrical|visuali[sz]er|m/?v|hd|hq|uhd|4k|8k|1080p|720p|explicit|clean|full song|""" +
            """with lyrics|color coded|remaster(ed)?( \d{4})?|\d{4} remaster(ed)?|premiere|out now|teaser|trailer|live performance|""" +
            """sub(titles?|titled)?|eng sub|karaoke|audio song|video song|title track|coke studio)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val FEATURING = Regex("""\s*[(\[]?\s*\b(feat\.?|ft\.?|featuring)\s+[^()\[\]|]*[)\]]?""", RegexOption.IGNORE_CASE)
    private val DASH = Regex("""\s+[-–—―]\s+|\s*[–—―]\s*""")
    private val SPACES = Regex("""\s+""")
    private val CHANNEL_SUFFIX = Regex("""\s*(-\s*topic|vevo|official( channel| artist channel)?|music|records|tv)\s*$""", RegexOption.IGNORE_CASE)
    private val CAMEL = Regex("""(?<=[a-z])(?=[A-Z])""")

    fun candidates(title: String, artist: String?): List<SongName> {
        val topic = artist?.contains(Regex("""-\s*topic\s*$""", RegexOption.IGNORE_CASE)) == true
        val channel = artist?.let(::channelName)
        val clean = clean(title)
        val parts = DASH.split(clean).map { it.trim() }.filter { it.isNotEmpty() }
        return buildList {
            if (topic || parts.size < 2) add(SongName(clean, channel))
            if (!topic && parts.size >= 2) {
                val rest = parts.drop(1).joinToString(" - ")
                if (channel != null && sameName(parts.last(), channel)) {
                    add(SongName(parts.first(), channel))
                    add(SongName(rest, parts.first()))
                } else {
                    add(SongName(rest, parts.first()))
                    if (channel != null && !sameName(parts.first(), channel)) add(SongName(clean, channel))
                    add(SongName(parts.first(), parts.last()))
                }
            }
            // "Title | Artist | Lyrics": what follows a bar may name the artist.
            if (!topic) {
                val credits = segments(title).drop(1).filterNot { NOISE.containsMatchIn(it) }.take(1)
                credits.forEach { credit -> parts.ifEmpty { listOf(clean) }.asReversed().take(2).forEach { add(SongName(it, credit)) } }
            }
            add(SongName(clean, null))
        }.filter { it.title.isNotBlank() }.distinct()
    }

    fun channelName(channel: String): String {
        val vevo = channel.endsWith("VEVO")
        val stripped = channel.substringBefore(" · ").replace(CHANNEL_SUFFIX, "").trim()
        val spaced = if (vevo) stripped.replace(CAMEL, " ") else stripped
        return spaced.ifBlank { channel }
    }

    /** [title] without the upload's own notes ("(Official Video)", "| Lyrics", "ft. …"). */
    fun clean(title: String): String {
        val main = segments(title).firstOrNull().orEmpty()
        val tidy = main.replace(Regex("""["“”]"""), "").replace(SPACES, " ").trim(' ', '-', '–', '|', ',')
        return tidy.ifBlank { title.trim() }
    }

    private fun segments(title: String): List<String> {
        val withoutBrackets = BRACKETED.replace(title) { if (NOISE.containsMatchIn(it.value)) "" else it.value }
        return withoutBrackets.replace(FEATURING, "").split('|', '｜', '•').map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** Words for a comparison that ignores case, punctuation and "the". */
    fun words(text: String): Set<String> =
        text.lowercase().map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("")
            .split(' ').filterTo(mutableSetOf()) { it.isNotEmpty() && it != "the" && it != "and" }

    /** Shared words over all words of the shorter name: 1 when one contains the other. */
    fun overlap(a: String, b: String): Float {
        val left = words(a)
        val right = words(b)
        val smaller = minOf(left.size, right.size)
        if (smaller == 0) return if (a.trim().equals(b.trim(), ignoreCase = true)) 1f else 0f
        return left.count { it in right }.toFloat() / smaller
    }

    private fun sameName(a: String, b: String): Boolean = overlap(a, b) >= 0.99f
}
