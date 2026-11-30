package com.corelearnly.brain.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarViewMonth
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.corelearnly.brain.AppContainer
import com.corelearnly.brain.api.models.CaptureSource
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.feature.archive.ArchiveScreen
import com.corelearnly.brain.feature.calendar.MonthScreen
import com.corelearnly.brain.feature.capture.CaptureSheet
import com.corelearnly.brain.feature.commitments.CommitmentsScreen
import com.corelearnly.brain.feature.goals.GoalsScreen
import com.corelearnly.brain.feature.ideas.IdeasScreen
import com.corelearnly.brain.feature.inbox.InboxScreen
import com.corelearnly.brain.feature.items.ItemSheet
import com.corelearnly.brain.feature.items.ItemsScreen
import com.corelearnly.brain.feature.journal.JournalScreen
import com.corelearnly.brain.feature.review.ReviewScreen
import com.corelearnly.brain.feature.settings.SettingsScreen
import com.corelearnly.brain.feature.timer.TimerPill
import com.corelearnly.brain.feature.timer.TimerSheet
import com.corelearnly.brain.feature.today.TodayScreen
import com.corelearnly.brain.feature.week.WeekScreen
import com.corelearnly.brain.outbox.EntryState
import com.corelearnly.brain.ui.components.Banner
import com.corelearnly.brain.ui.components.BannerTone
import com.corelearnly.brain.ui.theme.Brain
import kotlinx.coroutines.launch

private data class Dest(val route: String, val label: String, val icon: ImageVector)

private val GROUPS = listOf(
    "Plan" to listOf(Dest(Routes.TODAY, "Today", Icons.Outlined.Today), Dest(Routes.week(0), "Week", Icons.Outlined.CalendarMonth), Dest(Routes.MONTH, "Month", Icons.Outlined.CalendarViewMonth)),
    "Look back" to listOf(Dest(Routes.REVIEW, "Review", Icons.Outlined.Insights), Dest(Routes.JOURNAL, "Journal", Icons.Outlined.EditNote), Dest(Routes.ARCHIVE, "Archive", Icons.Outlined.Archive)),
    "Decide" to listOf(Dest(Routes.GOALS, "Goals", Icons.Outlined.Flag), Dest(Routes.COMMITMENTS, "Commitments", Icons.Outlined.Repeat)),
    "Captured" to listOf(Dest(Routes.INBOX, "Inbox", Icons.Outlined.Inbox), Dest(Routes.IDEAS, "Ideas", Icons.Outlined.Lightbulb), Dest(Routes.ITEMS, "All items", Icons.Outlined.List)),
)

private fun titleFor(route: String?): String = when {
    route == null || route == Routes.TODAY -> "Today"
    route.startsWith("week") -> "Week"
    else -> GROUPS.flatMap { it.second }.firstOrNull { it.route == route }?.label ?: if (route == Routes.SETTINGS) "Settings" else "Brain"
}

/** A request from outside the app: share sheet text, or a notification's "open capture". */
data class Incoming(val text: String?, val source: CaptureSource, val voice: Boolean = false, val nonce: Long = System.nanoTime())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Shell(app: AppContainer, incoming: Incoming?, onIncomingHandled: () -> Unit) {
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    var itemId by rememberSaveable { mutableStateOf<String?>(null) }
    var capture by remember { mutableStateOf<Incoming?>(null) }
    var more by remember { mutableStateOf(false) }
    var timers by remember { mutableStateOf(false) }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route

    val ui = remember(app) {
        Ui(
            app = app, scope = scope,
            toast = { msg, label, action ->
                scope.launch {
                    snack.currentSnackbarData?.dismiss()
                    val r = snack.showSnackbar(msg, actionLabel = label, withDismissAction = label == null, duration = SnackbarDuration.Short)
                    if (r == SnackbarResult.ActionPerformed) action?.invoke()
                }
            },
            openItem = { itemId = it },
            openCapture = { capture = Incoming(null, CaptureSource.text) },
            openTimers = { timers = true },
            navigate = { r ->
                more = false
                nav.navigate(r) {
                    popUpTo(Routes.TODAY) { saveState = r != Routes.TODAY }
                    launchSingleTop = true
                    restoreState = true
                }
            },
        )
    }

    LaunchedEffect(incoming) {
        if (incoming != null) { capture = incoming; onIncomingHandled() }
    }

