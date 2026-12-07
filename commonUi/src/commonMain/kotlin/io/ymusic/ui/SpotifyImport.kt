package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtPlaylistTarget
import io.ymusic.dynamicengine.yt.createPlaylist
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_back
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.dialog_ok
import io.ymusic.ui.resources.lyre_help
import io.ymusic.ui.resources.lyre_spotify_another
import io.ymusic.ui.resources.lyre_spotify_check
import io.ymusic.ui.resources.lyre_spotify_find
import io.ymusic.ui.resources.lyre_spotify_first_100
import io.ymusic.ui.resources.lyre_spotify_help
import io.ymusic.ui.resources.lyre_spotify_import
import io.ymusic.ui.resources.lyre_spotify_intro
import io.ymusic.ui.resources.lyre_spotify_leave_out
import io.ymusic.ui.resources.lyre_spotify_link
import io.ymusic.ui.resources.lyre_spotify_matching
import io.ymusic.ui.resources.lyre_spotify_missing
import io.ymusic.ui.resources.lyre_spotify_name
import io.ymusic.ui.resources.lyre_spotify_not_link
import io.ymusic.ui.resources.lyre_spotify_nothing
import io.ymusic.ui.resources.lyre_spotify_open
import io.ymusic.ui.resources.lyre_spotify_pick
import io.ymusic.ui.resources.lyre_spotify_reading
import io.ymusic.ui.resources.lyre_spotify_saved
import io.ymusic.ui.resources.lyre_spotify_saving
import io.ymusic.ui.resources.lyre_spotify_summary
import io.ymusic.ui.resources.playlist_create_confirm
import io.ymusic.ui.spotify.MatchConfidence
import io.ymusic.ui.spotify.SpotifyReadException
import io.ymusic.ui.spotify.SpotifyReader
import io.ymusic.ui.spotify.SpotifyTrack
import io.ymusic.ui.spotify.TrackMatch
import io.ymusic.ui.spotify.matchTrack
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/** One song on the review list: what was found, and whether it goes into the playlist. */
internal data class ImportRow(val match: TrackMatch, val pick: YtFeedItem?, val confidence: MatchConfidence, val include: Boolean)

/**
 * Lyre's Spotify import: a link is read ([SpotifyReader]), each song is looked up on YouTube Music a few at
 * a time ([matchTrack]), the user checks the list, and the picks become a private playlist in their account.
 * Lives as long as its page; [close] stops what is still running.
 */
internal class SpotifyImportState(private val graph: AppGraph, private val reader: SpotifyReader, private val scope: CoroutineScope) {
    sealed interface Step {
        data object Input : Step
        data object Reading : Step
        data class Matching(val done: Int, val total: Int) : Step
        data object Review : Step
        data object Saving : Step
        data class Saved(val playlistId: String, val name: String) : Step
    }

    private val log: Logger? = graph.logger?.fork("SpotifyImport")
    var link by mutableStateOf("")
    var step by mutableStateOf<Step>(Step.Input)
        private set
    var error by mutableStateOf<UiText?>(null)
        private set
    var name by mutableStateOf("")
    var cut by mutableStateOf(false)
        private set
    val rows = mutableStateListOf<ImportRow>()
    private var job: Job? = null

