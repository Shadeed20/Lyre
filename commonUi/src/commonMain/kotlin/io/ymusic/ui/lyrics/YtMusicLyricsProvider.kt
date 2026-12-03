package io.ymusic.ui.lyrics

import kmphttp.KmpHttpClient
import kmphttp.MediaTypeX.toMediaType
import kmphttp.Request
import kmphttp.RequestBodyX.toRequestBody
import kmphttp.RequestBuilder
import kmphttp.toHttpUrl
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import projectcommon.json.longOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.objects
import projectcommon.json.stringOrNull

/** YouTube Music's own lyrics of a video: line-timed from the Android client, plain from the web one. Signed out. */
class YtMusicLyricsProvider(private val client: KmpHttpClient) : LyricsProvider {

    override suspend fun find(query: LyricsQuery): Lyrics? {
        val page = lyricsPage(query.videoId ?: return null) ?: return null
        return timed(page) ?: plain(page)
    }

    private suspend fun lyricsPage(videoId: String): String? {
        val mask = "contents.singleColumnMusicWatchNextResultsRenderer.tabbedRenderer.watchNextTabbedResultsRenderer" +
            ".tabs.tabRenderer.endpoint.browseEndpoint.browseId"
        val next = client.fetchObject(web("next", mask, "videoId" to videoId))
        return next.strings("browseId").firstOrNull { it.startsWith(LYRICS_PAGE_PREFIX) }
    }

    private suspend fun timed(page: String): Lyrics? {
        val mask = "contents.elementRenderer.newElement.type.componentType.model.timedLyricsModel.lyricsData"
        val response = client.fetchObject(android("browse", mask, "browseId" to page))
        val data = response.first("lyricsData") as? JsonObject ?: return null
        val lines = data.objects("timedLyricsData").map { line ->
            val text = line.stringOrNull("lyricLine").orEmpty().asLyric()
            LyricLine(line.objectOrNull("cueRange")?.longOrNull("startTimeMilliseconds") ?: -1L, text)
        }
        if (lines.none { it.text.isNotBlank() }) return null
        val lyrics = Lyrics(lines, synced = true, LyricsSource.YouTubeMusic, credit(data.stringOrNull("sourceMessage")))
        // A page can list its lines without any times.
        return if (lines.any { it.startMs < 0 }) lyrics.withoutTimes() else lyrics
    }

    private suspend fun plain(page: String): Lyrics? {
        val shelf = client.fetchObject(web("browse", "contents.sectionListRenderer.contents.musicDescriptionShelfRenderer", "browseId" to page))
            .first("musicDescriptionShelfRenderer") as? JsonObject ?: return null
        val text = shelf.objectOrNull("description")?.runs() ?: return null
        val lines = Lrc.plain(text).takeIf { it.isNotEmpty() } ?: return null
        return Lyrics(lines, synced = false, LyricsSource.YouTubeMusic, credit(shelf.objectOrNull("footer")?.runs()))
    }

    private fun JsonObject.runs(): String? = objects("runs").joinToString("") { it.stringOrNull("text").orEmpty() }.ifBlank { null }

    /** "Source: Musixmatch" → "Musixmatch". */
    private fun credit(message: String?): String? = message?.substringAfter(": ")?.trim()?.ifEmpty { null }

    private fun web(endpoint: String, mask: String, argument: Pair<String, String>): Request =
        request(endpoint, "WEB_REMIX", "1.20261201.01.00", WEB_USER_AGENT, mask, argument)

    private fun android(endpoint: String, mask: String, argument: Pair<String, String>): Request =
        request(endpoint, "ANDROID_MUSIC", ANDROID_VERSION, ANDROID_USER_AGENT, mask, argument)

    private fun request(
        endpoint: String,
        clientName: String,
        clientVersion: String,
        userAgent: String,
        mask: String,
        argument: Pair<String, String>,
    ): Request {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", clientName)
                    put("clientVersion", clientVersion)
                    put("hl", "en")
                }
            }
            put(argument.first, argument.second)
        }
        return RequestBuilder()
            .url("https://music.youtube.com/youtubei/v1/$endpoint?prettyPrint=false".toHttpUrl())
            .header("User-Agent", userAgent)
            .header("Origin", "https://music.youtube.com")
            .header("X-Goog-FieldMask", mask)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
    }

    private fun JsonElement.first(key: String): JsonElement? = when (this) {
        is JsonObject -> this[key] ?: values.firstNotNullOfOrNull { it.first(key) }
        is JsonArray -> firstNotNullOfOrNull { it.first(key) }
        else -> null
    }

    private fun JsonElement.strings(key: String): List<String> = when (this) {
        is JsonObject -> listOfNotNull(stringOrNull(key)) + values.flatMap { it.strings(key) }
        is JsonArray -> flatMap { it.strings(key) }
        else -> emptyList()
    }

    private companion object {
        const val LYRICS_PAGE_PREFIX = "MPLYt"
        const val ANDROID_VERSION = "7.21.50"
        const val ANDROID_USER_AGENT = "com.google.android.apps.youtube.music/$ANDROID_VERSION (Linux; U; Android 13)"
        const val WEB_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
    }
}
