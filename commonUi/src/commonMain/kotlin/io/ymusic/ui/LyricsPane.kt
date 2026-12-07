package io.ymusic.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.player.PlayableItem
import io.ymusic.player.Player
import io.ymusic.player.isEnded
import io.ymusic.player.isPlaying
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.lyrics.Lyrics
import io.ymusic.ui.lyrics.LyricsCandidate
import io.ymusic.ui.lyrics.LyricsExtras
import io.ymusic.ui.lyrics.LyricsQuery
import io.ymusic.ui.lyrics.LyricsService
import io.ymusic.ui.lyrics.SongTitle
import io.ymusic.ui.lyrics.hasNonLatinLetters
import io.ymusic.ui.lyrics.lyricsQuery
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_scroll_to_now_playing
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.lyre_lyrics_translate
import io.ymusic.ui.resources.lyrics_not_found
import io.ymusic.ui.resources.lyrics_not_synced
import io.ymusic.ui.resources.lyrics_source
import io.ymusic.ui.resources.lyrics_timing
import io.ymusic.ui.resources.menu_search_lyrics
import io.ymusic.ui.resources.retry
import io.ymusic.ui.resources.search_no_results
import io.ymusic.ui.resources.sound_ok
import io.ymusic.ui.resources.sound_reset
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode
import projectcommon.error.runSuspendCatching
import kotlin.math.abs
import kotlin.time.TimeSource

/** What the lyrics view has for the current song. */
internal sealed interface LyricsUi {
    data object Loading : LyricsUi

    /** Nothing lyrics could belong to: no song, or a live stream. */
    data object Unavailable : LyricsUi

    data class NotFound(val query: LyricsQuery) : LyricsUi

    data class Failed(val query: LyricsQuery, val code: String, val retry: () -> Unit) : LyricsUi

    data class Found(val query: LyricsQuery, val lyrics: Lyrics) : LyricsUi
}

/** The current song's lyrics; loads only while composed. */
@Composable
internal fun rememberLyrics(service: LyricsService, player: Player): State<LyricsUi> {
    val queue by player.queue.collectAsStateWithLifecycle()
    val item = queue.currentItem
    var attempt by remember { mutableIntStateOf(0) }
    return produceState<LyricsUi>(LyricsUi.Loading, service, player, item, attempt) {
        value = LyricsUi.Loading
        val query = item?.let { queryFor(player, it) }
        if (query == null) {
            value = LyricsUi.Unavailable
            return@produceState
        }
        suspend fun load(): LyricsUi = runSuspendCatching { service.load(query) }.fold(
            onSuccess = { if (it == null) LyricsUi.NotFound(query) else LyricsUi.Found(query, it) },
            onFailure = { LyricsUi.Failed(query, it.errorCode() ?: "E20190") { attempt++ } },
        )
        value = load()
        service.changed.filter { it == query.key }.collect { value = load() }
    }
}

private suspend fun queryFor(player: Player, item: PlayableItem): LyricsQuery? {
    // The length tells recordings of one song apart; wait a little for the engine to read it.
    val duration = item.durationMs ?: withTimeoutOrNull(DURATION_WAIT_MS) {
        player.progress.first { it.durationMs > 0 && !it.isLive }.durationMs
    }
    val status = player.status.value
    return item.lyricsQuery(artistText(item, status).takeIf { item is PlayableItem.YtMedia }, duration)
}

private const val DURATION_WAIT_MS = 3_000L

/** The lyrics of what is playing, filling [modifier]. */
@Composable
internal fun LyricsPane(
    service: LyricsService,
    player: Player,
    settings: SettingsStore,
    modifier: Modifier = Modifier,
    textSize: LyricsTextSize = LyricsTextSize.Large,
) {
    val state by rememberLyrics(service, player)
    var searching by remember { mutableStateOf<LyricsQuery?>(null) }
    val status by player.status.collectAsStateWithLifecycle()
    KeepScreenOn(status.state.isPlaying() && !status.state.isEnded())
    Box(modifier) {
        when (val ui = state) {
            is LyricsUi.Loading -> LyricsLoading()
            is LyricsUi.Unavailable -> LyricsMessage(stringResource(Res.string.lyrics_not_found))
            is LyricsUi.NotFound -> LyricsMessage(
                stringResource(Res.string.lyrics_not_found),
                stringResource(Res.string.menu_search_lyrics),
            ) { searching = ui.query }
            is LyricsUi.Failed -> LyricsMessage(errorText(ui.code).resolve(), stringResource(Res.string.retry), onAction = ui.retry)
            is LyricsUi.Found -> FoundLyrics(service, player, settings, ui, textSize, onSearch = { searching = ui.query })
        }
    }
    searching?.let { query -> LyricsSearchDialog(service, query) { searching = null } }
}

