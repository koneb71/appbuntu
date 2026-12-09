package dev.appbuntu.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.zIndex

/**
 * Keeps [content] composed (and its WebView alive) while hidden: zero alpha, pushed behind, and no pointer input
 * because it is placed out of the way rather than removed from composition.
 */
@Composable
fun TabHost(visible: Boolean, content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .zIndex(if (visible) 1f else 0f)
            .graphicsLayer { alpha = if (visible) 1f else 0f }
            .layout { measurable, constraints ->
                val p = measurable.measure(constraints)
                layout(p.width, p.height) { p.place(if (visible) 0 else constraints.maxWidth * 2, 0) }
            },
    ) { content() }
}
