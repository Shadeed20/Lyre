package io.ymusic.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.dynamicengine.yt.YtVideoDetails
import io.ymusic.dynamicengine.yt.extractVideoDetails
import io.ymusic.dynamicengine.yt.rateVideo
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.video_details_like
import io.ymusic.ui.resources.video_details_sign_in_to_rate
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/**
 * Ratings made in this process, over each video's served state, so the player's heart and the details dialog
 * show the same thing. Keyed by video id; values are [YtVideoDetails.LIKE] / `DISLIKE` / `INDIFFERENT`.
 */
internal object LikedVideos {
    val ratings = mutableStateMapOf<String, String>()
}

/**
 * A heart that likes [videoId] on the signed-in YouTube account, which also adds a song to YouTube Music's
 * Liked Music. Signed out, a tap explains that liking needs sign-in. The rate tokens come from the watch page,
 * loaded once per video while the heart is shown.
 */
@Composable
internal fun LikeAction(
    graph: AppGraph,
    videoId: String?,
    tint: Color = DesignColors.InkMuted,
    iconSize: Dp = 24.dp,
    hitSize: Dp = 40.dp,
) {
    if (videoId == null) return
    val signedIn by graph.account.signedIn.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val signInText = stringResource(Res.string.video_details_sign_in_to_rate)
    val log = remember(videoId) { graph.logger?.fork("Like", mapOf("videoId" to videoId)) }
    var details by remember(videoId, signedIn) { mutableStateOf<YtVideoDetails?>(null) }
    LaunchedEffect(videoId, signedIn) {
        if (!signedIn) return@LaunchedEffect
        try {
            details = graph.engines.extractVideoDetails(videoId, log)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            log?.log(Logger.Level.WARN, "like state failed", error)
        }
    }
    val status = LikedVideos.ratings[videoId] ?: details?.likeStatus ?: YtVideoDetails.INDIFFERENT
    val liked = status == YtVideoDetails.LIKE
    ActionIcon(
        if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
        stringResource(Res.string.video_details_like),
        modifier = Modifier.semantics { selected = liked },
        iconSize = iconSize,
        hitSize = hitSize,
        tint = if (liked) DesignColors.Accent else tint,
        onClick = onClick@{
            if (!signedIn) return@onClick snackbar(signInText)
            val loaded = details ?: return@onClick
            val target = if (liked) YtVideoDetails.INDIFFERENT else YtVideoDetails.LIKE
            // No token while signed in means the session lapsed: the same advice applies.
            val token = loaded.rateTokens[target] ?: return@onClick snackbar(signInText)
            LikedVideos.ratings[videoId] = target
            scope.launch {
                try {
                    graph.engines.rateVideo(videoId, target, token, log)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    log?.log(Logger.Level.WARN, "like failed", error)
                    if (LikedVideos.ratings[videoId] == target) LikedVideos.ratings[videoId] = status
                    snackbar(errorText(error.errorCode() ?: "E20192").load())
                }
            }
        },
    )
}
