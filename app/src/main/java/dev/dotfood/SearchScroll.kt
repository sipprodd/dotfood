package dev.dotfood

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun KeepSearchScrollPosition(searchFocused: State<Boolean>, content: @Composable () -> Unit) {
    val defaultSpec = LocalBringIntoViewSpec.current
    val spec = remember(defaultSpec, searchFocused) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                // The search field is already pinned. Showing the IME should not move the grid to it.
                return if (searchFocused.value) 0f else defaultSpec.calculateScrollDistance(offset, size, containerSize)
            }
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}
