package dev.dotfood

import androidx.compose.ui.input.nestedscroll.nestedScroll

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.input.placeCursorAtEnd
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

@Composable
internal fun CatalogControls(
    query: TextFieldState,
    pinned: Boolean,
    filters: FilterSelection,
    onOpenFilters: () -> Unit,
    onRemove: (FilterSection, String) -> Unit,
    onFocus: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val searchLabel = stringResource(R.string.search_hint)
    val searchFocus = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun finishEditing() {
        query.edit { placeCursorAtEnd() }
        focus.clearFocus(force = true)
        keyboard?.hide()
    }
    var focused by remember { mutableStateOf(false) }
    val dividerAlpha by animateFloatAsState(if (pinned) 1f else 0f, tween(Motion.select))
    val controlHeight = maxOf(Layout.touch, with(LocalDensity.current) { Type.body.lineHeight.toDp() } + Layout.inlineGap * 2)
    Column(Modifier.fillMaxWidth().background(colors.background)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Layout.inlineGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier.weight(1f).height(controlHeight)
                    .background(colors.surfaceContainerHigh, Layout.field)
                    .border(1.dp, if (focused) colors.onSurfaceVariant else colors.outlineVariant, Layout.field),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    query.edit { placeCursorAtEnd() }
                    if (searchFocus.requestFocus()) keyboard?.show()
                }) {
                    Icon(painterResource(R.drawable.ic_search), stringResource(R.string.edit_search), Modifier.size(20.dp),
                        tint = colors.onSurfaceVariant)
                }
                BasicTextField(
                    state = query, lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.weight(1f).focusRequester(searchFocus).onPreviewKeyEvent { event ->
                        val enter = event.key == Key.Enter || event.key == Key.NumPadEnter
                        if (enter && event.type == KeyEventType.KeyDown) finishEditing()
                        enter
                    }.onFocusChanged {
                        focused = it.isFocused
                        onFocus(it.isFocused)
                    }.semantics { contentDescription = searchLabel },
                    textStyle = Type.body.copy(color = colors.onBackground),
                    cursorBrush = SolidColor(colors.onSurface),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    onKeyboardAction = { finishEditing() },
                    decorator = { field ->
                        Box(
                            Modifier.fillMaxWidth().padding(end = if (query.text.isEmpty()) Layout.inlineGap else 0.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            val showTail = !focused && query.text.isNotEmpty()
                            Box(Modifier.fillMaxWidth().alpha(if (showTail) 0f else 1f)) { field() }
                            if (query.text.isEmpty()) {
                                Text(searchLabel, Modifier.clearAndSetSemantics { },
                                    style = Type.body, color = colors.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            } else if (showTail) {
                                Text(query.text.toString(), Modifier.clearAndSetSemantics { },
                                    style = Type.body, color = colors.onBackground,
                                    maxLines = 1, overflow = TextOverflow.StartEllipsis)
                            }
                        }
                    }
                )
                if (query.text.isNotEmpty()) {
                    IconButton(onClick = { query.clearText() }) {
                        Icon(painterResource(R.drawable.ic_clear), stringResource(R.string.clear_search), Modifier.size(18.dp),
                            tint = colors.onSurfaceVariant)
                    }
                }
            }
            Surface(
                onClick = onOpenFilters,
                modifier = Modifier.width(Layout.touch).height(controlHeight),
                shape = Layout.field,
                color = colors.surfaceContainerHigh,
                border = BorderStroke(1.dp, colors.outlineVariant)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painterResource(R.drawable.ic_filters), stringResource(R.string.filters),
                        Modifier.size(20.dp), tint = colors.onSurfaceVariant
                    )
                }
            }
        }
        if (filters.values.any { it.isNotEmpty() }) BoxWithConstraints(Modifier.fillMaxWidth()) {
            val chipWidth = maxWidth
            Row(
                Modifier.fillMaxWidth().nestedScroll(HorizontalRowScroll).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Layout.inlineGap)
            ) {
                FilterSection.entries.forEach { section ->
                    val labels = stringArrayResource(section.labels)
                    filters[section].orEmpty().forEach { option ->
                        val label = labels[section.options.indexOf(option)]
                        val removeLabel = stringResource(R.string.filter_remove, label)
                        InputChip(
                            selected = true, onClick = { onRemove(section, option) },
                            modifier = Modifier.widthIn(max = chipWidth).semantics { contentDescription = removeLabel },
                            label = { Text(label, style = Type.caption, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = { Icon(painterResource(R.drawable.ic_clear), null, Modifier.size(16.dp)) },
                            colors = InputChipDefaults.inputChipColors(
                                selectedContainerColor = colors.primary,
                                selectedLabelColor = colors.onPrimary,
                                selectedTrailingIconColor = colors.onPrimary
                            )
                        )
                    }
                }
            }
        }
        if (filters[FilterSection.ExcludedAllergen].orEmpty().isNotEmpty()) {
            Text(stringResource(R.string.allergen_notice), style = Type.caption, color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = colors.outlineVariant.copy(alpha = dividerAlpha))
    }
}

@Composable
internal fun categoryLabel(category: String): String {
    val label = when (category) {
        "Beef" -> R.string.category_beef
        "Breakfast" -> R.string.category_breakfast
        "Chicken" -> R.string.category_chicken
        "Dessert" -> R.string.category_dessert
        "Goat" -> R.string.category_goat
        "Lamb" -> R.string.category_lamb
        "Miscellaneous" -> R.string.category_miscellaneous
        "Pasta" -> R.string.category_pasta
        "Pork" -> R.string.category_pork
        "Seafood" -> R.string.category_seafood
        "Side" -> R.string.category_side
        "Starter" -> R.string.category_starter
        "Vegan" -> R.string.category_vegan
        "Vegetarian" -> R.string.category_vegetarian
        else -> return category
    }
    return stringResource(label)
}
