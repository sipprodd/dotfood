package dev.dotfood

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

@Composable
internal fun AboutScreen(back: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = Layout.margin, vertical = Layout.gap),
        verticalArrangement = Arrangement.spacedBy(Layout.margin)) {
        InfoScreenHeader(stringResource(R.string.settings_about), back)
        BrandHeader(Modifier.fillMaxWidth())
        Text(stringResource(R.string.about_tagline), style = Type.section, color = colors.onBackground)
        Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
            style = Type.caption, color = colors.onSurfaceVariant)
        Text(stringResource(R.string.about_description), style = Type.body, color = colors.onSurface)
        HorizontalDivider(color = colors.outlineVariant)
        Text(stringResource(R.string.about_sources), style = Type.section, color = colors.onBackground)
        Text(stringResource(R.string.about_mealdb), style = Type.body, color = colors.onSurface)
        Text(stringResource(R.string.about_mlkit), style = Type.body, color = colors.onSurface)
        HorizontalDivider(color = colors.outlineVariant)
        Text(stringResource(R.string.about_licenses), style = Type.section, color = colors.onBackground)
        Text(stringResource(R.string.about_acknowledgments), style = Type.body, color = colors.onSurfaceVariant)
    }
}