    fun find() {
        if (link.isBlank() || job?.isActive == true) return
        error = null
        job = scope.launch {
            step = Step.Reading
            try {
                val list = reader.read(link)
                name = list.name
                cut = list.maybeCut
                rows.clear()
                rows.addAll(match(list.tracks))
                step = Step.Review
            } catch (e: CancellationException) {
                throw e
            } catch (e: SpotifyReadException) {
                error = UiText.Resource(
                    when (e.reason) {
                        SpotifyReadException.Reason.NotALink -> Res.string.lyre_spotify_not_link
                        SpotifyReadException.Reason.NothingShared -> Res.string.lyre_spotify_nothing
                    },
                )
                step = Step.Input
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "reading the Spotify list failed", e)
                error = errorText(e.errorCode() ?: "E20193")
                step = Step.Input
            }
        }
    }

    private suspend fun match(tracks: List<SpotifyTrack>): List<ImportRow> = coroutineScope {
        val gate = Semaphore(SearchesAtOnce)
        var done = 0
        step = Step.Matching(0, tracks.size)
        var failures = 0
        var lastFailure: Exception? = null
        val matches = tracks.map { track ->
            async {
                gate.withPermit {
                    val found = try {
                        graph.engines.matchTrack(track, log)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failures++
                        lastFailure = e
                        log?.log(Logger.Level.WARN, "search for a Spotify song failed", e)
                        TrackMatch(track, emptyList(), null, MatchConfidence.Missing)
                    }
                    done++
                    step = Step.Matching(done, tracks.size)
                    found
                }
            }
        }.awaitAll()
        // Every search failed: the network or YouTube is down, not the songs missing.
        lastFailure?.takeIf { failures == tracks.size }?.let { throw it }
        matches.map { ImportRow(it, it.pick, it.confidence, include = it.pick != null) }
    }

    fun choose(index: Int, item: YtFeedItem) {
        rows[index] = rows[index].copy(pick = item, confidence = MatchConfidence.Good, include = true)
    }

    fun leaveOut(index: Int) {
        rows[index] = rows[index].copy(include = false)
    }

    fun toggle(index: Int) {
        val row = rows[index]
        if (row.pick != null) rows[index] = row.copy(include = !row.include)
    }

    val chosen: List<String> get() = rows.filter { it.include }.mapNotNull { it.pick?.id }.distinct()

    fun save() {
        val ids = chosen
        if (ids.isEmpty() || job?.isActive == true) return
        error = null
        val title = name.trim().ifEmpty { "Spotify" }
        job = scope.launch {
            step = Step.Saving
            try {
                val id = graph.engines.createPlaylist(title, YtPlaylistTarget.PRIVATE, ids, log)
                step = Step.Saved(id, title)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "creating the playlist failed", e)
                error = errorText(e.errorCode() ?: "E20194")
                step = Step.Review
            }
        }
    }

    fun restart() {
        job?.cancel()
        link = ""
        name = ""
        rows.clear()
        error = null
        step = Step.Input
    }

    fun close() {
        job?.cancel()
    }
}

/** Searches run this many at a time: quick enough, gentle on YouTube. */
private const val SearchesAtOnce = 3

@Composable
internal fun SpotifyImportScreen(state: SpotifyImportState, onBack: () -> Unit, onOpenPlaylist: (link: String, title: String) -> Unit) {
    var help by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        ElevatedBarColumn {
            AppBarRow {
                ActionIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.cd_back), onClick = onBack)
                AppBarTitle(stringResource(Res.string.lyre_spotify_import))
                ActionIcon(Icons.AutoMirrored.Outlined.HelpOutline, stringResource(Res.string.lyre_help)) { help = true }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (val step = state.step) {
                SpotifyImportState.Step.Input -> LinkInput(state)
                SpotifyImportState.Step.Reading -> Waiting(stringResource(Res.string.lyre_spotify_reading), null)
                is SpotifyImportState.Step.Matching -> Waiting(
                    stringResource(Res.string.lyre_spotify_matching, step.done, step.total),
                    if (step.total > 0) step.done / step.total.toFloat() else null,
                )
                SpotifyImportState.Step.Review -> Review(state)
                SpotifyImportState.Step.Saving -> Waiting(stringResource(Res.string.lyre_spotify_saving), null)
                is SpotifyImportState.Step.Saved -> Saved(step, onOpenPlaylist, state::restart)
            }
        }
    }
    if (help) {
        AlertDialog(
            onDismissRequest = { help = false },
            title = { Text(stringResource(Res.string.lyre_spotify_import)) },
            text = { Text(stringResource(Res.string.lyre_spotify_help), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { help = false }) { Text(stringResource(Res.string.dialog_ok)) } },
        )
    }
}

@Composable
private fun LinkInput(state: SpotifyImportState) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DesignSpacing.Space16, vertical = DesignSpacing.Space16)
            .padding(bottom = LocalMiniPlayerInset.current),
        verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space16),
    ) {
        Text(stringResource(Res.string.lyre_spotify_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = state.link,
            onValueChange = { state.link = it },
            label = { Text(stringResource(Res.string.lyre_spotify_link)) },
            singleLine = true,
            isError = state.error != null,
            supportingText = state.error?.let { message -> { Text(message.resolve()) } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { state.find() }),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = state::find, enabled = state.link.isNotBlank(), modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(Res.string.lyre_spotify_find))
        }
    }
}

