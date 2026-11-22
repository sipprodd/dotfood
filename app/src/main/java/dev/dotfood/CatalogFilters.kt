package dev.dotfood

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.dotfood.data.RecipeFilters
import dev.dotfood.data.ExcludedAllergen

internal enum class FilterSection(val title: String, val options: List<String>) {
    DishType("Тип блюда", listOf(
        "Говядина", "Курица", "Рыба и морепродукты", "Паста", "Завтраки",
        "Закуски", "Гарниры", "Десерты", "Вегетарианские блюда"
    )),
    Cuisine("Кухня мира", listOf(
        "Итальянская", "Японская", "Индийская", "Мексиканская",
        "Французская", "Китайская", "Тайская", "Греческая"
    )),
    Ingredient("Ингредиенты", listOf(
        "Куриная грудка", "Рис", "Картофель", "Помидоры",
        "Чеснок", "Лук", "Нут", "Шампиньоны"
    )),
    ExcludedAllergen("Аллергены", dev.dotfood.data.ExcludedAllergen.entries.map { it.label })
}

internal typealias FilterSelection = Map<FilterSection, List<String>>

internal fun FilterSelection.excludedAllergens(): Set<ExcludedAllergen> =
    ExcludedAllergen.entries.filter { it.label in this[FilterSection.ExcludedAllergen].orEmpty() }.toSet()

internal fun FilterSelection.recipeFilters(): RecipeFilters = RecipeFilters(
    categories = valuesFor(FilterSection.DishType,
        "Beef", "Chicken", "Seafood", "Pasta", "Breakfast", "Starter", "Side", "Dessert", "Vegetarian"),
    cuisines = valuesFor(FilterSection.Cuisine,
        "Italian", "Japanese", "Indian", "Mexican", "French", "Chinese", "Thai", "Greek"),
    ingredients = valuesFor(FilterSection.Ingredient,
        "Chicken Breast", "Rice", "Potatoes", "Tomatoes", "Garlic", "Onion", "Chickpeas", "Mushrooms")
)

private fun FilterSelection.valuesFor(section: FilterSection, vararg values: String): Set<String> =
    section.options.zip(values).filter { (label, _) -> label in this[section].orEmpty() }
        .map { (_, value) -> value }.toSet()

internal const val AllergenNotice =
    "Данные об аллергенах могут быть неполными, проверяйте состав самостоятельно."

internal val FilterSelectionSaver = mapSaver<FilterSelection>(
    save = { selection -> selection.entries.associate { it.key.name to ArrayList(it.value) } },
    restore = { saved ->
        FilterSection.entries.mapNotNull { section ->
            val choices = (saved[section.name] as? List<*>)?.filterIsInstance<String>()
            choices?.let { section to it }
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
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.onSurface
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Layout.margin)) {
            Text("Фильтры", style = Type.section)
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
                    Text("Сбросить", color = colors.onSurface)
                }
                Button(onClick = { onApply(draft) }, modifier = Modifier.weight(1f)) {
                    Text("Применить")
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

    val chips: @Composable () -> Unit = {
        section.options.forEach { label ->
            FilterChip(
                selected = label in selected,
                onClick = { onToggle(label) },
                shape = CircleShape,
                label = { Text(label, style = Type.caption) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.primary,
                    selectedLabelColor = colors.onPrimary
                )
            )
        }
    }

    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(section.title, Modifier.weight(1f), style = Type.card)
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Свернуть" else "Показать", style = Type.caption, color = colors.onSurface)
            }
        }
        if (expanded) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
        } else {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(horizontalScroll),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) { chips() }
        }
    }
}
