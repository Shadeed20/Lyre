package io.ymusic.ui.spotify

import kmpcommon.io.readUtf8String
import kmpcommon.log.Logger
import kmphttp.HttpStatusException
import kmphttp.KmpHttpClient
import kmphttp.RequestBuilder
import kmphttp.asyncSource
import kmphttp.toHttpUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okio.use

/** One song of a Spotify list: its title, its artists as Spotify writes them ("A, B"), and its length. */
data class SpotifyTrack(val title: String, val artists: String, val durationMs: Long?)

/** A public Spotify playlist or album, as far as Spotify's embed page lists it. */
data class SpotifyList(val name: String, val tracks: List<SpotifyTrack>) {
    /** The embed page stops at [EmbedLimit] songs: a list this long may have more that Lyre cannot see. */
    val maybeCut: Boolean get() = tracks.size >= EmbedLimit
}

/** Why a link could not be read; the import screen turns each into its own message. */
class SpotifyReadException(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause) {
    enum class Reason {
        /** The text is no Spotify playlist or album link. */
        NotALink,

        /** Spotify shared no songs: a private, deleted or empty list. */
        NothingShared,
    }
}

/**
 * Reads public Spotify playlists and albums from Spotify's embed page (the player other sites embed), which
 * needs no account or key and lists up to [EmbedLimit] songs. Spotify can change that page at any time: the
 * import then fails with [SpotifyReadException.Reason.NothingShared] and the rest of the app is untouched.
 */
class SpotifyReader(private val client: KmpHttpClient, logger: Logger? = null) {
    private val log = logger?.fork("spotify")

    suspend fun read(link: String): SpotifyList {
        val ref = parseSpotifyLink(link)
            ?: shortLink(link)?.let { resolve(it) }
            ?: throw SpotifyReadException(SpotifyReadException.Reason.NotALink)
        val (status, page) = fetch("https://open.spotify.com/embed/${ref.kind}/${ref.id}")
        if (status == 404 || status == 400) throw SpotifyReadException(SpotifyReadException.Reason.NothingShared)
        if (status !in 200..299) throw HttpStatusException(status)
        val list = runCatching { parseEmbedPage(page) }
            .onFailure { log?.log(Logger.Level.WARN, "embed page not understood", it) }
            .getOrNull()
        if (list == null || list.tracks.isEmpty()) throw SpotifyReadException(SpotifyReadException.Reason.NothingShared)
        return list
    }

    /** A spotify.link share link: follow it, then find the list it leads to in the address or the page. */
    private suspend fun resolve(url: String): SpotifyRef? {
        val request = RequestBuilder().url(url.toHttpUrl()).header("User-Agent", UserAgent).build()
        return withContext(Dispatchers.IO) {
            client.execute(request).use { response ->
                parseSpotifyLink(response.request.url.toString())
                    ?: if (response.isSuccessful) parseSpotifyLink(response.body.asyncSource().readUtf8String()) else null
            }
        }
    }

    private suspend fun fetch(url: String): Pair<Int, String> {
        val request = RequestBuilder().url(url.toHttpUrl()).header("User-Agent", UserAgent).build()
        return withContext(Dispatchers.IO) {
            client.execute(request).use { response ->
                response.code to if (response.isSuccessful) response.body.asyncSource().readUtf8String() else ""
            }
        }
    }
}

/** The most songs Spotify's embed page lists. */
const val EmbedLimit = 100

private const val UserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"

internal data class SpotifyRef(val kind: String, val id: String)

private val LinkPattern = Regex("""open\.spotify\.com/(?:[a-z]{2}(?:-[a-z]{2,4})?/|intl-[a-z-]+/)?(?:embed/)?(playlist|album)/([A-Za-z0-9]{22})""")
private val UriPattern = Regex("""spotify:(playlist|album):([A-Za-z0-9]{22})""")
private val ShortLinkPattern = Regex("""https?://(?:spotify\.link|spoti\.fi)/[A-Za-z0-9_-]+""")

/** The playlist or album a pasted text names: an open.spotify.com link (any language prefix) or a spotify: URI. */
internal fun parseSpotifyLink(text: String): SpotifyRef? {
    val match = LinkPattern.find(text) ?: UriPattern.find(text) ?: return null
    return SpotifyRef(match.groupValues[1], match.groupValues[2])
}

private fun shortLink(text: String): String? = ShortLinkPattern.find(text)?.value

/** The list inside the embed page's `__NEXT_DATA__` script: `props.pageProps.state.data.entity`. */
internal fun parseEmbedPage(html: String): SpotifyList? {
    val start = html.indexOf(NextDataTag).takeIf { it >= 0 }?.let { html.indexOf('>', it) + 1 } ?: return null
    val end = html.indexOf("</script>", start).takeIf { it > start } ?: return null
    val entity = Json.parseToJsonElement(html.substring(start, end))
        .at("props", "pageProps", "state", "data", "entity") as? JsonObject ?: return null
    val name = entity["name"].text() ?: entity["title"].text() ?: return null
    val tracks = (entity["trackList"] as? JsonArray).orEmpty().mapNotNull { element ->
        val track = element as? JsonObject ?: return@mapNotNull null
        val type = track["entityType"].text()
        if (type != null && type != "track") return@mapNotNull null
        val title = track["title"].text()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        SpotifyTrack(
            title = title,
            artists = track["subtitle"].text().orEmpty(),
            durationMs = (track["duration"] as? JsonPrimitive)?.longOrNull?.takeIf { it > 0 },
        )
    }
    return SpotifyList(name, tracks)
}

private const val NextDataTag = "<script id=\"__NEXT_DATA__\""

private fun JsonElement.at(vararg path: String): JsonElement? =
    path.fold(this as JsonElement?) { node, key -> (node as? JsonObject)?.get(key) }

private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
