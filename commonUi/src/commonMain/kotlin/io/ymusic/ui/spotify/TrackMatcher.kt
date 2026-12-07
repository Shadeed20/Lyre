package io.ymusic.ui.spotify

import io.ymusic.dynamicengine.DynamicEngineManager
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.musicSearch
import kmpcommon.log.Logger
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs

/** How sure the matcher is that [TrackMatch.pick] is the Spotify song. */
enum class MatchConfidence { Good, Unsure, Missing }

/** A Spotify song, the YouTube Music results its search returned (best first), and the one picked. */
data class TrackMatch(
    val track: SpotifyTrack,
    val candidates: List<YtFeedItem>,
    val pick: YtFeedItem?,
    val confidence: MatchConfidence,
)

/**
 * Finds a Spotify song on YouTube Music: a search for "artists title" in YouTube Music's Songs (official
 * tracks), then, only when no song scores well, a search over everything, videos included. Each result is
 * scored on title, artists and length, and songs keep a small lead over videos, which are often covers,
 * lyric uploads or live cuts. A weak best score is offered as [MatchConfidence.Unsure] for the user to check,
 * never taken silently. The approach follows spotify_to_ytmusic (MIT), with a floor added.
 */
internal suspend fun DynamicEngineManager.matchTrack(track: SpotifyTrack, logger: Logger? = null): TrackMatch {
    val title = cleanTitle(track.title)
    val artists = splitArtists(track.artists)
    val query = (artists.take(2) + title).joinToString(" ")
    suspend fun ranked(params: String?, lead: Double) = musicSearch(query = query, params = params, logger = logger).sections
        .flatMap { it.items }
        .filter { it.kind == YtFeedItem.KIND_VIDEO }
        .map { it to score(track, title, artists, it, lead) }
    val songs = try {
        ranked(SongsFilter, SongLead)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger?.log(Logger.Level.WARN, "songs search failed, trying all results", e)
        emptyList()
    }
    var scored = songs.sortedByDescending { it.second }
    if ((scored.firstOrNull()?.second ?: 0.0) < GoodScore) {
        scored = (scored + ranked(null, 0.0)).sortedByDescending { it.second }
    }
    scored = scored.distinctBy { it.first.id }
    val best = scored.firstOrNull()
    val confidence = when {
        best == null -> MatchConfidence.Missing
        best.second >= GoodScore -> MatchConfidence.Good
        best.second >= UnsureScore -> MatchConfidence.Unsure
        else -> MatchConfidence.Missing
    }
    return TrackMatch(
        track = track,
        candidates = scored.take(MaxCandidates).map { it.first },
        pick = best?.first?.takeIf { confidence != MatchConfidence.Missing },
        confidence = confidence,
    )
}

private const val GoodScore = 0.72
private const val UnsureScore = 0.45
private const val MaxCandidates = 6

// YouTube Music's "Songs" search filter, as its web app sends it (and ytmusicapi uses).
private const val SongsFilter = "EgWKAQIIAWoMEA4QChADEAQQCRAF"

// What a result from Songs gains over a video with the same score.
private const val SongLead = 0.08

private const val TitleArtistWeight = 0.6

private fun score(track: SpotifyTrack, title: String, artists: List<String>, item: YtFeedItem, lead: Double): Double {
    val itemArtists = item.channelTitle ?: item.subtitleLine1.orEmpty()
    val titleScore = similarity(title, cleanVideoTitle(item.title, itemArtists))
    // The uploader counts in full; an artist named only in the title ("Artist - Song (Lyrics)" from a stranger's
    // channel) counts for less.
    val artistScore = artists.maxOfOrNull { artist ->
        maxOf(containment(artist, itemArtists), TitleArtistWeight * containment(artist, item.title))
    } ?: 0.0
    val itemMs = item.durationMs ?: clockMs(item.subtitleLine1) ?: clockMs(item.subtitleLine2)
    val trackMs = track.durationMs
    val total = if (trackMs != null && itemMs != null) {
        val seconds = abs(trackMs - itemMs) / 1000.0
        val lengthScore = (1.0 - (seconds - 3).coerceAtLeast(0.0) / 30).coerceIn(0.0, 1.0)
        0.45 * titleScore + 0.30 * artistScore + 0.25 * lengthScore
    } else {
        0.6 * titleScore + 0.4 * artistScore
    }
    // A karaoke or tribute take scores high on title and length; when the original is missing it would win.
    val itemText = listOfNotNull(item.title, item.channelTitle, item.subtitleLine1, item.subtitleLine2).joinToString(" ")
    val cover = CoverMarks.containsMatchIn(itemText) && !CoverMarks.containsMatchIn(track.title + " " + track.artists)
    val scored = (total + lead - if (cover) CoverPenalty else 0.0).coerceAtMost(1.0)
    // Without the artist, a same-named song by someone else can pass on title and length alone; a cover often
    // carries the artist's name ("Made famous by …", "… Tribute"). Never take either unasked. This also sends
    // the search on to videos, where the original may be.
    return if (cover || artistScore < ArtistFloor) scored.coerceAtMost(GoodScore - 0.01) else scored
}

