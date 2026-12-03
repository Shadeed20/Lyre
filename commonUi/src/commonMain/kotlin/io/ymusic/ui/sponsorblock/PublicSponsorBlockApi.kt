package io.ymusic.ui.sponsorblock

import io.ymusic.ui.lyrics.fetchArray
import kmphttp.HttpStatusException
import kmphttp.KmpHttpClient
import kmphttp.RequestBuilder
import kmphttp.toHttpUrl
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import okio.ByteString.Companion.encodeUtf8
import projectcommon.json.doubleOrNull
import projectcommon.json.objects
import projectcommon.json.stringOrNull
import kotlin.math.round

/**
 * sponsor.ajay.app, the public SponsorBlock database. It is asked for a few characters of the video id's
 * hash and answers with every video sharing them, so it never learns which one is playing.
 */
class PublicSponsorBlockApi(private val client: KmpHttpClient, private val userAgent: String) : SponsorBlockApi {

    override suspend fun getSkipSegments(videoId: String): GetSkipSegmentsResponse {
        val prefix = videoId.encodeUtf8().sha256().hex().take(HASH_PREFIX_LENGTH)
        val url = "https://sponsor.ajay.app/api/skipSegments".toHttpUrl().newBuilder()
            .addPathSegment(prefix)
            .addQueryParameter("categories", CATEGORIES.joinToString(",", "[", "]") { "\"$it\"" })
            .addQueryParameter("actionTypes", "[\"skip\"]")
            .build()
        val videos = try {
            client.fetchArray(RequestBuilder().url(url).header("User-Agent", userAgent).get().build())
        } catch (none: HttpStatusException) {
            // Its answer when no video under the prefix has a segment.
            if (none.code != 404) throw none
            JsonArray(emptyList())
        }
        val video = videos.filterIsInstance<JsonObject>().firstOrNull { it.stringOrNull("videoID") == videoId }
        return GetSkipSegmentsResponse(merged(video?.objects("segments").orEmpty().mapNotNull(::segment)))
    }

    private fun segment(json: JsonObject): SponsorBlockSegment? {
        val times = (json["segment"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull } ?: return null
        val (start, end) = times.takeIf { it.size == 2 && it[0] < it[1] } ?: return null
        return SponsorBlockSegment(
            startTime = toMillis(start),
            endTime = toMillis(end),
            category = json.stringOrNull("category") ?: return null,
            videoDuration = toMillis(json.doubleOrNull("videoDuration") ?: 0.0),
        )
    }

    /** Sorted, with overlapping spans joined: the player skips one span at a time. */
    private fun merged(segments: List<SponsorBlockSegment>): List<SponsorBlockSegment> {
        val out = mutableListOf<SponsorBlockSegment>()
        for (next in segments.sortedBy { it.startTime }) {
            val last = out.lastOrNull()
            if (last != null && next.startTime <= last.endTime) {
                out[out.lastIndex] = last.copy(endTime = maxOf(last.endTime, next.endTime))
            } else {
                out += next
            }
        }
        return out
    }

    /** Whole milliseconds: a smaller fraction prints in E notation, which the cache's decoder misreads. */
    private fun toMillis(seconds: Double): Double = round(seconds * 1_000) / 1_000

    private companion object {
        const val HASH_PREFIX_LENGTH = 4
        val CATEGORIES = listOf("sponsor", "selfpromo", "interaction", "music_offtopic")
    }
}
