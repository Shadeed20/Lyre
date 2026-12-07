package io.ymusic.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.OndemandVideo
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import io.ymusic.dynamicengine.yt.YtAccountInfo
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtFeedPage
import io.ymusic.dynamicengine.yt.YtSection
import io.ymusic.dynamicengine.yt.YtSectionHeader
import io.ymusic.dynamicengine.yt.extractMusicCharts
import io.ymusic.dynamicengine.yt.extractMusicExplore
import io.ymusic.dynamicengine.yt.extractMusicHome
import io.ymusic.dynamicengine.yt.extractMusicLibrary
import io.ymusic.dynamicengine.yt.extractMusicNewReleases
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.lyre_liked_music
import io.ymusic.ui.resources.lyre_spotify_import
import io.ymusic.ui.resources.lyre_youtube
import io.ymusic.ui.resources.section_discover
import io.ymusic.ui.resources.section_play_again
import io.ymusic.ui.resources.section_yt_music
import io.ymusic.ui.resources.settings_section_downloads
import io.ymusic.ui.resources.ytmusic_explore_empty
import io.ymusic.ui.resources.ytmusic_home_empty
import io.ymusic.ui.resources.ytmusic_library_empty
import io.ymusic.ui.resources.ytmusic_tab_charts
import io.ymusic.ui.resources.ytmusic_tab_explore
import io.ymusic.ui.resources.ytmusic_tab_library
import io.ymusic.ui.resources.ytmusic_tab_new_releases
import kmpcommon.log.Logger
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

// Lyre's four-tab shell: Home (a YouTube Music home with your most played on top), Search (music first,
// YouTube videos one chip away), Library (the files on the phone) and Profile (sign-in, the account and its music).
// YMusic's own screens stay intact and reachable; App.kt only routes to these.

/** The section each bottom-bar tab shows. Home reuses YMusic's YT Music section, so its feed caches stay. */
internal val HomeSection = AppSection.YtMusic

/** The YouTube Music feeds a page of their own can show, each over its own engine command. */
internal enum class MusicFeedKind(val label: StringResource, val icon: ImageVector) {
    Explore(Res.string.ytmusic_tab_explore, Icons.Outlined.Explore),
    NewReleases(Res.string.ytmusic_tab_new_releases, Icons.Outlined.NewReleases),
    Charts(Res.string.ytmusic_tab_charts, Icons.AutoMirrored.Outlined.TrendingUp),

    /** The signed-in account's library, with its own Playlists / Songs / Albums / Artists chips. */
    Library(Res.string.ytmusic_tab_library, Icons.Outlined.LibraryMusic),
}

internal fun musicFeedSession(graph: AppGraph, scope: CoroutineScope, kind: MusicFeedKind, parentLog: Logger?): FeedSession {
    val log = parentLog?.fork("MusicFeed" + kind.name)
    return FeedSession(scope, log) { continuation ->
        when (kind) {
            MusicFeedKind.Explore -> graph.engines.extractMusicExplore(continuation, log)
            MusicFeedKind.NewReleases -> graph.engines.extractMusicNewReleases(continuation, log)
            MusicFeedKind.Charts -> graph.engines.extractMusicCharts(continuation, log)
            MusicFeedKind.Library -> graph.engines.extractMusicLibrary(continuation, log)
        }
    }.also { it.pager.refresh() }
}

/** How many of the most played songs lead the home feed. */
private const val PlayAgainCount = 20

/**
 * Home: links to Explore / New releases / Charts, then the songs played most (from this phone's history),
 * then YouTube Music's home with its mood chips. The session lives in [sessions] (YMusic's YT Music cache,
 * cleared on a language or account change), so returning to Home keeps the feed and its scroll.
 */
