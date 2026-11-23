package dev.dotfood

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.TransformOrigin
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

private const val INTRO_END = 1850
private const val HERO_START = 1300
private const val HERO_END = 1750
private const val COLOR_START = 1200
private const val COLOR_END = 1600
private const val START_SCALE = 1.55f
private val splashYellow = Color(0xFFF2CE49)

internal class MotionIntro(enabled: Boolean) {
    val clock = Animatable(if (enabled) 0f else INTRO_END.toFloat())
    var complete by mutableStateOf(!enabled)
        private set
    var target by mutableStateOf<Rect?>(null)
        private set
    var root by mutableStateOf<Rect?>(null)
        private set
    var markSize by mutableStateOf(IntSize.Zero)
        private set

    val measured: Boolean get() = target != null && root != null && markSize != IntSize.Zero

    fun setTarget(value: Rect) { if (target != value) target = value }
    fun setRoot(value: Rect) { if (root != value) root = value }
    fun setMarkSize(value: IntSize) { if (markSize != value) markSize = value }

    suspend fun play() {
        if (complete) return
        try {
            clock.animateTo(INTRO_END.toFloat(), tween(INTRO_END, easing = LinearEasing))
        } finally {
            complete = true
        }
    }

    suspend fun skip() {
        if (complete) return
        clock.snapTo(INTRO_END.toFloat())
        complete = true
    }
}

internal fun Float.introPhase(start: Int, end: Int): Float =
    ((this - start) / (end - start)).coerceIn(0f, 1f)

internal fun Modifier.introReveal(
    intro: MotionIntro,
    start: Int,
    end: Int,
    riseDp: Float = 0f
): Modifier = graphicsLayer {
    val progress = intro.clock.value.introPhase(start, end)
    alpha = progress
    translationY = (1f - progress) * riseDp * density
}

@Composable
internal fun BrandMark(modifier: Modifier = Modifier, intro: MotionIntro? = null, overlay: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val name = stringResource(R.string.app_name)
    Row(modifier.clearAndSetSemantics { contentDescription = name },
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        name.forEachIndexed { index, letter ->
            val letterModifier = if (overlay && intro != null) Modifier.graphicsLayer {
                val progress = intro.clock.value.introPhase(index * 75, 1050 + index * 8)
                alpha = progress
                translationY = (1f - progress) * 22.dp.toPx()
            } else Modifier
            if (overlay && intro != null) {
                Box(letterModifier) {
                    Text(letter.toString(), Modifier.graphicsLayer {
                        alpha = 1f - intro.clock.value.introPhase(COLOR_START, COLOR_END)
                    }, style = Type.brand, color = Color.White)
                    Text(letter.toString(), Modifier.graphicsLayer {
                        alpha = intro.clock.value.introPhase(COLOR_START, COLOR_END)
                    }, style = Type.brand, color = colors.onBackground)
                }
            } else {
                Text(letter.toString(), letterModifier, style = Type.brand, color = colors.onBackground)
            }
        }
        Spacer(Modifier.width(Layout.grid))
        if (overlay && intro != null) {
            Box(Modifier.size(8.dp).graphicsLayer {
                val time = intro.clock.value
                alpha = time.introPhase(1100, 1130)
                val pulse = if (time < 1200f) {
                    .7f + .5f * time.introPhase(1100, 1200)
                } else {
                    1.2f - .2f * time.introPhase(1200, 1300)
                }
                scaleX = pulse
                scaleY = pulse
            }) {
                Box(Modifier.fillMaxSize().graphicsLayer {
                    alpha = 1f - intro.clock.value.introPhase(COLOR_START, COLOR_END)
                }.background(splashYellow, CircleShape))
                Box(Modifier.fillMaxSize().graphicsLayer {
                    alpha = intro.clock.value.introPhase(COLOR_START, COLOR_END)
                }.background(colors.primary, CircleShape))
            }
        } else {
            Box(Modifier.size(8.dp).background(colors.primary, CircleShape))
        }
    }
}

@Composable
internal fun MotionIntroOverlay(intro: MotionIntro) {
    Box(Modifier.fillMaxSize().onGloballyPositioned { intro.setRoot(it.boundsInWindow()) }
        .clearAndSetSemantics { }) {
        Box(Modifier.matchParentSize().graphicsLayer {
            alpha = 1f - intro.clock.value.introPhase(1100, 1550)
        }.background(Color.Black))
        BrandMark(
            Modifier.onGloballyPositioned { intro.setMarkSize(it.size) }.graphicsLayer {
                val root = intro.root
                val target = intro.target
                val size = intro.markSize
                if (root != null && size != IntSize.Zero) {
                    val hero = FastOutSlowInEasing.transform(intro.clock.value.introPhase(HERO_START, HERO_END))
                    val startX = (root.width - size.width * START_SCALE) / 2f
                    val startY = (root.height - size.height * START_SCALE) / 2f
                    val endX = if (target == null) startX else target.left - root.left
                    val endY = if (target == null) startY else target.top - root.top
                    translationX = startX + (endX - startX) * hero
                    translationY = startY + (endY - startY) * hero
                    scaleX = START_SCALE + (1f - START_SCALE) * hero
                    scaleY = scaleX
                    transformOrigin = TransformOrigin(0f, 0f)
                }
            }, intro = intro, overlay = true
        )
    }
}
