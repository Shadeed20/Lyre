package io.ymusic.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.player.LoopMode
import io.ymusic.player.Player
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_forward10
import io.ymusic.ui.resources.cd_next
import io.ymusic.ui.resources.cd_pause
import io.ymusic.ui.resources.cd_play
import io.ymusic.ui.resources.cd_previous
import io.ymusic.ui.resources.cd_rewind10
import io.ymusic.ui.resources.cd_shuffle
import io.ymusic.ui.resources.lyrics
import io.ymusic.ui.resources.up_next
import org.jetbrains.compose.resources.stringResource

/** What portrait Now Playing shows below the player, and landscape beside it. */
internal enum class NowPlayingPanel { Queue, Lyrics }

/** The cover's colors fading into the surface. */
@Composable
internal fun Modifier.nowPlayingBackdrop(): Modifier {
    val scheme = MaterialTheme.colorScheme
    val top by animateColorAsState(scheme.primaryContainer, tween(BACKDROP_FADE_MS))
    val middle by animateColorAsState(lerp(scheme.primaryContainer, scheme.surface, 0.65f), tween(BACKDROP_FADE_MS))
    val bottom by animateColorAsState(scheme.surface, tween(BACKDROP_FADE_MS))
    return drawBehind { drawRect(Brush.verticalGradient(0f to top, 0.45f to middle, 1f to bottom)) }
}

private const val BACKDROP_FADE_MS = 700

/** "Up next" and "Lyrics"; tapping the open one closes it where it is [closable]. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PanelTabs(
    panel: NowPlayingPanel?,
    lyrics: Boolean,
    closable: Boolean = true,
    onSelect: (NowPlayingPanel?) -> Unit,
) {
    val entries = if (lyrics) NowPlayingPanel.entries else listOf(NowPlayingPanel.Queue)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.Space24, vertical = DesignSpacing.Space8),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        entries.forEachIndexed { index, entry ->
            val checked = entry == panel
            ToggleButton(
                checked = checked,
                onCheckedChange = { onSelect(if (checked && closable) null else entry) },
                modifier = Modifier.weight(1f),
                shapes = when {
                    entries.size == 1 -> ToggleButtonDefaults.shapes()
                    index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    else -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                },
            ) {
                Icon(
                    if (entry == NowPlayingPanel.Queue) Icons.AutoMirrored.Outlined.QueueMusic else Icons.Outlined.Lyrics,
                    null,
                    Modifier.size(20.dp),
                )
                Spacer(Modifier.width(DesignSpacing.Space8))
                Text(
                    stringResource(if (entry == NowPlayingPanel.Queue) Res.string.up_next else Res.string.lyrics),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * The player's own transport: shuffle · previous · play · next · repeat for [music], ±10s at the ends for a video.
 * Play is a pill at rest and a rounded square while playing.
 */
@Composable
internal fun ExpressiveTransport(player: Player, playing: Boolean, music: Boolean, small: Boolean = false) {
    val queue by player.queue.collectAsStateWithLifecycle()
    val height = if (small) 56.dp else 80.dp
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        MediaLtr {
            Row(
                Modifier.widthIn(max = 480.dp).fillMaxWidth()
                    .padding(horizontal = DesignSpacing.Space16, vertical = if (small) DesignSpacing.Space4 else DesignSpacing.Space16),
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (music) {
                    ToggleActionIcon(
                        Icons.Default.Shuffle,
                        stringResource(Res.string.cd_shuffle),
                        checked = queue.shuffle,
                        hitSize = 48.dp,
                        tint = if (queue.shuffle) DesignColors.Accent else DesignColors.InkSoft,
                        onCheckedChange = { player.setShuffle(it) },
                    )
                } else {
                    ActionIcon(Icons.Default.FastRewind, stringResource(Res.string.cd_rewind10), hitSize = 48.dp) {
                        player.seekTo((player.progress.value.positionMs - 10_000).coerceAtLeast(0))
                    }
                }
                SkipButton(Icons.Default.SkipPrevious, stringResource(Res.string.cd_previous), height, Modifier.weight(1f)) {
                    player.skipPrev()
                }
                PlayButton(playing, height, Modifier.weight(1.4f)) { player.togglePlay() }
                SkipButton(Icons.Default.SkipNext, stringResource(Res.string.cd_next), height, Modifier.weight(1f)) {
                    player.skipNext()
                }
                if (music) {
                    ActionIcon(
                        if (queue.loopMode == LoopMode.One) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        stringResource(queue.loopMode.label()),
                        hitSize = 48.dp,
                        tint = if (queue.loopMode != LoopMode.None) DesignColors.Accent else DesignColors.InkSoft,
                        onClick = { player.setLoopMode(queue.loopMode.cycled()) },
                    )
                } else {
                    ActionIcon(Icons.Default.FastForward, stringResource(Res.string.cd_forward10), hitSize = 48.dp) {
                        player.seekTo(player.progress.value.positionMs + 10_000)
                    }
                }
            }
        }
    }
}

@Composable
private fun SkipButton(icon: ImageVector, label: String, height: Dp, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier.height(height * 0.8f).clip(CircleShape).background(scheme.secondaryContainer)
            .clickable(role = Role.Button, onClick = onClick).a11yActionLabel(label),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(height * 0.4f), tint = scheme.onSecondaryContainer)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlayButton(playing: Boolean, height: Dp, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val corner by animateDpAsState(if (playing) height * 0.3f else height / 2, MaterialTheme.motionScheme.fastSpatialSpec())
    Box(
        modifier.height(height).clip(RoundedCornerShape(corner.coerceAtLeast(0.dp))).background(scheme.primary)
            .clickable(role = Role.Button, onClick = onClick)
            .a11yActionLabel(stringResource(if (playing) Res.string.cd_pause else Res.string.cd_play)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, Modifier.size(height * 0.5f), tint = scheme.onPrimary)
    }
}