    CompositionLocalProvider(LocalUi provides ui) {
        val plan = app.repo.plan.collect().data
        val archiveCount = plan?.archived?.let { it.weekTasks + it.missed } ?: 0
        val outbox by app.captureOutbox.entries.collectAsStateWithLifecycle()
        val suggestions = app.repo.edges.collect().data?.count { !it.confirmed } ?: 0
        val inboxCount = suggestions + outbox.size

        Scaffold(
            containerColor = Brain.c.bg,
            snackbarHost = { SnackbarHost(snack) },
            topBar = {
                TopAppBar(
                    title = { Text(titleFor(route), fontWeight = FontWeight.Bold) },
                    actions = { Row(Modifier.clickable { timers = true }) { TimerPill() } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Brain.c.bg),
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = ui.openCapture,
                    icon = { Icon(Icons.Filled.Add, null) },
                    text = { Text("Capture") },
                    containerColor = Brain.c.rankSoft, contentColor = Brain.c.rankInk,
                )
            },
            bottomBar = {
                NavigationBar(containerColor = Brain.c.surface) {
                    val colors = NavigationBarItemDefaults.colors(indicatorColor = Brain.c.rankSoft, selectedIconColor = Brain.c.rankInk, selectedTextColor = Brain.c.rankInk)
                    NavigationBarItem(route == Routes.TODAY || route == null, { ui.navigate(Routes.TODAY) }, { Icon(Icons.Outlined.Today, null) }, label = { Text("Today") }, colors = colors)
                    NavigationBarItem(route?.startsWith("week") == true, { ui.navigate(Routes.week(0)) }, { Icon(Icons.Outlined.CalendarMonth, null) }, label = { Text("Week") }, colors = colors)
                    NavigationBarItem(route == Routes.INBOX, { ui.navigate(Routes.INBOX) }, {
                        BadgedBox(badge = { if (inboxCount > 0) Badge { Text("$inboxCount") } }) { Icon(Icons.Outlined.Inbox, null) }
                    }, label = { Text("Inbox") }, colors = colors)
                    val inMore = route != null && route != Routes.TODAY && !route.startsWith("week") && route != Routes.INBOX
                    NavigationBarItem(inMore, { more = true }, {
                        BadgedBox(badge = { if (archiveCount > 0) Badge { Text("$archiveCount") } }) { Icon(Icons.Outlined.MoreHoriz, null) }
                    }, label = { Text("More") }, colors = colors)
                }
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                SyncStrip()
                NavHost(nav, startDestination = Routes.TODAY, modifier = Modifier.weight(1f)) {
                    composable(Routes.TODAY) { TodayScreen() }
                    composable(Routes.WEEK, arguments = listOf(navArgument("offset") { type = NavType.IntType; defaultValue = 0 })) {
                        WeekScreen(it.arguments?.getInt("offset") ?: 0)
                    }
                    composable(Routes.MONTH) { MonthScreen() }
                    composable(Routes.REVIEW) { ReviewScreen() }
                    composable(Routes.JOURNAL) { JournalScreen() }
                    composable(Routes.ARCHIVE) { ArchiveScreen() }
                    composable(Routes.GOALS) { GoalsScreen() }
                    composable(Routes.COMMITMENTS) { CommitmentsScreen() }
                    composable(Routes.INBOX) { InboxScreen() }
                    composable(Routes.IDEAS) { IdeasScreen() }
                    composable(Routes.ITEMS) { ItemsScreen() }
                    composable(Routes.SETTINGS) { SettingsScreen() }
                }
            }
        }

        itemId?.let { ItemSheet(it) { itemId = null } }
        capture?.let { CaptureSheet(it.text, it.source, autoListen = it.voice) { capture = null } }
        if (timers) TimerSheet { timers = false }
        if (more) MoreSheet(archiveCount, onClose = { more = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoreSheet(archiveCount: Int, onClose: () -> Unit) {
    val ui = LocalUi.current
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Brain.c.bg) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 16.dp).navigationBarsPadding()) {
            for ((title, dests) in GROUPS) {
                val shown = dests.filter { it.route != Routes.TODAY && it.route != Routes.week(0) && it.route != Routes.INBOX }
                if (shown.isEmpty()) continue
                Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = Brain.c.muted, modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp))
                for (d in shown) MoreRow(d.label, d.icon, if (d.route == Routes.ARCHIVE) archiveCount else 0) { ui.navigate(d.route) }
            }
            Spacer(Modifier.padding(4.dp))
            MoreRow("Settings", Icons.Outlined.Settings, 0) { ui.navigate(Routes.SETTINGS) }
        }
    }
}

@Composable
private fun MoreRow(label: String, icon: ImageVector, badge: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(22.dp), tint = Brain.c.muted)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (badge > 0) Badge { Text("$badge") }
    }
}

/** Says, without alarm, when captures are waiting to reach the server (website SyncStrip). */
@Composable
private fun SyncStrip() {
    val ui = LocalUi.current
    val rows by ui.app.captureOutbox.entries.collectAsStateWithLifecycle()
    val caps = ui.repo.captures.state.collectAsStateWithLifecycle().value
    val pending = rows.filter { it.state == EntryState.Pending }
    val rejected = rows.filter { it.state == EntryState.Rejected }
    val failing = pending.any { it.attempts > 0 }
    val serverDown = caps.error != null
    val n = pending.size
    Column(Modifier.padding(horizontal = 16.dp)) {
        when {
            failing || (serverDown && caps.data == null) -> Banner(
                if (n > 0) "$n capture${if (n == 1) "" else "s"} saved on this device, waiting for Brain. Nothing is lost."
                else "Can’t reach Brain right now. Anything you capture is kept on this device.",
                BannerTone.Warn, icon = Icons.Outlined.CloudOff,
                action = if (n > 0) "Retry now" else null, onAction = { ui.app.captureOutbox.retryNow() },
                modifier = Modifier.padding(bottom = 6.dp),
            )
            n > 0 -> Banner("Saving $n capture${if (n == 1) "" else "s"}…", BannerTone.Info, modifier = Modifier.padding(bottom = 6.dp))
        }
        if (rejected.isNotEmpty()) Banner(
            "${rejected.size} capture${if (rejected.size == 1) " was" else "s were"} refused by the server. They’re kept in the Inbox.",
            BannerTone.Danger, action = "Open inbox", onAction = { ui.navigate(Routes.INBOX) }, modifier = Modifier.padding(bottom = 6.dp),
        )
    }
}
