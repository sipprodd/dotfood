package dev.dotfood

import android.animation.ValueAnimator
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val translation: RecipeTranslationViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val theme by translation.theme.collectAsStateWithLifecycle()
            DotfoodTheme(theme) {
                DotfoodApp(introEnabled = savedInstanceState == null && ValueAnimator.areAnimatorsEnabled())
            }
        }
    }
}
