package dev.dotfood

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

@Composable
internal fun UnreadableFavorite(enabled: Boolean, remove: () -> Unit) {
    Column {
        Text(stringResource(R.string.unreadable_favorite), style = Type.body, color = MaterialTheme.colorScheme.onSurface)
        TextButton(onClick = remove, enabled = enabled) {
            Text(stringResource(R.string.delete_favorite))
        }
    }
}
