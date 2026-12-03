package io.ymusic.ui.lyrics

/** One line; [startMs] is meaningful only in [Lyrics.synced] lyrics. A blank [text] is an instrumental break. */
data class LyricLine(val startMs: Long, val text: String)

enum class LyricsSource(val label: String) {
    YouTubeMusic("YouTube Music"),
    LrcLib("LRCLIB"),
    File("ID3"),
}

data class Lyrics(
    val lines: List<LyricLine>,
    val synced: Boolean,
    val source: LyricsSource,
    /** The licensor the source credits, when it names one. */
    val credit: String? = null,
    /** Added to the playhead before a line is looked up: positive shows lines earlier. */
    val offsetMs: Long = 0L,
) {
    fun withoutTimes(): Lyrics = copy(lines = lines.filter { it.text.isNotBlank() }, synced = false, offsetMs = 0L)

    /** The line playing at [positionMs]; -1 before the first. */
    fun lineAt(positionMs: Long): Int {
        val at = positionMs + offsetMs
        var low = 0
        var high = lines.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (lines[mid].startMs <= at) low = mid + 1 else high = mid
        }
        return low - 1
    }
}

/** What to look lyrics up by. [key] names the song in the store. */
data class LyricsQuery(
    val key: String,
    val title: String,
    val artist: String?,
    val album: String? = null,
    val durationMs: Long? = null,
    val videoId: String? = null,
    val fileUri: String? = null,
)

/** A search hit to pick by hand. */
data class LyricsCandidate(
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long?,
    val lyrics: Lyrics,
)

/** Null when the source does not know the song; throws when it could not be asked. */
fun interface LyricsProvider {
    suspend fun find(query: LyricsQuery): Lyrics?
}