internal enum class LyricsTextSize(val synced: Float, val plain: Float) {
    Large(28f, 20f),
    Medium(22f, 17f),
}

@Composable
private fun LyricsLoading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        PageLoadingIndicator()
    }
}

@Composable
private fun LyricsMessage(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(DesignSpacing.Space32),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space16, Alignment.CenterVertically),
    ) {
        Icon(Icons.Outlined.Lyrics, null, Modifier.size(48.dp), tint = DesignColors.InkFaint)
        Text(text, style = MaterialTheme.typography.titleMedium, color = DesignColors.InkSecondary, textAlign = TextAlign.Center)
        if (action != null) {
            FilledTonalButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun FoundLyrics(
    service: LyricsService,
    player: Player,
    settings: SettingsStore,
    ui: LyricsUi.Found,
    textSize: LyricsTextSize,
    onSearch: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val extras by rememberLyricsExtras(service, settings, ui)
    val translating by remember(settings) { settings.flow(AppSettings.lyricsTranslate) }.collectAsStateWithLifecycle()
    var offsetMs by remember(ui) { mutableStateOf(ui.lyrics.offsetMs) }
    var timing by remember(ui) { mutableStateOf(false) }
    val lyrics = remember(ui, offsetMs) { ui.lyrics.copy(offsetMs = offsetMs) }
    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // Blank ends let the first and the last line reach the reading position.
            if (lyrics.synced) {
                SyncedLyrics(player, lyrics, extras, textSize, maxHeight)
            } else {
                PlainLyrics(lyrics, extras, textSize)
            }
        }
        if (timing) {
            LyricsTiming(
                offsetMs,
                onChange = { offsetMs = it },
                onDone = {
                    timing = false
                    scope.launch { service.saveOffset(ui.query.key, lyrics) }
                },
            )
        } else {
            LyricsFooter(
                lyrics,
                translating = translating.takeIf { service.translator != null },
                onTranslate = { scope.launch { settings.put(AppSettings.lyricsTranslate, !translating) } },
                onTiming = { timing = true },
                onSearch = onSearch,
            )
        }
    }
}

/** [translating]: null where lyrics can't be translated (no translator). */
@Composable
private fun LyricsFooter(lyrics: Lyrics, translating: Boolean?, onTranslate: () -> Unit, onTiming: () -> Unit, onSearch: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = DesignSpacing.Space24, end = DesignSpacing.Space16),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val source = stringResource(Res.string.lyrics_source, listOfNotNull(lyrics.source.label, lyrics.credit).distinct().joinToString(" · "))
        val note = if (lyrics.synced) null else stringResource(Res.string.lyrics_not_synced)
        Text(
            listOfNotNull(source, note).joinToString(" · "),
            style = MaterialTheme.typography.labelSmall,
            color = DesignColors.InkFaint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (translating != null) {
            ActionIcon(
                Icons.Outlined.Translate,
                stringResource(Res.string.lyre_lyrics_translate),
                modifier = Modifier.semantics { selected = translating },
                iconSize = 20.dp,
                tint = if (translating) DesignColors.Accent else DesignColors.InkMuted,
                onClick = onTranslate,
            )
        }
        if (lyrics.synced) {
            ActionIcon(Icons.Outlined.Timer, stringResource(Res.string.lyrics_timing), iconSize = 20.dp, onClick = onTiming)
        }
        ActionIcon(Icons.Outlined.Search, stringResource(Res.string.menu_search_lyrics), iconSize = 20.dp, onClick = onSearch)
    }
}

