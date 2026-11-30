package com.corelearnly.brain.feature.items

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.ItemType
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.Labels
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.components.EmptyText
import com.corelearnly.brain.ui.components.HDivider
import com.corelearnly.brain.ui.components.PageTitle
import com.corelearnly.brain.ui.components.QueryProblem
import com.corelearnly.brain.ui.components.Skeleton

/**
 * Every item, open or closed, in the order they were captured (newest
 * first). Not a ranking: Today has Brain's order. Filters only. Notes and
 * ideas are never in the plan, so this is where notes live; ideas also have
 * their own page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemsScreen() {
    val ui = LocalUi.current
    val s = ui.repo.items.collect()
    var status by rememberSaveable { mutableStateOf(ItemStatus.open) }
    var type by rememberSaveable { mutableStateOf<ItemType?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val filter = ItemFilter(status, type, query)
    val all = s.data
    val rows = remember(all, filter) { all?.let { ItemFilters.apply(it, filter) } }

    PullToRefreshBox(isRefreshing = s.loading && all != null, onRefresh = { ui.repo.items.refetch() }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            item { PageTitle("All items", "Everything Brain made from your captures, newest first. Tap one to correct what Brain guessed.") }
            item {
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        for (st in ItemFilters.STATUSES) {
                            val n = all?.let { " ${ItemFilters.count(it, st)}" } ?: ""
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(ItemFilters.statusLabel(st) + n) })
                        }
                        TypeChip(type) { type = it }
                        FilterChip(
                            selected = type == ItemType.note,
                            onClick = { type = ItemFilters.toggleNotes(filter).type },
                            label = { Text("Notes") },
                        )
                    }
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        placeholder = { Text("Search") }, singleLine = true,
                        leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        trailingIcon = if (query.isNotEmpty()) ({ IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, "Clear search") } }) else null,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                    )
                }
            }
            when {
                all == null && s.error != null -> item { QueryProblem(s.error, "items") { ui.repo.items.refetch() } }
                rows == null -> item { Skeleton(6) }
                rows.isEmpty() -> item { EmptyText("Nothing here.") }
                else -> items(rows, key = { it.id }) { i -> Column { ItemRow(i, showType = true); HDivider() } }
            }
            item { Spacer(Modifier.padding(48.dp)) }
        }
    }
}

/** "All types" or one type: the website's select, as a chip with a menu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TypeChip(type: ItemType?, onChange: (ItemType?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = type != null, onClick = { open = true },
            label = { Text(type?.let { Labels.TYPE[it] } ?: "All types") },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("All types", fontWeight = if (type == null) FontWeight.Bold else null) }, onClick = { open = false; onChange(null) })
            for (t in ItemType.entries) {
                DropdownMenuItem(text = { Text(Labels.TYPE[t]!!, fontWeight = if (t == type) FontWeight.Bold else null) }, onClick = { open = false; onChange(t) })
            }
        }
    }
}
