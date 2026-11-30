package com.corelearnly.brain.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Brain's two list colours (BRIEF §2.6): ranked = indigo, commitments/planned = teal. */
object BrainColors {
    val Ranked = Color(0xFF4F46E5)
    val Committed = Color(0xFF0D9488)
    /** Brain's guesses (decidedBy t0/t1/t2) are amber and lighter (BRIEF §2.3). */
    val Guess = Color(0xFFD97706)
}

private val Light = lightColorScheme(primary = BrainColors.Ranked, secondary = BrainColors.Committed)
private val Dark = darkColorScheme(primary = Color(0xFF818CF8), secondary = Color(0xFF2DD4BF))

@Composable
fun BrainTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
