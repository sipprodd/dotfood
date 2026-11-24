package dev.dotfood

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun AboutScreen() {
    val colors = MaterialTheme.colorScheme
    var licensesOpen by rememberSaveable { mutableStateOf(false) }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = Layout.margin, vertical = Layout.gap),
        verticalArrangement = Arrangement.spacedBy(Layout.gap),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.fillMaxWidth()) { InfoScreenHeader(stringResource(R.string.settings_about)) }
        Column(verticalArrangement = Arrangement.spacedBy(Layout.inlineGap)) {
            LogoSample(background = Color.Black, foreground = Color.White)
            LogoSample(background = Color.White, foreground = Color.Black)
        }
        Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
            style = panelSecondary, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)

        SettingsGroup {
            Column(Modifier.animateContentSize()) {
                SettingsRow(stringResource(R.string.about_mealdb), icon = R.drawable.ic_panel_about)
                SettingsDivider()
                SettingsRow(
                    title = stringResource(R.string.about_licenses),
                    modifier = Modifier.clickable(role = Role.Button) { licensesOpen = !licensesOpen }
                ) {
                    PanelIcon(R.drawable.ic_panel_chevron,
                        Modifier.rotate(if (licensesOpen) 180f else 0f))
                }
                if (licensesOpen) {
                    Text(stringResource(R.string.about_license_details),
                        Modifier.padding(start = Layout.gap, end = Layout.gap, bottom = Layout.gap),
                        style = panelSecondary, color = colors.onSurfaceVariant)
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.about_author), style = panelSecondary,
                color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            Text(stringResource(R.string.about_location), style = panelSecondary.copy(fontSize = 13.sp),
                color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun LogoSample(background: Color, foreground: Color) {
    Surface(Modifier.fillMaxWidth().height(112.dp), shape = Layout.field, color = background) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            BrandMark(textColor = foreground, dotColor = brandYellow)
        }
    }
}
