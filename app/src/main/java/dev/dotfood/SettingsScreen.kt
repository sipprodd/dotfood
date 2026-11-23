package dev.dotfood

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun SettingsScreen(
    back: () -> Unit,
    openFaq: () -> Unit,
    openFeedback: () -> Unit,
    openAbout: () -> Unit,
    model: RecipeTranslationViewModel
) {
    val colors = MaterialTheme.colorScheme
    val enabled by model.enabled.collectAsStateWithLifecycle()
    val modelState by model.model.collectAsStateWithLifecycle()
    val downloadState by model.downloadState.collectAsStateWithLifecycle()
    val theme by model.theme.collectAsStateWithLifecycle()
    var visualRussian by remember { mutableStateOf(false) }
    var confirmDownload by remember { mutableStateOf(false) }
    var awaitingDownload by remember { mutableStateOf(false) }

    LaunchedEffect(enabled, modelState, downloadState, confirmDownload, awaitingDownload) {
        when {
            awaitingDownload && downloadState == TranslationDownloadState.Succeeded -> {
                awaitingDownload = false
                visualRussian = enabled && modelState == TranslationModelState.Ready
            }
            awaitingDownload && downloadState == TranslationDownloadState.Failed -> {
                awaitingDownload = false
                visualRussian = false
            }
            !awaitingDownload && !confirmDownload -> visualRussian = enabled && modelState == TranslationModelState.Ready
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = Layout.margin, vertical = Layout.gap),
        verticalArrangement = Arrangement.spacedBy(Layout.margin)
    ) {
        TextButton(onClick = back) { Text(stringResource(R.string.settings_back)) }
        Text(stringResource(R.string.settings_title), Modifier.semantics { heading() },
            style = Type.display, color = colors.onBackground)

        Column(verticalArrangement = Arrangement.spacedBy(Layout.gap)) {
            Text(stringResource(R.string.settings_recipe_language), style = Type.section)
            Text(stringResource(R.string.settings_recipe_language_hint),
                style = Type.caption, color = colors.onSurfaceVariant)
            Surface(shape = Layout.navigation, color = colors.surface,
                border = BorderStroke(1.dp, colors.outlineVariant)) {
                BoxWithConstraints(Modifier.fillMaxWidth().height(52.dp)) {
                    val half = maxWidth / 2
                    val offset by animateDpAsState(
                        if (visualRussian) half else 0.dp,
                        tween(Motion.language), label = "Recipe language"
                    )
                    Box(Modifier.offset(x = offset).width(half).fillMaxHeight().padding(4.dp)
                        .clip(CircleShape).background(colors.primary))
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).fillMaxHeight().clickable(enabled = !awaitingDownload &&
                            modelState != TranslationModelState.Downloading) {
                            confirmDownload = false
                            visualRussian = false
                            model.setRecipeLanguage(false)
                        }, contentAlignment = Alignment.Center) {
                            Text("EN", color = if (!visualRussian) colors.onPrimary else colors.onSurface)
                        }
                        Box(Modifier.weight(1f).fillMaxHeight().clickable(enabled = !awaitingDownload &&
                            modelState != TranslationModelState.Downloading &&
                            modelState != TranslationModelState.Checking) {
                            visualRussian = true
                            if (modelState == TranslationModelState.Ready) model.setRecipeLanguage(true)
                            else confirmDownload = true
                        }, contentAlignment = Alignment.Center) {
                            Text("RU", color = if (visualRussian) colors.onPrimary else colors.onSurface)
                        }
                    }
                }
            }
            if (awaitingDownload || modelState == TranslationModelState.Downloading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(R.string.translation_downloading), style = Type.caption)
            }
        }

        HorizontalDivider(color = colors.outlineVariant)
        Column(verticalArrangement = Arrangement.spacedBy(Layout.grid)) {
            Text(stringResource(R.string.settings_theme), style = Type.section)
            AppTheme.entries.forEach { option ->
                Row(Modifier.fillMaxWidth().heightIn(min = Layout.touch)
                    .clickable { model.setTheme(option) }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = theme == option, onClick = { model.setTheme(option) })
                    Text(stringResource(when (option) {
                        AppTheme.System -> R.string.settings_theme_system
                        AppTheme.Light -> R.string.settings_theme_light
                        AppTheme.Dark -> R.string.settings_theme_dark
                    }), style = Type.body)
                }
            }
        }

        HorizontalDivider(color = colors.outlineVariant)
        Text(stringResource(R.string.settings_help), style = Type.section)
        SettingsLink(R.string.faq_title, openFaq)
        SettingsLink(R.string.feedback_title, openFeedback)
        HorizontalDivider(color = colors.outlineVariant)
        SettingsLink(R.string.settings_about, openAbout)
    }

    if (confirmDownload) TranslationDownloadDialog(
        onConfirm = {
            confirmDownload = false
            awaitingDownload = true
            model.download()
        },
        onDismiss = {
            confirmDownload = false
            visualRussian = false
        }
    )
}

@Composable
private fun SettingsLink(label: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = Layout.touch).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f), style = Type.body)
        Text("›", style = Type.section, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