@Composable
private fun Waiting(text: String, progress: Float?) {
    Column(
        Modifier.fillMaxSize().padding(DesignSpacing.Space16),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (progress != null) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth())
        } else {
            PageLoadingIndicator()
        }
        Spacer(Modifier.height(DesignSpacing.Space16))
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Review(state: SpotifyImportState) {
    var picking by remember { mutableStateOf<Int?>(null) }
    val found = state.rows.count { it.pick != null && it.confidence == MatchConfidence.Good }
    val unsure = state.rows.count { it.pick != null && it.confidence == MatchConfidence.Unsure }
    val missing = state.rows.count { it.pick == null }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            item {
                Column(Modifier.padding(DesignSpacing.Space16), verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space8)) {
                    OutlinedTextField(
                        value = state.name,
                        onValueChange = { state.name = it },
                        label = { Text(stringResource(Res.string.lyre_spotify_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(stringResource(Res.string.lyre_spotify_summary, found, unsure, missing), style = MaterialTheme.typography.bodyMedium)
                    if (state.cut) {
                        Text(
                            stringResource(Res.string.lyre_spotify_first_100),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    state.error?.let { Text(it.resolve(), color = MaterialTheme.colorScheme.error) }
                }
            }
            itemsIndexed(state.rows) { index, row ->
                ReviewRow(row, onClick = { picking = index }, onToggle = { state.toggle(index) })
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.Space16, vertical = DesignSpacing.Space8)
                .padding(bottom = LocalMiniPlayerInset.current),
            horizontalArrangement = Arrangement.End,
        ) {
            // Reading and matching need no account; saving does, so a signed-out user signs in here first.
            val signIn = LocalSignInResolver.current
            Button(onClick = { if (signIn?.signedIn == false) signIn.signIn { state.save() } else state.save() }, enabled = state.chosen.isNotEmpty() && state.name.isNotBlank()) {
                Text(stringResource(Res.string.playlist_create_confirm))
            }
        }
    }
    picking?.let { index ->
        val row = state.rows.getOrNull(index) ?: return@let
        CandidatePicker(
            row,
            onPick = { item ->
                state.choose(index, item)
                picking = null
            },
            onLeaveOut = {
                state.leaveOut(index)
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
}

@Composable
private fun ReviewRow(row: ImportRow, onClick: () -> Unit, onToggle: () -> Unit) {
    val track = row.match.track
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = DesignSpacing.Space16, vertical = DesignSpacing.Space8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space16),
    ) {
        SongArt(row.pick)
        Column(Modifier.weight(1f)) {
            Text(row.pick?.title ?: track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            row.pick?.let { pick ->
                Text(
                    pick.channelTitle ?: pick.subtitleLine1.orEmpty(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val status = when {
                row.pick == null -> stringResource(Res.string.lyre_spotify_missing)
                row.confidence == MatchConfidence.Unsure -> stringResource(Res.string.lyre_spotify_check)
                else -> null
            }
            status?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (row.pick == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                )
            }
            Text(
                listOf(track.title, track.artists).filter { it.isNotBlank() }.joinToString(" · "),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Checkbox(checked = row.include, onCheckedChange = { onToggle() }, enabled = row.pick != null)
    }
}

@Composable
private fun SongArt(item: YtFeedItem?) {
    val shape = RoundedCornerShape(6.dp)
    Box(Modifier.size(48.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        if (item != null && item.thumbs.isNotEmpty()) {
            ThumbImage(item.thumbs, shape)
        } else {
            Icon(Icons.Outlined.MusicNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CandidatePicker(row: ImportRow, onPick: (YtFeedItem) -> Unit, onLeaveOut: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.lyre_spotify_pick)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val track = row.match.track
                Text(
                    listOf(track.title, track.artists).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                )
                Spacer(Modifier.height(DesignSpacing.Space8))
                row.match.candidates.forEach { item ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onPick(item) }.padding(vertical = DesignSpacing.Space8),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SongArt(item)
                        Column(Modifier.weight(1f)) {
                            Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(item.channelTitle ?: item.subtitleLine1, item.duration).joinToString(" · "),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (item.id == row.pick?.id && row.include) {
                            Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onLeaveOut) { Text(stringResource(Res.string.lyre_spotify_leave_out)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dialog_cancel)) } },
    )
}

@Composable
private fun Saved(step: SpotifyImportState.Step.Saved, onOpenPlaylist: (link: String, title: String) -> Unit, onAnother: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(DesignSpacing.Space16).padding(bottom = LocalMiniPlayerInset.current),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.CheckCircle, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(DesignSpacing.Space16))
        Text(stringResource(Res.string.lyre_spotify_saved, step.name), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(DesignSpacing.Space16))
        Button(onClick = { onOpenPlaylist("$MusicBrowsePrefix?id=VL${step.playlistId}", step.name) }) {
            Text(stringResource(Res.string.lyre_spotify_open))
        }
        TextButton(onClick = onAnother) { Text(stringResource(Res.string.lyre_spotify_another)) }
    }
}