@Composable
internal fun HomeScreen(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    sessions: MutableMap<YtMusicTab, FeedSession>,
    localeEpoch: Int,
    scope: CoroutineScope,
    onOpen: (YtFeedItem) -> Unit,
    onDeeplink: (link: String, title: String?) -> Unit,
    onOpenFeed: (MusicFeedKind) -> Unit,
) {
    val session = remember(localeEpoch) {
        sessions.getOrPut(YtMusicTab.Home) {
            val log = graph.logger?.fork("Home")
            FeedSession(
                scope,
                log,
                reloadFetch = { continuation -> withPlayAgain(graph, continuation, graph.engines.extractMusicHome(continuation, log, refresh = true)) },
            ) { continuation ->
                withPlayAgain(graph, continuation, graph.engines.extractMusicHome(continuation, log))
            }.also { it.pager.refresh() }
        }
    }
    FeedList(
        session.pager,
        coordinator,
        emptyMessage = stringResource(Res.string.ytmusic_home_empty),
        onOpen = onOpen,
        listState = session.listState,
        onDeeplink = onDeeplink,
        topContent = {
            ChipRow {
                listOf(MusicFeedKind.Explore, MusicFeedKind.NewReleases, MusicFeedKind.Charts).forEach { kind ->
                    ShortcutChip(stringResource(kind.label), kind.icon) { onOpenFeed(kind) }
                }
            }
        },
    )
}

/** The first page of Home gets the phone's most played songs on top; a chip's page or a later page doesn't. */
private suspend fun withPlayAgain(graph: AppGraph, continuation: String?, page: YtFeedPage): YtFeedPage {
    if (continuation != null) return page
    val played = graph.playHistory?.youtubeTopChart(PlayAgainCount).orEmpty()
    if (played.isEmpty()) return page
    val shelf = YtSection(
        header = YtSectionHeader(title = getString(Res.string.section_play_again)),
        items = played,
        collapsible = true,
        playMode = YtSection.PLAY_QUEUE,
    )
    return page.copy(sections = listOf(shelf) + page.sections)
}

/** A YouTube Music feed on a page of its own: Explore, New releases, Charts, or the account's library. */
@Composable
internal fun MusicFeedScreen(
    coordinator: PlaybackCoordinator,
    kind: MusicFeedKind,
    session: FeedSession,
    signedIn: Boolean,
    onLogin: () -> Unit,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onOpen: (YtFeedItem) -> Unit,
    onDeeplink: (link: String, title: String?) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        DetailAppBar(stringResource(kind.label), onBack, onSearch)
        if (kind == MusicFeedKind.Library && !signedIn) {
            LoginPreface(onLogin)
        } else {
            FeedList(
                session.pager,
                coordinator,
                emptyMessage = stringResource(
                    when (kind) {
                        MusicFeedKind.Library -> Res.string.ytmusic_library_empty
                        MusicFeedKind.Explore -> Res.string.ytmusic_explore_empty
                        else -> Res.string.ytmusic_home_empty
                    },
                ),
                onOpen = onOpen,
                listState = session.listState,
                onDeeplink = onDeeplink,
            )
        }
    }
}

/** The account's Liked Music playlist, as a YouTube Music detail page. */
internal const val LikedMusicLink = "$MusicBrowsePrefix?id=VLLM"

/**
 * The row above the Library's files: play history, downloads and YMusic's YouTube feeds, which have no tab of
 * their own in Lyre. The account's music is on the Profile tab.
 */
@Composable
internal fun LibraryShortcuts(guest: Boolean, onSection: (AppSection) -> Unit, onImport: (() -> Unit)? = null) {
    ChipRow {
        if (!guest) {
            ShortcutChip(stringResource(Res.string.section_play_again), Icons.Outlined.History) { onSection(AppSection.PlayAgain) }
            onImport?.let { ShortcutChip(stringResource(Res.string.lyre_spotify_import), Icons.AutoMirrored.Outlined.PlaylistAdd, it) }
        }
        ShortcutChip(stringResource(Res.string.settings_section_downloads), Icons.Outlined.FileDownload) { onSection(AppSection.Downloads) }
        ShortcutChip(stringResource(Res.string.section_discover), Icons.Outlined.OndemandVideo) { onSection(AppSection.Discover) }
    }
}

/**
 * The Profile tab. Signed out: the sign-in page. Signed in: the account card (switch account, sign out), shortcuts
 * to liked songs, history and downloads, then the account's YouTube Music library with its own Playlists / Songs /
 * Albums / Artists chips. The library's session lives in YMusic's YT Music cache, which a sign-in or out clears.
 */
