package com.corelearnly.brain.feature.ideas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.ItemType
import com.corelearnly.brain.api.models.ItemUpdate
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.feature.items.MADE_TASK
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.Ui
import com.corelearnly.brain.ui.clock
import com.corelearnly.brain.ui.components.EmptyText
import com.corelearnly.brain.ui.components.HDivider
import com.corelearnly.brain.ui.components.PageTitle
import com.corelearnly.brain.ui.components.QueryProblem
import com.corelearnly.brain.ui.components.Skeleton
import com.corelearnly.brain.ui.components.guessStyle
import com.corelearnly.brain.ui.theme.Brain

/**
 * Ideas are kept, not planned: capturing a thought is not committing to act
 * on it, so they never appear in Today. They live here, newest first, until
 * you make one a task (then Brain plans it) or drop it. A filter of
 * /v1/items, nothing ranked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IdeasScreen() {
    val ui = LocalUi.current
    val s = ui.repo.items.collect()
    val ideas = remember(s.data) { s.data?.let(IdeaLogic::ideas) }
    PullToRefreshBox(isRefreshing = s.loading && s.data != null, onRefresh = { ui.repo.items.refetch() }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            item {
                PageTitle("Ideas", "Thoughts you’re keeping, not planning. Make one a task when you want Brain to plan it.") {
                    OutlinedButton(onClick = ui.openCapture) {
                        Icon(Icons.Filled.Add, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Capture")
                    }
                }
            }
            when {
                s.data == null && s.error != null -> item { QueryProblem(s.error, "your ideas") { ui.repo.items.refetch() } }
                ideas == null -> item { Skeleton(4) }
                ideas.isEmpty() -> item { EmptyText("No ideas yet. Capture one starting with “idea:” or “what if”, and it lands here instead of in your plan.") }
                else -> items(ideas, key = { it.id }) { i -> Column { IdeaRow(i); HDivider() } }
            }
            item { Spacer(Modifier.padding(48.dp)) }
        }
    }
}

private fun makeTask(ui: Ui, i: Item) = ui.act(ok = MADE_TASK) { ui.repo.updateItem(i.id, ItemUpdate(type = ItemType.task)) }

private fun drop(ui: Ui, i: Item) = ui.act {
    ui.repo.updateItem(i.id, ItemUpdate(status = ItemStatus.dropped))
    ui.say("Dropped.", "Undo") { ui.act { ui.repo.updateItem(i.id, ItemUpdate(status = ItemStatus.open)) } }
}

@Composable
private fun IdeaRow(item: Item) {
    val ui = LocalUi.current
    val c = Brain.c
    val clk = clock()
    val goals = ui.repo.goals.collect().data
    val goal = item.goal.`value`?.let { id -> goals?.firstOrNull { it.id == id } }
    val goalStyle = guessStyle(item.goal.decidedBy)
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.fillMaxWidth().clickable { ui.openItem(item.id) }.padding(vertical = 4.dp)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = c.ink)
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (goal != null) {
                    Icon(Icons.Outlined.Flag, "Goal", Modifier.size(12.dp), tint = c.muted)
                    Spacer(Modifier.width(4.dp))
                }
                Text(buildAnnotatedString {
                    if (goal != null) {
                        if (goalStyle != null) withStyle(goalStyle) { append(goal.title) } else append(goal.title)
                        append(" · ")
                    }
                    append(IdeaLogic.age(item.createdAt, clk.today, clk.tz))
                }, style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { makeTask(ui, item) }) { Text("Make it a task") }
            TextButton(onClick = { drop(ui, item) }) { Text("Drop", color = c.muted) }
        }
    }
}