@Composable
private fun LyricsTiming(offsetMs: Long, onChange: (Long) -> Unit, onDone: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.Space16),
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.lyrics_timing),
            style = MaterialTheme.typography.labelLarge,
            color = DesignColors.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).clickable(role = Role.Button) { onChange(0L) }.padding(vertical = DesignSpacing.Space8),
        )
        FilledTonalIconButton(onClick = { onChange(offsetMs - OFFSET_STEP_MS) }) { Icon(Icons.Default.Remove, null) }
        Text(
            offsetLabel(offsetMs),
            style = MaterialTheme.typography.titleSmall,
            color = DesignColors.Ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.size(width = 56.dp, height = 20.dp),
        )
        FilledTonalIconButton(onClick = { onChange(offsetMs + OFFSET_STEP_MS) }) { Icon(Icons.Default.Add, null) }
        if (offsetMs != 0L) DialogSecondaryButton(stringResource(Res.string.sound_reset)) { onChange(0L) }
        FilledTonalButton(onClick = onDone) { Text(stringResource(Res.string.sound_ok)) }
    }
}

private const val OFFSET_STEP_MS = 250L

private fun offsetLabel(offsetMs: Long): String {
    val sign = if (offsetMs > 0) "+" else if (offsetMs < 0) "−" else ""
    val hundredths = abs(offsetMs) / 10
    return "$sign${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}s"
}

/** The playhead between the engine's own ticks, so a line lights up on its time and not on the next tick. */
@Composable
private fun rememberCurrentLine(player: Player, lyrics: Lyrics): State<Int> {
    val status by player.status.collectAsStateWithLifecycle()
    val config by player.config.collectAsStateWithLifecycle()
    val running = status.state.isPlaying() && !status.state.isEnded()
    return produceState(lyrics.lineAt(player.progress.value.positionMs), player, lyrics, running, config.speed) {
        player.progress.collect { progress ->
            val from = progress.positionMs
            value = lyrics.lineAt(from)
            if (!running) return@collect
            val mark = TimeSource.Monotonic.markNow()
            // Until the next tick arrives; capped, as a stalled engine stops ticking.
            val next = lyrics.lines.getOrNull(lyrics.lineAt(from) + 1) ?: return@collect
            val waitMs = ((next.startMs - lyrics.offsetMs - from) / config.speed).toLong()
            if (waitMs in 1..TICK_MS) {
                delay(waitMs)
                value = lyrics.lineAt(from + (mark.elapsedNow().inWholeMilliseconds * config.speed).toLong())
            }
        }
    }
}

private const val TICK_MS = 250L

@Composable
private fun SyncedLyrics(player: Player, lyrics: Lyrics, extras: LyricsExtras?, textSize: LyricsTextSize, height: Dp) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = 0)
    val current by rememberCurrentLine(player, lyrics)
    var following by remember(lyrics.lines) { mutableStateOf(true) }
    val leadIn = height * READING_POSITION
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collectLatest { touch ->
            following = false
            if (touch is DragInteraction.Stop) {
                delay(RESUME_FOLLOWING_MS)
                following = true
            }
        }
    }
    FollowLine(listState, current, following)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = leadIn, bottom = height * (1f - READING_POSITION)),
            modifier = Modifier.fillMaxSize().fadingEdges(),
        ) {
            itemsIndexed(lyrics.lines) { index, line ->
                val seek = {
                    following = true
                    player.seekTo((line.startMs - lyrics.offsetMs).coerceAtLeast(0L))
                }
                if (line.text.isBlank()) {
                    BreakLine(active = index == current)
                } else {
                    SyncedLine(
                        line.text,
                        extras?.romanized?.getOrNull(index),
                        extras?.translations?.getOrNull(index),
                        textSize,
                        position = index.compareTo(current),
                        onClick = seek,
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = !following,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier.align(Alignment.BottomEnd).padding(DesignSpacing.Space16),
        ) {
            FilledTonalIconButton(
                onClick = { following = true },
                modifier = Modifier.a11yActionLabel(stringResource(Res.string.cd_scroll_to_now_playing)),
            ) { Icon(Icons.Default.GpsFixed, null) }
        }
    }
}

private const val RESUME_FOLLOWING_MS = 6_000L

/** Where the current line sits, from the top. */
private const val READING_POSITION = 0.3f

@Composable
private fun FollowLine(listState: LazyListState, current: Int, following: Boolean) {
    var placed by remember(listState) { mutableStateOf(false) }
    LaunchedEffect(listState, current, following) {
        if (!following) return@LaunchedEffect
        val target = current.coerceAtLeast(0)
        // The content's top padding is the reading position, so a line scrolled to offset 0 sits on it.
        val far = abs(target - listState.firstVisibleItemIndex) > FAR_LINES
        if (!placed || far) listState.scrollToItem(target) else listState.animateScrollToItem(target)
        placed = true
    }
}

private const val FAR_LINES = 12

/** [position]: negative once sung, 0 while sung, positive to come. */
@Composable
private fun SyncedLine(text: String, romanized: String?, translation: String?, size: LyricsTextSize, position: Int, onClick: () -> Unit) {
    val active = position == 0
    val motion = MaterialTheme.motionScheme
    val scale by animateFloatAsState(if (active) 1f else 0.92f, motion.defaultSpatialSpec())
    val alpha by animateFloatAsState(if (active) 1f else if (position > 0) 0.42f else 0.28f, motion.defaultEffectsSpec())
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = DesignSpacing.Space8)
            .clip(LyricLineShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = active }
            .padding(horizontal = DesignSpacing.Space16, vertical = 10.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
                transformOrigin = TransformOrigin(0f, 0.5f)
            },
    ) {
        Text(
            text,
            style = TextStyle(
                fontSize = size.synced.sp,
                lineHeight = (size.synced * 1.28f).sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.3).sp,
                color = DesignColors.InkStrong,
            ),
        )
        LineExtras(romanized, translation, size.synced * ExtrasScale)
    }
}

