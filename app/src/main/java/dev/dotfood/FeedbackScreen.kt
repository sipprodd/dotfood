package dev.dotfood

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource

private enum class FeedbackCategory(val label: Int) {
    Bug(R.string.feedback_bug), Idea(R.string.feedback_idea), Other(R.string.feedback_other)
}

@Composable
internal fun FeedbackScreen(back: () -> Unit) {
    val context = LocalContext.current
    val recipient = SupportContact.EMAIL.trim().takeIf { it.contains('@') }
    var category by rememberSaveable { mutableStateOf(FeedbackCategory.Bug) }
    var message by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf(false) }
    var noMailApp by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val categoryName = stringResource(category.label)
    val subject = stringResource(R.string.feedback_email_subject, categoryName)
    val body = stringResource(R.string.feedback_email_body, categoryName, BuildConfig.VERSION_NAME, message.trim())

    fun copyMessage() {
        if (message.isBlank()) { error = true; return }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("dotfood feedback", "$subject\n\n$body"))
        copied = true
        noMailApp = false
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = Layout.margin, vertical = Layout.gap),
        verticalArrangement = Arrangement.spacedBy(Layout.gap)) {
        InfoScreenHeader(stringResource(R.string.feedback_title), back)
        Text(stringResource(R.string.feedback_category), style = Type.section)
        FeedbackCategory.entries.forEach { option ->
            Row(Modifier.fillMaxWidth().heightIn(min = Layout.touch),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                RadioButton(selected = category == option, onClick = { category = option })
                TextButton(onClick = { category = option }) { Text(stringResource(option.label)) }
            }
        }
        OutlinedTextField(
            value = message,
            onValueChange = { message = it; error = false; copied = false },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.feedback_message)) },
            minLines = 5,
            isError = error,
            supportingText = if (error) { { Text(stringResource(R.string.feedback_empty)) } } else null
        )
        Button(onClick = {
            if (message.isBlank()) { error = true; return@Button }
            recipient?.let { address ->
                val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", address, null)).apply {
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, body)
                }
                try { context.startActivity(intent) }
                catch (_: ActivityNotFoundException) { noMailApp = true }
            }
        }, enabled = recipient != null) { Text(stringResource(R.string.feedback_send)) }
        if (recipient == null) {
            Text(stringResource(R.string.feedback_address_missing), style = Type.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = ::copyMessage) { Text(stringResource(R.string.feedback_copy)) }
        }
        if (copied) Text(stringResource(R.string.feedback_copied), style = Type.caption)
    }

    if (noMailApp) AlertDialog(
        onDismissRequest = { noMailApp = false },
        title = { Text(stringResource(R.string.feedback_no_mail_title)) },
        text = { Text(stringResource(R.string.feedback_no_mail_message)) },
        confirmButton = { TextButton(onClick = ::copyMessage) { Text(stringResource(R.string.feedback_copy)) } },
        dismissButton = { TextButton(onClick = { noMailApp = false }) {
            Text(stringResource(R.string.settings_back))
        } }
    )
}
