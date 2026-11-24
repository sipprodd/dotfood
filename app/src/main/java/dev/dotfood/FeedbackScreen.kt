package dev.dotfood

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource

private enum class FeedbackCategory(val label: Int) {
    Bug(R.string.feedback_bug), Idea(R.string.feedback_idea), Other(R.string.feedback_other)
}

@Composable
internal fun FeedbackScreen() {
    val context = LocalContext.current
    var category by rememberSaveable { mutableStateOf(FeedbackCategory.Bug) }
    val categoryMenu = remember { MutableTransitionState(false) }
    val colors = MaterialTheme.colorScheme
    var message by rememberSaveable { mutableStateOf("") }
    var unavailableDraft by remember { mutableStateOf<Pair<String, String>?>(null) }

    val messageLabel = stringResource(R.string.feedback_message)
    val categoryName = stringResource(category.label)
    val resources = LocalResources.current

    fun openDraft(makeIntent: (subject: String, body: String) -> Intent) {
        val subject = resources.getString(R.string.feedback_email_subject, categoryName)
        val body = resources.getString(R.string.feedback_email_body, categoryName,
            BuildConfig.VERSION_NAME, message.trim())
        try {
            context.startActivity(makeIntent(subject, body))
        } catch (_: ActivityNotFoundException) {
            unavailableDraft = subject to body
        }
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = Layout.margin, vertical = Layout.gap),
        verticalArrangement = Arrangement.spacedBy(Layout.gap)
    ) {
        InfoScreenHeader(stringResource(R.string.feedback_title))
        Box(Modifier.fillMaxWidth()) {
            SettingsGroup {
                SettingsRow(
                    title = stringResource(R.string.feedback_category),
                    modifier = Modifier.clickable(role = Role.Button) { categoryMenu.targetState = true }
                ) {
                    Text(categoryName, style = panelBody, color = colors.onSurfaceVariant)
                    PanelIcon(R.drawable.ic_panel_chevron)
                }
            }
            SettingsMenu(categoryMenu) {
                FeedbackCategory.entries.forEachIndexed { index, option ->
                    if (index > 0) SettingsDivider()
                    SettingsRow(
                        title = stringResource(option.label),
                        modifier = Modifier.clickable(role = Role.Button) {
                            category = option
                            categoryMenu.targetState = false
                        }
                    ) {
                        if (category == option) Icon(painterResource(R.drawable.ic_panel_check), null,
                            Modifier.size(20.dp), tint = brandYellow)
                    }
                }
            }
        }
        BasicTextField(
            value = message,
            onValueChange = { message = it },
            modifier = Modifier.fillMaxWidth().height(128.dp)
                .background(colors.surfaceContainerHigh, Layout.field)
                .border(1.dp, colors.outlineVariant, Layout.field)
                .semantics { contentDescription = messageLabel },
            textStyle = panelBody.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.onSurface),
            decorationBox = { field ->
                Box(Modifier.fillMaxSize().padding(Layout.gap)) {
                    if (message.isEmpty()) Text(messageLabel, style = panelBody, color = colors.onSurfaceVariant)
                    field()
                }
            }
        )
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(Layout.inlineGap)) {
            FeedbackAction(
                label = stringResource(R.string.feedback_open_telegram),
                icon = R.drawable.ic_panel_telegram,
                background = Color(0xFF229ED9), foreground = Color.White,
                enabled = message.isNotBlank(), modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                openDraft { subject, body ->
                    val link = Uri.parse("tg://resolve").buildUpon()
                        .appendQueryParameter("domain", SupportContact.TELEGRAM_USERNAME)
                        .appendQueryParameter("text", "$subject\n\n$body")
                        .build()
                    Intent(Intent.ACTION_VIEW, link)
                }
            }
            FeedbackAction(
                label = stringResource(R.string.feedback_open_email),
                icon = R.drawable.ic_panel_email,
                background = Color.White, foreground = Color.Black,
                enabled = message.isNotBlank(), modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                openDraft { subject, body ->
                    val link = Uri.parse("mailto:${SupportContact.EMAIL}?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}")
                    Intent(Intent.ACTION_SENDTO, link)
                }
            }
        }
    }

    unavailableDraft?.let { (subject, body) ->
        AlertDialog(
            onDismissRequest = { unavailableDraft = null },
            title = { Text(stringResource(R.string.feedback_app_unavailable)) },
            text = { Text(stringResource(R.string.feedback_copy_hint)) },
            confirmButton = {
                TextButton(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(subject, "$subject\n\n$body"))
                    unavailableDraft = null
                }) { Text(stringResource(R.string.feedback_copy)) }
            },
            dismissButton = {
                TextButton(onClick = { unavailableDraft = null }) { Text(stringResource(R.string.feedback_close)) }
            }
        )
    }
}


@Composable
private fun FeedbackAction(
    label: String,
    icon: Int,
    background: Color,
    foreground: Color,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick, enabled = enabled,
        modifier = modifier,
        shape = Layout.field,
        color = if (enabled) background else lerp(background, colors.surface, .22f),
        contentColor = if (enabled) foreground else foreground.copy(alpha = .65f),
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Row(
            Modifier.heightIn(min = 50.dp).padding(horizontal = Layout.inlineGap, vertical = Layout.grid),
            horizontalArrangement = Arrangement.spacedBy(Layout.grid, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
            Text(label, style = panelSecondary, textAlign = TextAlign.Center)
        }
    }
}
