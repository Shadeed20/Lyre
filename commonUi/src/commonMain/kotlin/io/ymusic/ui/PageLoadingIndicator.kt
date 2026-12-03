package io.ymusic.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** The shape-morphing indicator of a page that has nothing to show yet. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PageLoadingIndicator() {
    LoadingIndicator(Modifier.size(64.dp), color = DesignColors.Accent)
}
