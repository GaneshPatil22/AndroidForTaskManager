package com.corelearnly.brain.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * The website's tokens (ui/tokens.css). Three colours carry meaning, and only
 * these three: teal = scheduled (commitments, planned), indigo = ranked by
 * Brain, amber dashed = Brain's proposal or guess. Anything you decided is
 * plain ink. Nothing else gets a hue.
 */
@Immutable
data class BrainPalette(
    val bg: Color, val surface: Color, val surface2: Color,
    val ink: Color, val muted: Color, val faint: Color,
    val line: Color, val lineStrong: Color,
    val sched: Color, val schedSoft: Color, val schedInk: Color,
    val rank: Color, val rankSoft: Color, val rankInk: Color,
    val proposal: Color, val proposalSoft: Color, val proposalLine: Color,
    val danger: Color, val dangerSoft: Color, val ok: Color, val onFill: Color,
)

/*
 * The app's palette is a calmer version of the website's tokens: the same three
 * meanings, with lower saturation and lower contrast, because a phone is read
 * up close and often in the dark. Surfaces are never pure white or pure black,
 * text is never full ink, and accents are muted (DECISIONS 2026-11-30, A8).
 */
val LightPalette = BrainPalette(
    bg = Color(0xFFF3F1EC), surface = Color(0xFFFAF9F6), surface2 = Color(0xFFEDEAE3),
    ink = Color(0xFF34333B), muted = Color(0xFF75737D), faint = Color(0xFFA3A1AA),
    line = Color(0xFFE5E1D8), lineStrong = Color(0xFFD2CDC2),
    sched = Color(0xFF3F8C7E), schedSoft = Color(0xFFE2EEE9), schedInk = Color(0xFF2D6359),
    rank = Color(0xFF6E69B8), rankSoft = Color(0xFFE9E8F4), rankInk = Color(0xFF4A4590),
    proposal = Color(0xFF9C7034), proposalSoft = Color(0xFFF6EEDF), proposalLine = Color(0xFFDDC294),
    danger = Color(0xFFAE5E52), dangerSoft = Color(0xFFF5E6E2), ok = Color(0xFF4E8A50), onFill = Color(0xFFFAF9F6),
)

val DarkPalette = BrainPalette(
    bg = Color(0xFF18181D), surface = Color(0xFF202026), surface2 = Color(0xFF29292F),
    ink = Color(0xFFDCDAE2), muted = Color(0xFF9896A2), faint = Color(0xFF6A6874),
    line = Color(0xFF2E2E35), lineStrong = Color(0xFF3D3C45),
    sched = Color(0xFF6DB0A3), schedSoft = Color(0xFF1E2E2B), schedInk = Color(0xFFA6D2C8),
    rank = Color(0xFF9D99D6), rankSoft = Color(0xFF292839), rankInk = Color(0xFFC6C3EA),
    proposal = Color(0xFFCFA86C), proposalSoft = Color(0xFF2E2719), proposalLine = Color(0xFF5E4C2A),
    danger = Color(0xFFD99488), dangerSoft = Color(0xFF34201D), ok = Color(0xFF8CBF8E), onFill = Color(0xFF18181D),
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

object Brain {
    val c: BrainPalette
        @Composable @ReadOnlyComposable get() = LocalPalette.current
}

private val BrainType = Typography().let { t ->
    t.copy(
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelSmall = t.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
    )
}

/** Small caps-style section label ("COMMITTED", "TODAY'S BIG TASK"). */
val SectionLabel = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)

@Composable
fun BrainTheme(theme: String = "system", content: @Composable () -> Unit) {
    val dark = when (theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) {
        darkColorScheme(
            primary = p.rank, onPrimary = p.onFill, primaryContainer = p.rankSoft, onPrimaryContainer = p.rankInk,
            secondary = p.sched, onSecondary = p.onFill, secondaryContainer = p.schedSoft, onSecondaryContainer = p.schedInk,
            tertiary = p.proposal, tertiaryContainer = p.proposalSoft,
            background = p.bg, onBackground = p.ink, surface = p.surface, onSurface = p.ink,
            surfaceVariant = p.surface2, onSurfaceVariant = p.muted, surfaceContainer = p.surface,
            surfaceContainerLow = p.surface, surfaceContainerHigh = p.surface2, surfaceContainerHighest = p.surface2,
            surfaceContainerLowest = p.bg,
            outline = p.lineStrong, outlineVariant = p.line, error = p.danger, errorContainer = p.dangerSoft,
        )
    } else {
        lightColorScheme(
            primary = p.rank, onPrimary = p.onFill, primaryContainer = p.rankSoft, onPrimaryContainer = p.rankInk,
            secondary = p.sched, onSecondary = p.onFill, secondaryContainer = p.schedSoft, onSecondaryContainer = p.schedInk,
            tertiary = p.proposal, tertiaryContainer = p.proposalSoft,
            background = p.bg, onBackground = p.ink, surface = p.surface, onSurface = p.ink,
            surfaceVariant = p.surface2, onSurfaceVariant = p.muted, surfaceContainer = p.surface,
            surfaceContainerLow = p.surface, surfaceContainerHigh = p.surface2, surfaceContainerHighest = p.surface2,
            surfaceContainerLowest = p.bg,
            outline = p.lineStrong, outlineVariant = p.line, error = p.danger, errorContainer = p.dangerSoft,
        )
    }
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = BrainType, content = content)
    }
}
