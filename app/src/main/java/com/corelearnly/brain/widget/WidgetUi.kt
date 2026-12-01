package com.corelearnly.brain.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.corelearnly.brain.BrainApp
import com.corelearnly.brain.MainActivity
import com.corelearnly.brain.R
import com.corelearnly.brain.ui.theme.BrainPalette
import com.corelearnly.brain.ui.theme.DarkPalette
import com.corelearnly.brain.ui.theme.LightPalette

/**
 * The app's soft palette (ui/theme) for widgets: the user's light or dark
 * choice, or the phone's when it is "system". Teal is scheduled; nothing
 * else gets a hue (DECISIONS A8).
 */
class WColors(private val theme: String) {
    private fun p(f: (BrainPalette) -> Color): ColorProvider = when (theme) {
        "light" -> ColorProvider(f(LightPalette))
        "dark" -> ColorProvider(f(DarkPalette))
        else -> androidx.glance.color.ColorProvider(day = f(LightPalette), night = f(DarkPalette))
    }
    val bg = p { it.bg }
    val surface = p { it.surface }
    val surface2 = p { it.surface2 }
    val ink = p { it.ink }
    val muted = p { it.muted }
    val faint = p { it.faint }
    val line = p { it.lineStrong }
    val sched = p { it.sched }
    val schedSoft = p { it.schedSoft }
    val schedInk = p { it.schedInk }
    val rankSoft = p { it.rankSoft }
    val rankInk = p { it.rankInk }
    val proposal = p { it.proposal }
    val danger = p { it.danger }
    val dangerSoft = p { it.dangerSoft }
}

fun containerOf(context: Context) = (context.applicationContext as BrainApp).container

// ---------- actions ----------

val openApp: Action get() = actionStartActivity<MainActivity>()

fun quickAdd(context: Context, voice: Boolean): Action = actionStartActivity(
    Intent(context, QuickAddActivity::class.java)
        .setAction(if (voice) QuickAddActivity.ACTION_SPEAK else QuickAddActivity.ACTION_ADD)
        .putExtra(QuickAddActivity.EXTRA_START_VOICE, voice)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
)

fun refresh(kind: WidgetKind): Action = actionRunCallback<RefreshAction>(actionParametersOf(WidgetKeys.kind to kind.name))

object WidgetKeys {
    val kind = ActionParameters.Key<String>("kind")
    val id = ActionParameters.Key<String>("id")
    val day = ActionParameters.Key<String>("day")
    val done = ActionParameters.Key<Boolean>("done")
}

// ---------- pieces ----------

private fun GlanceModifier.rounded(color: ColorProvider, image: Int = R.drawable.widget_pill) =
    background(ImageProvider(image), colorFilter = ColorFilter.tint(color))

/** The widget's card: header (title, "Updated 10:42", optional + and mic), a problem line, then the body. */
@Composable
fun WidgetFrame(
    c: WColors,
    kind: WidgetKind,
    title: String,
    status: String?,
    problem: String?,
    adds: Pair<Action, Action>? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground().cornerRadius(20.dp)
            .rounded(c.bg, R.drawable.widget_round).padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight().clickable(openApp)) {
                Text(title, style = TextStyle(color = c.schedInk, fontSize = 18.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                if (status != null) {
                    Text(status, style = TextStyle(color = c.muted, fontSize = 13.sp), maxLines = 1, modifier = GlanceModifier.clickable(refresh(kind)))
                }
            }
            if (adds != null) {
                IconButton(c, R.drawable.ic_add, "Add to this week", adds.first)
                Spacer(GlanceModifier.width(6.dp))
                IconButton(c, R.drawable.ic_mic, "Speak a task", adds.second)
            }
        }
        if (problem != null) {
            Text(
                problem,
                style = TextStyle(color = c.danger, fontSize = 14.sp),
                maxLines = 2,
                modifier = GlanceModifier.fillMaxWidth().padding(top = 6.dp).rounded(c.dangerSoft).padding(horizontal = 8.dp, vertical = 4.dp)
                    .clickable(refresh(kind)),
            )
        }
        Spacer(GlanceModifier.height(4.dp))
        body()
    }
}

@Composable
private fun IconButton(c: WColors, icon: Int, label: String, action: Action) {
    Box(GlanceModifier.size(42.dp).rounded(c.schedSoft).clickable(action), contentAlignment = Alignment.Center) {
        Image(ImageProvider(icon), contentDescription = label, modifier = GlanceModifier.size(24.dp), colorFilter = ColorFilter.tint(c.schedInk))
    }
}

/** "TODAY", "DONE": a small label over a section. */
@Composable
fun SectionLabel(c: WColors, text: String, color: ColorProvider = c.muted) {
    Text(
        text.uppercase(),
        style = TextStyle(color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold),
        modifier = GlanceModifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
    )
}

/** A teal tick box; null action draws an empty slot of the same width. */
@Composable
fun TickBox(c: WColors, checked: Boolean, action: Action?) {
    if (action == null) {
        Spacer(GlanceModifier.size(40.dp))
        return
    }
    Box(GlanceModifier.size(40.dp).clickable(action), contentAlignment = Alignment.Center) {
        Image(
            ImageProvider(if (checked) R.drawable.widget_box_checked else R.drawable.widget_box),
            contentDescription = if (checked) "Done. Tap to undo" else "Mark done",
            modifier = GlanceModifier.size(26.dp),
            colorFilter = ColorFilter.tint(c.sched),
        )
    }
}

/** One row: tick box, title (tap opens the app), an optional line under it. */
@Composable
fun TickRow(
    c: WColors,
    title: String,
    checked: Boolean,
    tick: Action?,
    sub: String? = null,
    subColor: ColorProvider = c.muted,
    extra: (@Composable () -> Unit)? = null,
) {
    Row(GlanceModifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TickBox(c, checked, tick)
        Spacer(GlanceModifier.width(8.dp))
        Column(GlanceModifier.defaultWeight().clickable(openApp)) {
            Text(
                title,
                style = TextStyle(
                    color = if (checked) c.muted else c.ink, fontSize = 17.sp,
                    textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None,
                ),
                maxLines = 2,
            )
            if (sub != null) Text(sub, style = TextStyle(color = subColor, fontSize = 14.sp), maxLines = 1, modifier = GlanceModifier.padding(top = 1.dp))
            extra?.invoke()
        }
    }
}

/** A short centred message: empty, loading, or signed out. */
@Composable
fun Message(c: WColors, text: String, sub: String? = null, action: Action? = null) {
    Column(
        GlanceModifier.fillMaxSize().padding(8.dp).let { if (action != null) it.clickable(action) else it },
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = TextStyle(color = c.muted, fontSize = 16.sp))
        if (sub != null) Text(sub, style = TextStyle(color = c.faint, fontSize = 14.sp), modifier = GlanceModifier.padding(top = 2.dp))
    }
}

/** Signed out: the widget asks for nothing it can't show. */
@Composable
fun SignedOut(c: WColors) {
    Column(GlanceModifier.fillMaxSize().clickable(openApp), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Sign in to Brain", style = TextStyle(color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold))
        Text("Open the app to sign in.", style = TextStyle(color = c.muted, fontSize = 15.sp), modifier = GlanceModifier.padding(top = 2.dp))
    }
}

/** Stable list ids per section; never in Glance's reserved range. */
fun rowId(section: String, id: String): Long = (section + ":" + id).hashCode().toLong()
