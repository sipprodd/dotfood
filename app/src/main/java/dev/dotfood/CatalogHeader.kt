package dev.dotfood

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
    Column(Modifier.fillMaxWidth().background(colors.background)) {
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier.weight(1f)
                    .background(colors.surfaceContainerHigh, Layout.field)
                    .border(1.dp, if (focused) colors.onSurfaceVariant else colors.outlineVariant, Layout.field),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    query.edit { placeCursorAtEnd() }
                    if (searchFocus.requestFocus()) keyboard?.show()
                }) {
                    Icon(painterResource(R.drawable.ic_search), "Редактировать запрос", Modifier.size(20.dp),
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
                    }.semantics { contentDescription = "Поиск рецептов" },
                    textStyle = Type.body.copy(color = colors.onBackground),
                    cursorBrush = SolidColor(colors.onSurface),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    onKeyboardAction = { finishEditing() },
                    decorator = { field ->
                        Box(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .padding(end = if (query.text.isEmpty()) 16.dp else 0.dp, top = 8.dp, bottom = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            val showTail = !focused && query.text.isNotEmpty()
                            Box(Modifier.fillMaxWidth().alpha(if (showTail) 0f else 1f)) { field() }
                            if (query.text.isEmpty()) {
                                Text("Поиск рецептов", style = Type.body, color = colors.onSurfaceVariant)
                            } else if (showTail) {
                                Text(query.text.toString(), style = Type.body, color = colors.onBackground,
                                    maxLines = 1, overflow = TextOverflow.StartEllipsis)
                            }
                        }
                    }
                )
                if (query.text.isNotEmpty()) {
                    IconButton(onClick = { query.clearText() }) {
                        Icon(painterResource(R.drawable.ic_clear), "Очистить поиск", Modifier.size(18.dp),
                            tint = colors.onSurfaceVariant)
                    }
                }
            }
            Surface(
                onClick = onOpenFilters,
                modifier = Modifier.size(48.dp),
                shape = Layout.field,
                color = colors.surfaceContainerHigh,
                border = BorderStroke(1.dp, colors.outlineVariant)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painterResource(R.drawable.ic_filters), "Фильтры",
                        Modifier.size(20.dp), tint = colors.onSurfaceVariant
                    )
                }
            }
        }
        if (filters.values.any { it.isNotEmpty() }) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterSection.entries.forEach { section ->
                    filters[section].orEmpty().forEach { label ->
                        InputChip(
                            selected = true, onClick = { onRemove(section, label) },
                            modifier = Modifier.semantics { contentDescription = "Удалить фильтр $label" },
                            label = { Text(label, style = Type.caption) },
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
            Text(AllergenNotice, style = Type.caption, color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = colors.outlineVariant.copy(alpha = dividerAlpha))
    }
}

internal fun categoryLabel(category: String): String = when (category) {
    "Beef" -> "Говядина"
    "Breakfast" -> "Завтраки"
    "Chicken" -> "Курица"
    "Dessert" -> "Десерты"
    "Goat" -> "Козлятина"
    "Lamb" -> "Баранина"
    "Miscellaneous" -> "Разное"
    "Pasta" -> "Паста"
    "Pork" -> "Свинина"
    "Seafood" -> "Морепродукты"
    "Side" -> "Гарниры"
    "Starter" -> "Закуски"
    "Vegan" -> "Веганское"
    "Vegetarian" -> "Вегетарианское"
    else -> category
}
