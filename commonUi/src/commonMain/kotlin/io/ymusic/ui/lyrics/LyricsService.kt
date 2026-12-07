package io.ymusic.ui.lyrics

import io.ymusic.player.PlayableItem
import kmpcommon.log.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import projectcommon.error.runSuspendCatching

/**
 * Finds a song's lyrics: the store first, then the file's own tags, then every online source at once. Synced
 * lyrics beat plain ones; among equals the earlier source wins, YouTube Music before LRCLIB (it matches by video).
 */
class LyricsService(
    private val online: List<LyricsProvider>,
    private val catalogue: LrcLibProvider,
    private val store: LyricsStore,
    /** The lyrics text embedded in a local file, or null. */
    private val embedded: (suspend (uri: String) -> String?)? = null,
    /** Translations and readings under the lines; null where the shell offers none. */
    val translator: LyricsTranslator? = null,
    logger: Logger? = null,
) {
    private val log = logger?.fork("lyrics")
    private val _changed = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Keys whose stored lyrics were replaced ([save]). */
    val changed: SharedFlow<String> = _changed.asSharedFlow()

    /** Null when no source has them; throws when none could be asked. */
    suspend fun load(query: LyricsQuery): Lyrics? {
        stored(query.key)?.let { return it }
        val tagged = query.fileUri?.let { fromFile(it) }
        if (tagged?.synced == true) return tagged
        val answers = coroutineScope {
            online.map { provider -> async { runSuspendCatching { provider.find(query) } } }.map { it.await() }
        }
        answers.forEach { answer ->
            answer.onFailure { log?.log(Logger.Level.WARN, "lyrics source failed", it) }
        }
        val found = answers.mapNotNull { it.getOrNull() }
        val best = found.firstOrNull { it.synced } ?: tagged ?: found.firstOrNull()
        if (best == null) {
            if (answers.isNotEmpty() && answers.all { it.isFailure }) answers.first().getOrThrow()
            return null
        }
        if (best !== tagged) keep(query.key, best)
        return best
    }

    suspend fun search(text: String): List<LyricsCandidate> = catalogue.search(text)

    /** Makes [lyrics] the song's own from now on. */
    suspend fun save(key: String, lyrics: Lyrics) {
        keep(key, lyrics)
        _changed.emit(key)
    }

    /** Keeps a timing correction without reloading what is on screen. */
    suspend fun saveOffset(key: String, lyrics: Lyrics) = keep(key, lyrics)

    private suspend fun stored(key: String): Lyrics? =
        runSuspendCatching { withContext(Dispatchers.IO) { store.read(key) } }
            .onFailure { log?.log(Logger.Level.WARN, "stored lyrics unreadable", it) }
            .getOrNull()

    private suspend fun keep(key: String, lyrics: Lyrics) {
        runSuspendCatching { withContext(Dispatchers.IO) { store.write(key, lyrics) } }
            .onFailure { log?.log(Logger.Level.WARN, "lyrics not stored", it) }
    }

    private suspend fun fromFile(uri: String): Lyrics? {
        val text = runSuspendCatching { embedded?.invoke(uri) }
            .onFailure { log?.log(Logger.Level.WARN, "embedded lyrics unreadable", it) }
            .getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        val timed = Lrc.parse(text)
        return Lyrics(timed ?: Lrc.plain(text), timed != null, LyricsSource.File)
    }
}

/** [durationMs] is the engine's own reading, for an item that does not declare one. */
internal fun PlayableItem.lyricsQuery(artist: String?, durationMs: Long?): LyricsQuery? {
    val length = durationMs?.takeIf { it > 0 } ?: this.durationMs
    return when (this) {
        is PlayableItem.YtMedia -> {
            if (live) return null
            LyricsQuery("yt:$videoId", displayTitle, artist ?: this.artist, durationMs = length, videoId = videoId)
        }
        is PlayableItem.LocalMedia ->
            LyricsQuery(
                key = videoId?.let { "yt:$it" } ?: "file:$uri",
                title = title ?: displayTitle.substringBeforeLast('.'),
                artist = this.artist,
                album = album,
                durationMs = length,
                videoId = videoId,
                fileUri = uri,
            )
    }
}
