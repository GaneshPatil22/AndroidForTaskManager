package com.corelearnly.brain.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.corelearnly.brain.api.models.DecidedBy
import com.corelearnly.brain.core.ApiError
import com.corelearnly.brain.domain.Errors
import com.corelearnly.brain.domain.Labels
import com.corelearnly.brain.ui.theme.Brain
import com.corelearnly.brain.ui.theme.SectionLabel

/** A dashed rounded outline: Brain's proposals and guesses, always (website `--proposal`). */
fun Modifier.dashedBorder(color: Color, radius: Dp = 12.dp, width: Dp = 1.5.dp): Modifier = drawBehind {
    val w = width.toPx()
    drawRoundRect(
        color = color,
        topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
        size = Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
    )
}

/** A surface card. `accent` draws the coloured top rule the website uses for sections. */
@Composable
fun BrainCard(
    modifier: Modifier = Modifier,
    accent: Color? = null,
    container: Color = Brain.c.surface,
    border: Color? = Brain.c.line,
    dashed: Color? = null,
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    var m = modifier.fillMaxWidth().clip(shape).background(container)
    if (dashed != null) m = m.dashedBorder(dashed, 16.dp)
    else if (border != null) m = m.border(BorderStroke(1.dp, border), shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m) {
        if (accent != null) Box(Modifier.fillMaxWidth().height(3.dp).background(accent))
        Column(Modifier.padding(padding), content = content)
    }
}

/** "● COMMITTED" with an optional trailing action. */
@Composable
fun SectionHead(title: String, dot: Color? = null, color: Color = Brain.c.muted, sub: String? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (dot != null) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(8.dp))
            }
            Text(title.uppercase(), style = SectionLabel, color = color, modifier = Modifier.weight(1f))
            trailing()
        }
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Brain.c.muted, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
fun PageTitle(title: String, sub: String? = null, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Brain.c.ink)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = Brain.c.muted, modifier = Modifier.padding(top = 2.dp))
        }
        trailing()
    }
}

enum class ChipTone { Plain, Guess, Yours, Sched, Rank, Danger }

/** A small pill. Guess = dashed amber with a spark; Yours = solid ink outline. */
@Composable
fun Pill(text: String, tone: ChipTone = ChipTone.Plain, icon: ImageVector? = null, onClick: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val c = Brain.c
    val (bg, fg) = when (tone) {
        ChipTone.Plain -> c.surface2 to c.muted
        ChipTone.Guess -> c.proposalSoft to c.proposal
        ChipTone.Yours -> c.surface to c.ink
        ChipTone.Sched -> c.schedSoft to c.schedInk
        ChipTone.Rank -> c.rankSoft to c.rankInk
        ChipTone.Danger -> c.dangerSoft to c.danger
    }
    val shape = RoundedCornerShape(50)
    var m = modifier.clip(shape).background(bg)
    m = when (tone) {
        ChipTone.Guess -> m.dashedBorder(c.proposalLine, 50.dp, 1.dp)
        ChipTone.Yours -> m.border(1.dp, c.lineStrong, shape)
        else -> m
    }
    if (onClick != null) m = m.clickable(onClick = onClick)
    Row(m.padding(horizontal = 9.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        val ic = icon ?: if (tone == ChipTone.Guess) Icons.Outlined.AutoAwesome else null
        if (ic != null) {
            Icon(ic, null, Modifier.size(12.dp), tint = fg)
            Spacer(Modifier.width(4.dp))
        }
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg)
    }
}

/** Who decided a value. Brain's guesses never look like yours. */
@Composable
fun Decided(by: DecidedBy, has: Boolean = true) {
    if (!has) { Pill("Not decided", ChipTone.Guess); return }
    val l = Labels.decidedBy(by)
    Pill(l.text, if (l.suggested) ChipTone.Guess else ChipTone.Yours)
}

/** "Brain proposes" in amber with a spark. */
@Composable
fun ProposalTag(text: String = "Brain proposes") {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(13.dp), tint = Brain.c.proposal)
        Spacer(Modifier.width(5.dp))
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Brain.c.proposal)
    }
}

/** How a guessed value reads inline: amber, dotted-underlined. Yours: plain. */
@Composable
fun guessStyle(by: DecidedBy): SpanStyle? =
    if (Labels.isGuess(by)) SpanStyle(color = Brain.c.proposal, textDecoration = TextDecoration.Underline) else null

enum class BannerTone { Info, Warn, Danger }

@Composable
fun Banner(text: String, tone: BannerTone = BannerTone.Info, icon: ImageVector? = null, action: String? = null, onAction: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val c = Brain.c
    val (bg, fg) = when (tone) {
        BannerTone.Info -> c.rankSoft to c.rankInk
        BannerTone.Warn -> c.proposalSoft to c.proposal
        BannerTone.Danger -> c.dangerSoft to c.danger
    }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(16.dp), tint = fg); Spacer(Modifier.width(8.dp)) }
        Text(text, color = fg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) TextButton(onClick = onAction) { Text(action, color = fg, fontWeight = FontWeight.SemiBold) }
    }
}

/** A failed read, said honestly: 503/offline is "can't reach", never "signed out". */
@Composable
fun QueryProblem(error: Throwable?, what: String, onRetry: (() -> Unit)? = null) {
    val text = if (error is ApiError && error.kind == ApiError.Kind.Unavailable)
        "Can’t reach Brain for $what. Captures you make are safe on this device."
    else "Couldn’t load $what. ${Errors.message(error, "")}".trim()
    Banner(text, BannerTone.Danger, icon = Icons.Outlined.CloudOff, action = if (onRetry != null) "Try again" else null, onAction = onRetry)
}

@Composable
fun Skeleton(rows: Int = 3) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 8.dp)) {
        repeat(rows) { i ->
            Box(Modifier.fillMaxWidth(0.9f - i * 0.12f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Brain.c.surface2))
        }
    }
}

@Composable
fun EmptyText(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Brain.c.muted, modifier = modifier.padding(vertical = 10.dp))
}

@Composable
fun Sub(text: String, modifier: Modifier = Modifier, color: Color = Brain.c.muted) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color, modifier = modifier)
}

/** A ranked item's number: indigo, because order is the point. */
@Composable
fun RankNum(n: Int) {
    Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(Brain.c.rankSoft), contentAlignment = Alignment.Center) {
        Text("$n", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Brain.c.rankInk)
    }
}

/** A teal tick box for scheduled things: commitments and planned week tasks. */
@Composable
fun SchedBox(checked: Boolean, enabled: Boolean = true, onClick: () -> Unit, shape: Shape = RoundedCornerShape(7.dp)) {
    val c = Brain.c
    var m = Modifier.size(24.dp).clip(shape)
    m = if (checked) m.background(c.sched) else m.border(2.dp, if (enabled) c.sched else c.lineStrong, shape)
    Box(m.clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        if (checked) Icon(Icons.Filled.Check, "Done", Modifier.size(16.dp), tint = c.onFill)
    }
}

@Composable
fun HDivider() = Box(Modifier.fillMaxWidth().height(1.dp).background(Brain.c.line))

/** A centered page body for tablet/wide; full width on a phone. */
@Composable
fun Gap(h: Dp = 12.dp) = Spacer(Modifier.height(h))

@Composable
fun rememberStable(vararg keys: Any?, calc: () -> Any) = remember(*keys) { calc() }
