package io.ymusic.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.ui.unit.dp
import io.ymusic.dynamicengine.yt.YtAccountInfo
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_search
import io.ymusic.ui.resources.lyre_profile
import io.ymusic.ui.resources.section_library
import io.ymusic.ui.resources.ytmusic_tab_home
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The phone's top-level destinations; the other sections open from within these. */
internal enum class BottomDestination(
    val section: AppSection,
    val label: StringResource,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    Home(HomeSection, Res.string.ytmusic_tab_home, Icons.Outlined.Home, Icons.Filled.Home),
    Search(AppSection.Search, Res.string.cd_search, Icons.Outlined.Search, Icons.Filled.Search),
    Library(AppSection.Library, Res.string.section_library, Icons.Outlined.LibraryMusic, Icons.Filled.LibraryMusic),
    Profile(AppSection.Profile, Res.string.lyre_profile, Icons.Outlined.AccountCircle, Icons.Filled.AccountCircle),
}

/**
 * Phone navigation. [onSelect] also fires for the current section (back to its root). The Profile tab shows the
 * signed-in [account]'s picture, and is left out of a [guest] launch, which cannot sign in.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AppBottomBar(
    section: AppSection,
    onSelect: (AppSection) -> Unit,
    modifier: Modifier = Modifier,
    account: YtAccountInfo? = null,
    guest: Boolean = false,
) {
    ShortNavigationBar(
        modifier = modifier,
        containerColor = bottomBarColor(),
        windowInsets = WindowInsets(0),
    ) {
        BottomDestination.entries.filter { !guest || it != BottomDestination.Profile }.forEach { destination ->
            val selected = destination.section == section
            val avatar = account?.thumbs?.takeIf { destination == BottomDestination.Profile && it.isNotEmpty() }
            ShortNavigationBarItem(
                selected = selected,
                onClick = { onSelect(destination.section) },
                icon = {
                    if (avatar != null) {
                        Box(Modifier.size(26.dp)) { ThumbImage(avatar, CircleShape) }
                    } else {
                        Icon(if (selected) destination.selectedIcon else destination.icon, null)
                    }
                },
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
