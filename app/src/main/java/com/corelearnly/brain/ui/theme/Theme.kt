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

val LightPalette = BrainPalette(
    bg = Color(0xFFF7F6F2), surface = Color(0xFFFFFFFF), surface2 = Color(0xFFF1EFE9),
    ink = Color(0xFF1C1B22), muted = Color(0xFF686673), faint = Color(0xFF9C9AA5),
    line = Color(0xFFE7E4DC), lineStrong = Color(0xFFCFCBC0),
    sched = Color(0xFF0B7A69), schedSoft = Color(0xFFE0F1EC), schedInk = Color(0xFF064C41),
    rank = Color(0xFF4B44D8), rankSoft = Color(0xFFECEBFD), rankInk = Color(0xFF2E2896),
    proposal = Color(0xFFA85A00), proposalSoft = Color(0xFFFDF1DD), proposalLine = Color(0xFFE9B866),
    danger = Color(0xFFB93A2B), dangerSoft = Color(0xFFFBE6E2), ok = Color(0xFF2F7D32), onFill = Color.White,
)

val DarkPalette = BrainPalette(
    bg = Color(0xFF111116), surface = Color(0xFF1A1A21), surface2 = Color(0xFF22222B),
    ink = Color(0xFFEEEDF3), muted = Color(0xFFA3A1B0), faint = Color(0xFF6E6C7A),
    line = Color(0xFF2A2A33), lineStrong = Color(0xFF3C3B47),
    sched = Color(0xFF4CCBB4), schedSoft = Color(0xFF15302B), schedInk = Color(0xFF9FE6D8),
    rank = Color(0xFF9C97FF), rankSoft = Color(0xFF24234A), rankInk = Color(0xFFCFCCFF),
    proposal = Color(0xFFF2B861), proposalSoft = Color(0xFF33260F), proposalLine = Color(0xFF6E5320),
    danger = Color(0xFFFF8C7C), dangerSoft = Color(0xFF3A1B17), ok = Color(0xFF7BD17F), onFill = Color(0xFF111116),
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
