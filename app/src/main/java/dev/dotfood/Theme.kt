package dev.dotfood

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Layout {
    val grid = 4.dp
    val inlineGap = 8.dp
    val gap = 12.dp
    val margin = 20.dp
    val touch = 48.dp
    val card = RoundedCornerShape(20.dp)
    val field = RoundedCornerShape(16.dp)
    val navigation = RoundedCornerShape(28.dp)
}

object Motion {
    const val select = 160
    const val screen = 200
    const val language = 220
}

internal enum class AppTheme { System, Light, Dark }

private fun type(size: Int, leading: Int, weight: FontWeight) = TextStyle(
    fontFamily = FontFamily.SansSerif, fontSize = size.sp,
    lineHeight = leading.sp, fontWeight = weight
)

object Type {
    val brand = type(34, 40, FontWeight.Bold).copy(letterSpacing = (-1.6).sp)
    val display = type(42, 48, FontWeight.ExtraBold).copy(letterSpacing = (-1.5).sp)
    val section = type(22, 28, FontWeight.Bold)
    val card = type(17, 24, FontWeight.SemiBold)
    val body = type(15, 22, FontWeight.Normal)
    val caption = type(12, 16, FontWeight.Medium)
}

private val darkAccent = Color(0xFFF2CE49)
private val lightAccent = Color(0xFF277A48)
private val charcoal = Color(0xFF0C0C0C)
private val ink = Color(0xFF171717)
private val paper = Color(0xFFF7F7F5)
private val dark = darkColorScheme(
    background = charcoal, surface = ink, surfaceContainerHigh = Color(0xFF232323),
    onBackground = paper, onSurface = paper, onSurfaceVariant = Color(0xFFA7A7A3),
    primary = darkAccent, onPrimary = ink, outlineVariant = Color(0xFF343434)
)
private val light = lightColorScheme(
    background = paper, surface = Color.White, surfaceContainerHigh = Color(0xFFF0EFE9),
    onBackground = charcoal, onSurface = charcoal, onSurfaceVariant = Color(0xFF605F59),
    primary = lightAccent, onPrimary = Color.White, outlineVariant = Color(0xFFDAD8CF)
)

@Composable
internal fun DotfoodTheme(theme: AppTheme = AppTheme.System, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = when (theme) {
            AppTheme.System -> if (isSystemInDarkTheme()) dark else light
            AppTheme.Light -> light
            AppTheme.Dark -> dark
        },
        typography = Typography(
            headlineLarge = Type.brand, displayMedium = Type.display, titleLarge = Type.section,
            titleMedium = Type.card, bodyMedium = Type.body, labelMedium = Type.caption
        ), content = content
    )
}
