package dev.dotfood

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

@Composable
internal fun UnreadableFavorite(id: String, enabled: Boolean, remove: () -> Unit) {
    Column {
        Text(stringResource(R.string.unreadable_favorite, id), style = Type.body)
        TextButton(onClick = remove, enabled = enabled) {
            Text(stringResource(R.string.delete_favorite))
        }
    }
}
