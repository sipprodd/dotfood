package dev.dotfood

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
internal fun TranslationOffer(onAccept: () -> Unit, onDismiss: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Layout.margin, vertical = Layout.grid),
        shape = Layout.card,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            Modifier.padding(Layout.gap),
            verticalArrangement = Arrangement.spacedBy(Layout.grid)
        ) {
            Text(stringResource(R.string.translation_offer_title), style = Type.card)
            Text(stringResource(R.string.translation_offer_message), style = Type.caption)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Layout.grid)) {
                TextButton(onClick = onAccept) { Text(stringResource(R.string.translation_download)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.translation_later)) }
            }
        }
    }
}

@Composable
internal fun RecipeTranslationButton(
    model: TranslationModelState,
    translating: Boolean,
    translated: Boolean,
    onClick: () -> Unit
) {
    val working = translating || model == TranslationModelState.Downloading
    val label = when {
        translating -> R.string.translation_working
        model == TranslationModelState.Downloading -> R.string.translation_downloading
        translated -> R.string.translation_original
        model == TranslationModelState.Ready -> R.string.translation_translate
        else -> R.string.translation_download
    }
    TextButton(onClick = onClick, enabled = !working && model != TranslationModelState.Checking) {
        if (working) {
            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(Layout.grid))
        }
        Text(stringResource(label))
    }
}

@Composable
internal fun TranslationAttribution() {
    Column(verticalArrangement = Arrangement.spacedBy(Layout.grid), horizontalAlignment = Alignment.Start) {
        Image(
            painterResource(R.drawable.google_translation_attribution),
            contentDescription = stringResource(R.string.translation_attribution)
        )
        Text(
            stringResource(R.string.translation_description),
            style = Type.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun TranslationDownloadDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.translation_download)) },
        text = { Text(stringResource(R.string.translation_confirmation)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.translation_download)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.translation_later)) }
        }
    )
}
