package dev.dotfood

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

internal enum class SettingsPanel(val label: Int, val icon: Int) {
    Theme(R.string.settings_theme, R.drawable.ic_panel_appearance),
    Faq(R.string.settings_faq, R.drawable.ic_panel_faq),
    Feedback(R.string.feedback_title, R.drawable.ic_panel_feedback),
    About(R.string.settings_about, R.drawable.ic_panel_about)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsSheet(panel: SettingsPanel, model: SettingsViewModel, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colors.surface,
        contentColor = colors.onSurface
    ) {
        when (panel) {
            SettingsPanel.Theme -> ThemeOptions(model)
            SettingsPanel.Faq -> FaqScreen()
            SettingsPanel.Feedback -> FeedbackScreen()
            SettingsPanel.About -> AboutScreen()
        }
    }
}

@Composable
private fun ThemeOptions(model: SettingsViewModel) {
    val theme by model.theme.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = Layout.margin, vertical = Layout.gap),
        verticalArrangement = Arrangement.spacedBy(Layout.gap)
    ) {
        InfoScreenHeader(stringResource(R.string.settings_theme))
        SettingsGroup {
            Column(Modifier.selectableGroup()) {
                AppTheme.entries.forEachIndexed { index, option ->
                    val (label, icon) = when (option) {
                        AppTheme.System -> R.string.settings_theme_system to R.drawable.ic_panel_system
                        AppTheme.Light -> R.string.settings_theme_light to R.drawable.ic_panel_light
                        AppTheme.Dark -> R.string.settings_theme_dark to R.drawable.ic_panel_dark
                    }
                    if (index > 0) SettingsDivider()
                    SettingsRow(
                        title = stringResource(label),
                        modifier = Modifier.selectable(
                            selected = theme == option, role = Role.RadioButton,
                            onClick = { model.setTheme(option) }
                        ),
                        icon = icon
                    ) {
                        if (theme == option) Icon(painterResource(R.drawable.ic_panel_check), null,
                            Modifier.size(20.dp), tint = brandYellow)
                    }
                }
            }
        }
    }
}
