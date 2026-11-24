package dev.dotfood

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

@Composable
internal fun InfoScreenHeader(
    title: String,
    style: TextStyle = Type.section.copy(fontSize = 26.sp, lineHeight = 32.sp)
) {
    Text(title, Modifier.semantics { heading() }, style = style,
        color = MaterialTheme.colorScheme.onBackground)
}
