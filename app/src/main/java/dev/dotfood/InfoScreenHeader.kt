package dev.dotfood

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

@Composable
internal fun InfoScreenHeader(title: String, back: () -> Unit) {
    Column {
        TextButton(onClick = back) { Text(stringResource(R.string.settings_back)) }
        Text(title, Modifier.semantics { heading() }, style = Type.display,
            color = MaterialTheme.colorScheme.onBackground)
    }
}
