package dev.dotfood

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp

internal val brandYellow = Color(0xFFF2CE49)

@Composable
internal fun BrandMark(
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onBackground,
    dotColor: Color = brandYellow
) {
    val name = stringResource(R.string.app_name)
    Row(
        modifier.clearAndSetSemantics { contentDescription = name },
        verticalAlignment = Alignment.CenterVertically
    ) {
        name.forEach { letter ->
            Text(letter.toString(), style = Type.brand, color = textColor)
        }
        Spacer(Modifier.width(Layout.grid))
        Box(Modifier.size(8.dp).background(dotColor, CircleShape))
    }
}
