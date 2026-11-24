package dev.dotfood

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.dotfood.data.RecipeFilters
import dev.dotfood.data.ExcludedAllergen

internal enum class FilterSection(
    val title: Int,
    val labels: Int,
    val options: List<String>,
    private val previousKeys: List<String>
) {
    DishType(R.string.dish_type, R.array.dish_options,
        listOf("Beef", "Chicken", "Seafood", "Pasta", "Breakfast", "Starter", "Side", "Dessert", "Vegetarian"),
        listOf("Говядина", "Курица", "Рыба и морепродукты", "Паста", "Завтраки",
            "Закуски", "Гарниры", "Десерты", "Вегетарианские блюда")),
    Cuisine(R.string.cuisine, R.array.cuisine_options,
        listOf("Italian", "Japanese", "Indian", "Mexican", "French", "Chinese", "Thai", "Greek"),
        listOf("Итальянская", "Японская", "Индийская", "Мексиканская",
            "Французская", "Китайская", "Тайская", "Греческая")),
    Ingredient(R.string.ingredients, R.array.ingredient_options,
        listOf("Chicken Breast", "Rice", "Potatoes", "Tomatoes", "Garlic", "Onion", "Chickpeas", "Mushrooms"),
        listOf("Куриная грудка", "Рис", "Картофель", "Помидоры",
            "Чеснок", "Лук", "Нут", "Шампиньоны")),
    ExcludedAllergen(R.string.allergens, R.array.allergen_options,
        dev.dotfood.data.ExcludedAllergen.entries.map { it.name },
        listOf("Без молока и молочных продуктов", "Без яиц", "Без рыбы", "Без ракообразных",
            "Без моллюсков", "Без арахиса", "Без древесных орехов", "Без сои", "Без пшеницы", "Без кунжута"));

    // Older saved selections used Russian display labels as keys.
    fun restoreOptions(saved: List<String>): List<String> = saved.mapNotNull { key ->
        options.getOrNull(previousKeys.indexOf(key)) ?: key.takeIf { it in options }
    }.distinct()
}

internal typealias FilterSelection = Map<FilterSection, List<String>>

internal fun FilterSelection.excludedAllergens(): Set<ExcludedAllergen> =
    ExcludedAllergen.entries.filter { it.name in this[FilterSection.ExcludedAllergen].orEmpty() }.toSet()

internal fun FilterSelection.recipeFilters(): RecipeFilters = RecipeFilters(
    categories = this[FilterSection.DishType].orEmpty().toSet(),
    cuisines = this[FilterSection.Cuisine].orEmpty().toSet(),
    ingredients = this[FilterSection.Ingredient].orEmpty().toSet()
)

internal val FilterSelectionSaver = mapSaver<FilterSelection>(
    save = { selection -> selection.entries.associate { it.key.name to ArrayList(it.value) } },
    restore = { saved ->
        FilterSection.entries.mapNotNull { section ->
            val choices = (saved[section.name] as? List<*>)?.filterIsInstance<String>()
            choices?.let(section::restoreOptions)?.takeIf { it.isNotEmpty() }?.let { section to it }
        }.toMap()
    }
)

internal fun FilterSelection.toggle(section: FilterSection, label: String): FilterSelection {
    val choices = this[section].orEmpty()
    val updated = if (label in choices) choices - label else choices + label
    return if (updated.isEmpty()) this - section else this + (section to updated)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogFilterSheet(
    applied: FilterSelection,
    onDismiss: () -> Unit,
    onApply: (FilterSelection) -> Unit
) {
    var draft by rememberSaveable(stateSaver = FilterSelectionSaver) { mutableStateOf(applied) }
    val colors = MaterialTheme.colorScheme
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var applying by remember { mutableStateOf<FilterSelection?>(null) }
    var closed by remember { mutableStateOf(false) }

    fun finishClose() {
        if (closed) return
        closed = true
        val selection = applying
        if (selection == null) onDismiss() else onApply(selection)
    }

    ModalBottomSheet(
        onDismissRequest = ::finishClose,
        sheetState = sheet,
        containerColor = colors.surface,
        contentColor = colors.onSurface
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Layout.margin)) {
            Text(stringResource(R.string.filters), Modifier.semantics { heading() }, style = Type.section)
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                    .padding(vertical = Layout.gap),
                verticalArrangement = Arrangement.spacedBy(Layout.gap)
            ) {
                FilterSection.entries.forEach { section ->
                    key(section) {
                        FilterGroup(section, draft[section].orEmpty()) { draft = draft.toggle(section, it) }
                    }
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
            Row(
                Modifier.fillMaxWidth().padding(vertical = Layout.gap),
                horizontalArrangement = Arrangement.spacedBy(Layout.gap)
            ) {
                OutlinedButton(onClick = { draft = emptyMap() }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.reset), color = colors.onSurface)
                }
                Button(
                    enabled = applying == null,
                    onClick = {
                        applying = draft
                        scope.launch {
                            try {
                                sheet.hide()
                                finishClose()
                            } finally {
                                if (!closed && sheet.isVisible) applying = null
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.apply_filters))
                }
            }
        }
    }
}

@Composable
private fun FilterGroup(section: FilterSection, selected: List<String>, onToggle: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val horizontalScroll = rememberScrollState()
    val colors = MaterialTheme.colorScheme

    val labels = stringArrayResource(section.labels)
    BoxWithConstraints {
        val chipWidth = maxWidth
        val chips: @Composable () -> Unit = {
            section.options.forEachIndexed { index, option ->
                FilterChip(
                    selected = option in selected,
                    onClick = { onToggle(option) },
                    modifier = Modifier.widthIn(max = chipWidth),
                    shape = CircleShape,
                    label = { Text(labels[index], style = Type.caption) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primary,
                        selectedLabelColor = colors.onPrimary
                    )
                )
            }
        }

        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Layout.grid)) {
                Text(stringResource(section.title), Modifier.weight(1f).semantics { heading() }, style = Type.card)
                TextButton(onClick = { expanded = !expanded },
                    modifier = Modifier.widthIn(max = chipWidth * 0.48f).heightIn(min = Layout.touch)) {
                    Text(stringResource(if (expanded) R.string.collapse_filters else R.string.show_filters),
                        style = Type.caption, color = colors.onSurface)
                }
            }
            if (expanded) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Layout.inlineGap)) { chips() }
            } else {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(horizontalScroll),
                    horizontalArrangement = Arrangement.spacedBy(Layout.inlineGap)
                ) { chips() }
            }
        }
    }
}
