package dev.dotfood

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val questions = listOf(
    R.string.faq_translation_question to R.string.faq_translation_answer,
    R.string.faq_offline_question to R.string.faq_offline_answer,
    R.string.faq_crafting_question to R.string.faq_crafting_answer,
    R.string.faq_favorites_question to R.string.faq_favorites_answer,
    R.string.faq_accuracy_question to R.string.faq_accuracy_answer,
    R.string.faq_allergens_question to R.string.faq_allergens_answer,
    R.string.faq_missing_question to R.string.faq_missing_answer
)

@Composable
internal fun FaqScreen(back: () -> Unit) {
    var expandedMask by rememberSaveable { mutableIntStateOf(0) }
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Layout.margin, vertical = Layout.gap),
        verticalArrangement = Arrangement.spacedBy(Layout.gap)
    ) {
        item { InfoScreenHeader(stringResource(R.string.faq_title), back) }
        itemsIndexed(questions) { index, (question, answer) ->
            val expanded = expandedMask and (1 shl index) != 0
            val state = stringResource(if (expanded) R.string.faq_expanded else R.string.faq_collapsed)
            Surface(shape = Layout.card, color = colors.surface,
                border = BorderStroke(1.dp, colors.outlineVariant)) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().clickable { expandedMask = expandedMask xor (1 shl index) }
                            .semantics { stateDescription = state }
                            .padding(Layout.gap),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Layout.inlineGap)
                    ) {
                        Text(stringResource(question), Modifier.weight(1f), style = Type.card,
                            color = colors.onSurface)
                        Text(if (expanded) "−" else "+", style = Type.section, color = colors.primary)
                    }
                    AnimatedVisibility(
                        visible = expanded,
                        enter = expandVertically(tween(220)) + fadeIn(tween(220)),
                        exit = shrinkVertically(tween(220)) + fadeOut(tween(220))
                    ) {
                        Text(stringResource(answer), Modifier.padding(start = Layout.gap,
                            end = Layout.gap, bottom = Layout.gap), style = Type.body,
                            color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
