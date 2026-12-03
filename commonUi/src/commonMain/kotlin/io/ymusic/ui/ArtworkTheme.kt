package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.materialkolor.ktx.themeColor
import io.ymusic.imageloader.ImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [content] in colors grown from the cover at [url]; the last cover's colors stay until the next one is read. */
@Composable
internal fun ArtworkTheme(url: String?, content: @Composable () -> Unit) {
    val base = DesignColors
    val loader = LocalImageLoader.current
    var seed by remember { mutableStateOf<Color?>(null) }
    LaunchedEffect(url, loader) {
        seed = if (url == null || loader == null) null else artworkSeed(loader, url)
    }
    val palette = remember(seed, base) { seed?.let { seededPalette(it, base) } ?: base }
    YMusicTheme(palette, content)
}

private suspend fun artworkSeed(loader: ImageLoader, url: String): Color? {
    val art = loader.loadOrNull(artImageRequest(url, SEED_PX, SEED_PX)) ?: return null
    return withContext(Dispatchers.Default) { art.themeColor(fallback = Color.Unspecified) }.takeIf { it != Color.Unspecified }
}

private const val SEED_PX = 64
