package dev.dotfood

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

internal val panelBody = Type.body.copy(fontSize = 16.sp)
internal val panelSecondary = Type.caption.copy(fontSize = 14.sp, lineHeight = 19.sp)

@Composable
internal fun PanelIcon(resource: Int, modifier: Modifier = Modifier) {
    Icon(painterResource(resource), contentDescription = null, modifier = modifier.size(20.dp),
        tint = MaterialTheme.colorScheme.onSurface)
}

@Composable
internal fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = Layout.field,
        color = colors.surfaceContainerHigh, contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(content = content)
    }
}

@Composable
internal fun SettingsDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = Layout.touch).padding(horizontal = Layout.gap, vertical = Layout.inlineGap),
        horizontalArrangement = Arrangement.spacedBy(Layout.inlineGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) PanelIcon(icon)
        Text(title, Modifier.weight(1f), style = panelBody)
        trailing()
    }
}

private object SettingsMenuPosition : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize
    ): IntOffset {
        val x = if (layoutDirection == LayoutDirection.Ltr) {
            anchorBounds.right - popupContentSize.width
        } else {
            anchorBounds.left
        }
        val bottomLimit = (windowSize.height - popupContentSize.height).coerceAtLeast(0)
        val y = if (anchorBounds.bottom <= bottomLimit) anchorBounds.bottom
            else anchorBounds.top - popupContentSize.height
        return IntOffset(x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            y.coerceIn(0, bottomLimit))
    }
}

@Composable
internal fun SettingsMenu(
    visibility: MutableTransitionState<Boolean>,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!visibility.currentState && !visibility.targetState) return
    val colors = MaterialTheme.colorScheme
    Popup(
        popupPositionProvider = SettingsMenuPosition,
        onDismissRequest = { visibility.targetState = false },
        properties = PopupProperties(focusable = true)
    ) {
        AnimatedVisibility(visibility, enter = fadeIn(tween(Motion.select)), exit = fadeOut(tween(Motion.select))) {
            Surface(
                shape = Layout.field, color = colors.surface, contentColor = colors.onSurface,
                border = BorderStroke(1.dp, colors.outlineVariant), shadowElevation = 4.dp
            ) {
                Column(Modifier.width(196.dp).heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                    content = content)
            }
        }
    }
}