private const val ArtistFloor = 0.5

private val CoverMarks = Regex(
    """\b(?:karaoke|originally performed|made famous|in the style of|tribute|cover|instrumental)\b|\(by\s""",
    RegexOption.IGNORE_CASE,
)
private const val CoverPenalty = 0.3

/** Drops what Spotify adds to a title but YouTube Music rarely has: "(feat. …)", "- Remastered 2011", "[From …]", "- From \"Film\" Soundtrack". */
internal fun cleanTitle(title: String): String = title
    .replace(Regex("""\s*[(\[](?:feat\.?|ft\.?|with|from)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), "")
    .replace(Regex("""\s+-\s+.*\b(?:remaster(?:ed)?|version|edit|mix|live|mono|stereo|soundtrack)\b.*$""", RegexOption.IGNORE_CASE), "")
    .replace(Regex("""\s+-\s+from\b.*$""", RegexOption.IGNORE_CASE), "")
    .trim()

/** A music video's title without "Artist - " in front and "(Official Video)"-like tails. */
private fun cleanVideoTitle(title: String, artists: String): String {
    var text = title
    val dash = text.indexOf(" - ")
    if (dash > 0 && containment(text.substring(0, dash), artists) > 0.5) text = text.substring(dash + 3)
    text = text.replace(
        Regex("""\s*[(\[|][^)\]|]*\b(?:official|video|audio|lyrics?|visuali[sz]er|mv|hd|4k)\b[^)\]|]*[)\]|]?""", RegexOption.IGNORE_CASE),
        "",
    )
    return cleanTitle(text)
}

internal fun splitArtists(artists: String): List<String> =
    artists.split(Regex(""",\s*|\s+&\s+""")).map { it.trim() }.filter { it.isNotEmpty() }

/** Letters and digits of any script, lowercased, single-spaced. */
private fun normalize(text: String): String =
    text.lowercase().map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }.joinToString(" ")

/** Dice coefficient over character pairs: 1 for the same text, 0 for nothing in common. */
internal fun similarity(a: String, b: String): Double {
    val x = normalize(a)
    val y = normalize(b)
    if (x.isEmpty() || y.isEmpty()) return 0.0
    if (x == y) return 1.0
    val pairsX = x.windowed(2).groupingBy { it }.eachCount()
    val pairsY = y.windowed(2).groupingBy { it }.eachCount()
    val shared = pairsX.entries.sumOf { (pair, count) -> minOf(count, pairsY[pair] ?: 0) }
    val all = pairsX.values.sum() + pairsY.values.sum()
    return if (all == 0) 0.0 else 2.0 * shared / all
}

/** How much of [part] appears in [whole]: 1 when it is all there as words, else its best pair overlap. */
private fun containment(part: String, whole: String): Double {
    val p = normalize(part)
    val w = normalize(whole)
    if (p.isEmpty() || w.isEmpty()) return 0.0
    if (" $w ".contains(" $p ")) return 1.0
    val words = w.split(' ')
    val size = p.split(' ').size
    return words.windowed(size, partialWindows = true).maxOfOrNull { similarity(p, it.joinToString(" ")) } ?: 0.0
}

/** A "3:34" or "1:02:03" in an engine subtitle line, as milliseconds. */
private fun clockMs(line: String?): Long? {
    val match = Regex("""(?<![\d:])(?:(\d{1,2}):)?(\d{1,2}):(\d{2})(?![\d:])""").findAll(line ?: return null).lastOrNull() ?: return null
    val hours = match.groupValues[1].toLongOrNull() ?: 0
    return ((hours * 60 + match.groupValues[2].toLong()) * 60 + match.groupValues[3].toLong()) * 1000
}