/** A line's reading and translation, smaller and dimmer under it. */
@Composable
private fun LineExtras(romanized: String?, translation: String?, fontSize: Float) {
    romanized?.let {
        Text(
            it,
            style = TextStyle(fontSize = fontSize.sp, lineHeight = (fontSize * 1.3f).sp, fontWeight = FontWeight.SemiBold, color = DesignColors.InkSecondary),
            modifier = Modifier.padding(top = DesignSpacing.Space4),
        )
    }
    translation?.let {
        Text(
            it,
            style = TextStyle(
                fontSize = fontSize.sp,
                lineHeight = (fontSize * 1.3f).sp,
                fontWeight = FontWeight.Medium,
                fontStyle = FontStyle.Italic,
                color = DesignColors.InkSecondary,
            ),
            modifier = Modifier.padding(top = DesignSpacing.Space4),
        )
    }
}

/** Reading and translation size, against the line's own. */
private const val ExtrasScale = 0.6f
private const val PlainExtrasScale = 0.8f

/**
 * The current lyrics' translation and reading, as the settings ask. Null while loading, when both are off, when
 * Google can't be reached, or for a song in Latin letters with translation off (nothing to ask then).
 */
@Composable
private fun rememberLyricsExtras(service: LyricsService, settings: SettingsStore, ui: LyricsUi.Found): State<LyricsExtras?> {
    val translate by remember(settings) { settings.flow(AppSettings.lyricsTranslate) }.collectAsStateWithLifecycle()
    val romanize by remember(settings) { settings.flow(AppSettings.lyricsRomanize) }.collectAsStateWithLifecycle()
    val chosen by remember(settings) { settings.flow(AppSettings.lyricsTranslateTo) }.collectAsStateWithLifecycle()
    val appLanguage by remember(settings) { settings.flow(AppSettings.uiLanguage) }.collectAsStateWithLifecycle()
    val target = translationTarget(chosen.ifBlank { appLanguage.ifBlank { defaultUiLanguageTag() } })
    return produceState<LyricsExtras?>(null, service, ui, translate, romanize, target) {
        value = null
        val translator = service.translator ?: return@produceState
        val foreign = ui.lyrics.lines.any { hasNonLatinLetters(it.text) }
        if (!translate && !(romanize && foreign)) return@produceState
        value = runSuspendCatching { translator.extras(ui.query.key, ui.lyrics, target, romanize) }
            .getOrNull()
            ?.let { found -> if (translate) found else found.copy(translations = List(found.translations.size) { null }) }
    }
}

/** Google Translate's name for an app language, where the two differ. */
private fun translationTarget(tag: String): String = when (tag) {
    "fil" -> "tl"
    else -> tag
}

private val LyricLineShape = RoundedCornerShape(16.dp)

/** An instrumental break: three dots, breathing while it plays. */
@Composable
private fun BreakLine(active: Boolean) {
    val color by animateColorAsState(if (active) DesignColors.Accent else DesignColors.InkFaint.copy(alpha = 0.35f))
    val beat = if (active) {
        rememberInfiniteTransition().animateFloat(0f, 3f, infiniteRepeatable(tween(1_500, easing = LinearEasing), RepeatMode.Restart)).value
    } else {
        -1f
    }
    Row(
        Modifier.padding(horizontal = DesignSpacing.Space24, vertical = DesignSpacing.Space16).a11ySilent(),
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
    ) {
        repeat(3) { dot ->
            val near = if (beat < 0f) 0f else (1f - abs(beat - dot - 0.5f)).coerceIn(0f, 1f)
            Box(
                Modifier.size(10.dp).graphicsLayer {
                    scaleX = 1f + 0.4f * near
                    scaleY = 1f + 0.4f * near
                }.background(color, CircleShape),
            )
        }
    }
}

