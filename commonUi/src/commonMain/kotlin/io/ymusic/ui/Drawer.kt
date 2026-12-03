package io.ymusic.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.app_name
import io.ymusic.ui.resources.badge_premium
import io.ymusic.ui.resources.update_check
import io.ymusic.ui.resources.ymusic_logo_square
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** The premium badge's green chip (mockup values; dark counterparts keep the same relationships). */
private val BrandGreenInk: Color @Composable get() = if (DesignColors.isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
private val BrandGreenBg: Color @Composable get() = if (DesignColors.isDark) Color(0xFF11301C) else Color(0xFFEAFAF0)
private val BrandGreenBorder: Color @Composable get() = if (DesignColors.isDark) Color(0xFF1D4A2C) else Color(0xFFCDEED9)

/** The logo, clipped to its disc here: clipped layer by layer, the rim's antialiasing compounds into a hard step. */
@Composable
internal fun AppLogo(size: Dp, modifier: Modifier = Modifier) {
    Image(
        painterResource(Res.drawable.ymusic_logo_square),
        contentDescription = null,
        modifier = modifier.size(size).clip(CircleShape),
    )
}

/** The sections the rail lists. */
internal fun listedSections(showCatalogue: Boolean, guest: Boolean): List<AppSection> =
    AppSection.entries
        .filter { it !in UpstreamSections }
        .filter { it != AppSection.Catalogue || showCatalogue }
        .filter { it != AppSection.PlayAgain || !guest }

/** YMusic's own support channels: not where this build's users should be sent. */
private val UpstreamSections = setOf(AppSection.Donate, AppSection.Telegram, AppSection.Feedback)

@Composable
internal fun PremiumBadge() {
    Text(
        stringResource(Res.string.badge_premium),
        style = TextStyle(
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.54.sp,
            color = BrandGreenInk,
        ),
        modifier = Modifier
            .background(BrandGreenBg, RoundedCornerShape(5.dp))
            .border(1.dp, BrandGreenBorder, RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Text links under the logo, as in YMusicLegacy's drawer header; accent and a trailing dot while an update is waiting. */
@Composable
internal fun DrawerLinks(onCheckUpdate: (() -> Unit)?, updateWaiting: Boolean, websiteUrl: String) {
    val uriHandler = LocalUriHandler.current
    Column(Modifier.padding(top = DesignSpacing.Space8)) {
        if (onCheckUpdate != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HeaderLink(stringResource(Res.string.update_check), highlighted = updateWaiting, onClick = onCheckUpdate)
                if (updateWaiting) {
                    Box(Modifier.size(DesignSpacing.Space8).background(DesignColors.Accent, CircleShape))
                }
            }
        }
        HeaderLink("ymusic.io") { uriHandler.openUri(websiteUrl) }
    }
}

@Composable
private fun HeaderLink(text: String, highlighted: Boolean = false, onClick: () -> Unit) {
    Text(
        text,
        style = TextStyle(
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (highlighted) DesignColors.Accent else DesignColors.InkSecondary,
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(DesignSpacing.Space4))
            .clickable(onClick = onClick)
            .padding(DesignSpacing.Space4),
    )
}

@Composable
internal fun DrawerItem(
    section: AppSection,
    active: Boolean,
    focusRequester: FocusRequester? = null,
    iconStart: Dp = DrawerIconStart,
    onClick: () -> Unit,
) = DrawerRow(section.icon, stringResource(section.label), active, focusRequester, iconStart, onClick)

@Composable
private fun DrawerRow(
    icon: ImageVector,
    label: String,
    active: Boolean,
    focusRequester: FocusRequester?,
    iconStart: Dp,
    onClick: () -> Unit,
) {
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    val focusMod = if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier
    Box(
        Modifier.fillMaxWidth().then(focusMod)
            .clickable(onClick = onClick)
            .semantics { selected = active }
            .background(if (active) scheme.primaryContainer else Color.Transparent),
    ) {
        if (active) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .size(width = 3.dp, height = 33.dp)
                    .background(DesignColors.Accent, RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp)),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(start = iconStart, end = DrawerIconStart, top = 11.dp, bottom = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon,
                null,
                Modifier.size(DrawerIconSize),
                tint = if (active) scheme.onPrimaryContainer else DesignColors.Ink,
            )
            val labelStyle = when {
                active -> TextStyle(fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = scheme.onPrimaryContainer)
                else -> TextStyle(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.InkStrong)
            }
            Text(label, style = labelStyle, modifier = Modifier.weight(1f))
        }
    }
}

private val DrawerSheetWidth = 300.dp
internal val DrawerIconSize = DesignSpacing.Space24
private val DrawerIconStart = 20.dp
