package io.ymusic.ui.lyrics

import kmphttp.KmpHttpClient
import kmphttp.RequestBuilder
import kmphttp.toHttpUrl
import kotlinx.serialization.json.JsonObject
import projectcommon.json.boolOrNull
import projectcommon.json.doubleOrNull
import projectcommon.json.stringOrNull
import kotlin.math.abs

/** lrclib.net: a free, crowd-sourced database of synced lyrics. No key, no account. */
class LrcLibProvider(private val client: KmpHttpClient, private val userAgent: String) : LyricsProvider {

    override suspend fun find(query: LyricsQuery): Lyrics? {
        for (song in SongTitle.candidates(query.title, query.artist)) {
            val best = search(song.title, song.artist)
                .map { it to score(it, song, query.durationMs) }
                .filter { (_, score) -> score >= MIN_SCORE }
                .maxByOrNull { (_, score) -> score }
                ?.first
            if (best != null) return best.lyrics.timedFor(best.durationMs, query.durationMs)
        }
        return null
    }

    /** Songs matching free text, as the database ranks them. */
    suspend fun search(text: String): List<LyricsCandidate> = request { addQueryParameter("q", text) }

    private suspend fun search(title: String, artist: String?): List<LyricsCandidate> = request {
        addQueryParameter("track_name", title)
        artist?.let { addQueryParameter("artist_name", it) }
    }

    private suspend fun request(parameters: kmphttp.HttpUrlBuilder.() -> Unit): List<LyricsCandidate> {
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder().apply(parameters).build()
        return client.fetchArray(RequestBuilder().url(url).header("User-Agent", userAgent).get().build())
            .filterIsInstance<JsonObject>().mapNotNull(::candidate)
    }

    private fun candidate(json: JsonObject): LyricsCandidate? {
        if (json.boolOrNull("instrumental") == true) return null
        val synced = json.stringOrNull("syncedLyrics")?.let(Lrc::parse)
        val lines = synced ?: json.stringOrNull("plainLyrics")?.let(Lrc::plain)?.takeIf { it.isNotEmpty() } ?: return null
        return LyricsCandidate(
            title = json.stringOrNull("trackName") ?: return null,
            artist = json.stringOrNull("artistName").orEmpty(),
            album = json.stringOrNull("albumName"),
            durationMs = json.doubleOrNull("duration")?.let { (it * 1000).toLong() },
            lyrics = Lyrics(lines, synced != null, LyricsSource.LrcLib),
        )
    }

    private fun score(candidate: LyricsCandidate, song: SongName, durationMs: Long?): Float {
        val title = SongTitle.overlap(candidate.title, song.title)
        if (title < MIN_TITLE_OVERLAP) return 0f
        val artist = song.artist?.let { SongTitle.overlap(candidate.artist, it) }
        // Without an artist to compare, only a matching length tells two songs of one title apart.
        val off = if (durationMs != null && candidate.durationMs != null) abs(candidate.durationMs - durationMs) else null
        if (artist == null && (off == null || off > SAME_RECORDING_MS)) return 0f
        if (artist != null && artist < MIN_ARTIST_OVERLAP) return 0f
        val length = when {
            off == null -> 0.4f
            off <= SAME_RECORDING_MS -> 1f
            off <= SAME_SONG_MS -> 0.4f
            else -> 0f
        }
        val extraWords = (SongTitle.words(candidate.title) - SongTitle.words(song.title)).size
        return title + (artist ?: 0.5f) + length + (if (candidate.lyrics.synced) 0.5f else 0f) - 0.15f * extraWords
    }

    /** Times from a recording of another length would drift, so only its words are kept. */
    private fun Lyrics.timedFor(theirMs: Long?, oursMs: Long?): Lyrics {
        val drifts = synced && theirMs != null && oursMs != null && abs(theirMs - oursMs) > MAX_TIMED_DRIFT_MS
        return if (drifts) withoutTimes() else this
    }

    private companion object {
        const val MIN_SCORE = 1.2f
        const val MIN_TITLE_OVERLAP = 0.6f
        const val MIN_ARTIST_OVERLAP = 0.5f
        const val SAME_RECORDING_MS = 3_000L
        const val SAME_SONG_MS = 15_000L
        const val MAX_TIMED_DRIFT_MS = 12_000L
    }
}