@Composable
internal fun ProfileScreen(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    sessions: MutableMap<YtMusicTab, FeedSession>,
    epoch: Int,
    scope: CoroutineScope,
    signedIn: Boolean,
    profileReady: Boolean,
    account: YtAccountInfo?,
    onLogin: () -> Unit,
    onSignOut: () -> Unit,
    onSwitchAccount: () -> Unit,
    onSection: (AppSection) -> Unit,
    onImport: (() -> Unit)?,
    onOpen: (YtFeedItem) -> Unit,
    onDeeplink: (link: String, title: String?) -> Unit,
) {
    when {
        !profileReady -> CenteredBox { PageLoadingIndicator() }
        !signedIn -> LoginPreface(onLogin)
        else -> {
            val session = remember(epoch) {
                sessions.getOrPut(YtMusicTab.Library) { musicFeedSession(graph, scope, MusicFeedKind.Library, graph.logger) }
            }
            FeedList(
                session.pager,
                coordinator,
                emptyMessage = stringResource(Res.string.ytmusic_library_empty),
                onOpen = onOpen,
                listState = session.listState,
                onDeeplink = onDeeplink,
                topContent = {
                    Column {
                        account?.let { AccountCard(it, onSignOut, onSwitchAccount) }
                        ChipRow {
                            val liked = stringResource(Res.string.lyre_liked_music)
                            ShortcutChip(liked, Icons.Outlined.FavoriteBorder) { onDeeplink(LikedMusicLink, liked) }
                            ShortcutChip(stringResource(Res.string.section_play_again), Icons.Outlined.History) { onSection(AppSection.PlayAgain) }
                            ShortcutChip(stringResource(Res.string.settings_section_downloads), Icons.Outlined.FileDownload) {
                                onSection(AppSection.Downloads)
                            }
                            onImport?.let { ShortcutChip(stringResource(Res.string.lyre_spotify_import), Icons.AutoMirrored.Outlined.PlaylistAdd, it) }
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = DesignSpacing.Space16, vertical = DesignSpacing.Space8),
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun ShortcutChip(label: String, icon: ImageVector, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(label, maxLines = 1) },
        leadingIcon = { Icon(icon, null, Modifier.size(AssistChipDefaults.IconSize)) },
    )
}

/**
 * The Search tab's state: one YouTube Music search and one YouTube search, kept for the app's life so the
 * tab comes back with its results. [videos] picks which one shows; switching carries the query across.
 */
internal class SearchTabState(graph: AppGraph, scope: CoroutineScope) {
    val music = SearchSession.music(graph, scope)
    val youtube = SearchSession.youtube(graph, scope)
    var videos by mutableStateOf(false)
        private set

    val session: SearchSession get() = if (videos) youtube else music

    fun show(videos: Boolean) {
        if (videos == this.videos) return
        val from = session
        this.videos = videos
        val to = session
        val query = from.submitted
        to.field = TextFieldValue(from.field.text, TextRange(from.field.text.length))
        to.editing = from.editing
        if (query != null && query != to.submitted) {
            to.submitted = query
            to.filterParams = null
            to.pager.refresh()
        }
    }

    /** Puts the cursor in the search box. */
    fun focus() {
        session.editing = true
    }

    /** Back from the results returns to the search box; true when that happened. */
    fun back(): Boolean {
        val s = session
        if (s.editing || s.submitted == null) return false
        s.editing = true
        return true
    }
}

/** The Search tab: music or YouTube results under the search box. */
@Composable
internal fun SearchTab(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    state: SearchTabState,
    onLeave: () -> Unit,
    onOpen: (YtFeedItem) -> Unit,
    onDeeplink: (link: String, title: String?) -> Unit,
) {
    val session = state.session
    Box(Modifier.fillMaxSize()) {
        // Keyed on the session: the screen's suggestion and voice state belong to the one it shows.
        androidx.compose.runtime.key(session) {
            SearchScreen(
                graph,
                coordinator,
                onBack = { if (!state.back()) onLeave() },
                onOpen = onOpen,
                session = session,
                onDeeplink = onDeeplink,
                header = {
                    ChipRow {
                        FilterChip(state.videos.not(), onClick = { state.show(videos = false) }, label = { Text(stringResource(Res.string.section_yt_music)) })
                        FilterChip(state.videos, onClick = { state.show(videos = true) }, label = { Text(stringResource(Res.string.lyre_youtube)) })
                    }
                },
            )
        }
    }
}
