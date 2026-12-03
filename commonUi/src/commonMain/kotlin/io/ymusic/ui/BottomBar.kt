package io.ymusic.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.section_discover
import io.ymusic.ui.resources.section_library
import io.ymusic.ui.resources.section_settings
import io.ymusic.ui.resources.section_yt_music
import io.ymusic.ui.resources.settings_section_downloads
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The phone's top-level destinations; the other sections open from within these. */
internal enum class BottomDestination(
    val section: AppSection,
    val label: StringResource,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    Discover(AppSection.Discover, Res.string.section_discover, Icons.Outlined.Explore, Icons.Filled.Explore),
    YtMusic(AppSection.YtMusic, Res.string.section_yt_music, Icons.Outlined.PlayCircle, Icons.Filled.PlayCircle),
    Library(AppSection.Library, Res.string.section_library, Icons.Outlined.LibraryMusic, Icons.Filled.LibraryMusic),
    Downloads(AppSection.Downloads, Res.string.settings_section_downloads, Icons.Outlined.FileDownload, Icons.Filled.FileDownload),
    Settings(AppSection.Settings, Res.string.section_settings, Icons.Outlined.Settings, Icons.Filled.Settings),
}

/** Phone navigation. [onSelect] also fires for the current section (back to its root). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AppBottomBar(section: AppSection, onSelect: (AppSection) -> Unit, modifier: Modifier = Modifier) {
    ShortNavigationBar(
        modifier = modifier,
        containerColor = bottomBarColor(),
        windowInsets = WindowInsets(0),
    ) {
        BottomDestination.entries.forEach { destination ->
            val selected = destination.section == section
            ShortNavigationBarItem(
                selected = selected,
                onClick = { onSelect(destination.section) },
                icon = { Icon(if (selected) destination.selectedIcon else destination.icon, null) },
                colors = ShortNavigationBarItemDefaults.colors(
                    selectedIndicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                ),
                label = { Text(stringResource(destination.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}

@Composable
internal fun bottomBarColor() = MaterialTheme.colorScheme.surfaceContainer