@Composable
private fun PlainLyrics(lyrics: Lyrics, extras: LyricsExtras?, textSize: LyricsTextSize) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = DesignSpacing.Space24, vertical = DesignSpacing.Space24),
        modifier = Modifier.fillMaxSize().fadingEdges(),
    ) {
        itemsIndexed(lyrics.lines) { index, line ->
            Column(Modifier.fillMaxWidth().padding(vertical = DesignSpacing.Space4)) {
                Text(
                    line.text,
                    style = TextStyle(
                        fontSize = textSize.plain.sp,
                        lineHeight = (textSize.plain * 1.5f).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = DesignColors.Ink,
                    ),
                )
                LineExtras(extras?.romanized?.getOrNull(index), extras?.translations?.getOrNull(index), textSize.plain * PlainExtrasScale)
            }
        }
    }
}

private fun Modifier.fadingEdges(edge: Dp = 40.dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val fade = (edge.toPx() / size.height).coerceAtMost(0.5f)
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, fade to Color.Black, 1f - fade to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
    }

/** Finds another version by hand: what is picked becomes the song's lyrics. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LyricsSearchDialog(service: LyricsService, query: LyricsQuery, onDismiss: () -> Unit) {
    val suggested = remember(query) {
        val song = SongTitle.candidates(query.title, query.artist).first()
        listOfNotNull(song.artist, song.title).joinToString(" ")
    }
    var text by remember { mutableStateOf(suggested) }
    var submitted by remember { mutableStateOf(suggested) }
    val results by produceState<Result<List<LyricsCandidate>>?>(null, service, submitted) {
        value = null
        value = runSuspendCatching { service.search(submitted) }
    }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    ElevatedBarDialog(
        title = stringResource(Res.string.menu_search_lyrics),
        onDismiss = onDismiss,
        canScrollBackward = listState.canScrollBackward,
        canScrollForward = listState.canScrollForward,
        buttons = { DialogSecondaryButton(stringResource(Res.string.dialog_cancel), onClick = onDismiss) },
        dismissOnClickOutside = false,
    ) {
        Column(Modifier.fillMaxWidth()) {
            AppTextField(
                text,
                { text = it },
                label = stringResource(Res.string.menu_search_lyrics),
                modifier = Modifier.padding(horizontal = DesignSpacing.Space24, vertical = DesignSpacing.Space8),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (text.isNotBlank()) submitted = text.trim() }),
            )
            val found = results?.getOrNull()
            val failure = results?.exceptionOrNull()
            when {
                results == null -> Box(Modifier.fillMaxWidth().padding(DesignSpacing.Space32), contentAlignment = Alignment.Center) {
                    LoadingIndicator()
                }
                failure != null -> DialogNote(errorText(failure.errorCode() ?: "E20191").resolve())
                found.isNullOrEmpty() -> DialogNote(stringResource(Res.string.search_no_results))
                else -> LazyColumn(state = listState, modifier = Modifier.fillMaxWidth()) {
                    itemsIndexed(found) { _, candidate ->
                        CandidateRow(candidate) {
                            scope.launch {
                                service.save(query.key, candidate.lyrics)
                                onDismiss()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = DesignColors.InkSecondary,
        modifier = Modifier.padding(horizontal = DesignSpacing.Space24, vertical = DesignSpacing.Space32),
    )
}

@Composable
private fun CandidateRow(candidate: LyricsCandidate, onPick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onPick)
            .padding(horizontal = DesignSpacing.DialogRowHorizontal, vertical = DesignSpacing.DialogRowVertical),
    ) {
        Text(
            candidate.title,
            style = MaterialTheme.typography.titleSmall,
            color = DesignColors.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val details = listOfNotNull(
            candidate.artist.ifBlank { null },
            candidate.album,
            candidate.durationMs?.let(::formatMillis),
            if (candidate.lyrics.synced) null else stringResource(Res.string.lyrics_not_synced),
        )
        Text(
            details.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = DesignColors.InkSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
