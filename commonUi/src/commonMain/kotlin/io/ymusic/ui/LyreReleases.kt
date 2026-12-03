package io.ymusic.ui

import io.ymusic.remoteconfig.AppUpdate
import io.ymusic.ui.lyrics.fetchObject
import kmpcommon.log.Logger
import kmpcommon.log.info
import kmphttp.HttpStatusException
import kmphttp.KmpHttpClient
import kmphttp.RequestBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okio.IOException
import kotlin.concurrent.Volatile

/**
 * The newest Lyre release for the CPU [abi], from the `update-<abi>.json` that
 * `tools/lyre/publish-release.sh` attaches to each GitHub release. `releases/latest` is always the newest
 * published one, so a draft or a prerelease is never offered.
 */
class LyreReleases(
    private val client: KmpHttpClient,
    private val abi: String,
    private val scope: CoroutineScope,
    private val log: Logger,
    private val now: () -> Long,
) {
    private val _latest = MutableStateFlow<AppUpdate?>(null)
    val latest: StateFlow<AppUpdate?> = _latest.asStateFlow()

    private val mutex = Mutex()

    @Volatile
    private var checkedAt = 0L

    private val fresh: Boolean get() = now() - checkedAt < CHECK_INTERVAL_MS

    /** Checks in the background unless the last answer is recent; with no answer, [latest] stays as it was. */
    fun check() {
        if (fresh) return
        scope.launch {
            mutex.withLock { if (!fresh) fetch() }
        }
    }

    /** Asks now. False when no answer came. */
    suspend fun checkNow(): Boolean = mutex.withLock { fetch() }

    private suspend fun fetch(): Boolean = try {
        _latest.value = read()
        checkedAt = now()
        true
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (offline: IOException) {
        log.info("checking for a Lyre release: ${offline.message}")
        false
    } catch (error: Exception) {
        log.log(Logger.Level.WARN, "checking for a Lyre release failed", error)
        false
    }

    /** Null when nothing is published for this CPU. */
    private suspend fun read(): AppUpdate? {
        val request = RequestBuilder().url("$LYRE_REPOSITORY/releases/latest/download/update-$abi.json")
            .header("Cache-Control", "no-store").get().build()
        return try {
            AppUpdate.from(client.fetchObject(request))
        } catch (none: HttpStatusException) {
            if (none.code == 404) null else throw none
        }
    }

    private companion object {
        const val CHECK_INTERVAL_MS = 3 * 60 * 60 * 1000L
    }
}
