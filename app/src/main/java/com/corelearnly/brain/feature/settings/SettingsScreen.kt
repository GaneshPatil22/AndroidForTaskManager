package com.corelearnly.brain.feature.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.corelearnly.brain.BuildConfig
import com.corelearnly.brain.auth.AuthManager
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.data.ReminderPrefs
import com.corelearnly.brain.notify.Notify
import com.corelearnly.brain.notify.ReminderScheduler
import com.corelearnly.brain.notify.ReminderTiming
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.components.Banner
import com.corelearnly.brain.ui.components.BannerTone
import com.corelearnly.brain.ui.components.BrainCard
import com.corelearnly.brain.ui.components.Field
import com.corelearnly.brain.ui.components.FieldButton
import com.corelearnly.brain.ui.components.Gap
import com.corelearnly.brain.ui.components.HDivider
import com.corelearnly.brain.ui.components.QueryProblem
import com.corelearnly.brain.ui.components.SectionHead
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.prefs
import com.corelearnly.brain.ui.theme.Brain
import java.time.ZoneId

/** Settings (website features/settings/SettingsPage.tsx). Everything but the timezone stays on this device. */
@Composable
fun SettingsScreen() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Account()
        TodayOptions()
        Reminders()
        Appearance()
        About()
        Gap(80.dp)
    }
}

@Composable
private fun Section(title: String, sub: String? = null, content: @Composable ColumnScope.() -> Unit) {
    BrainCard {
        SectionHead(title, sub = sub)
        Gap(8.dp)
        content()
    }
}

@Composable
private fun Toggle(text: String, hint: String? = null, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text, color = if (enabled) Brain.c.ink else Brain.c.muted)
            if (hint != null) Sub(hint)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, enabled = enabled, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Brain.c.rank, checkedThumbColor = Brain.c.onFill),
        )
    }
}

// ---------- account ----------

@Composable
private fun Account() {
    val ui = LocalUi.current
    val auth by ui.app.auth.state.collectAsStateWithLifecycle()
    val me = ui.repo.me.collect()
    val current = me.data?.timezone
    val phone = remember { ZoneId.systemDefault().id }
    var picking by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    fun save(tz: String) {
        if (tz == current) return
        saving = true
        ui.act(fallback = "Couldn’t save the timezone.", ok = "Timezone saved.") {
            try { ui.repo.updateTimezone(tz) } finally { saving = false }
        }
    }

    Section("Account", "“Today” is computed in this timezone, on the server, for every device.") {
        (auth as? AuthManager.State.SignedIn)?.email?.let { email ->
            Text("Signed in as", color = Brain.c.muted)
            Text(email, fontWeight = FontWeight.Bold)
            Gap(6.dp)
        }
        Field("Timezone") {
            when {
                current == null && me.error != null -> QueryProblem(me.error, "your timezone") { ui.repo.me.refetch() }
                else -> FieldButton(current?.let(Timezones::display) ?: "Loading…", placeholder = current == null, modifier = Modifier.fillMaxWidth()) {
                    if (current != null && !saving) picking = true
                }
            }
        }
        if (current != null && phone != current && Timezones.supported().contains(phone)) {
            TextButton(onClick = { save(phone) }, enabled = !saving) { Text("Use this phone’s zone (${Timezones.display(phone)})") }
        }
        Gap(4.dp)
        OutlinedButton(onClick = { ui.act(fallback = "Couldn’t sign out.") { ui.app.auth.signOut() } }) { Text("Sign out") }
    }

    if (picking && current != null) ZonePicker(current, phone, onDismiss = { picking = false }) { z ->
        picking = false
        save(z)
    }
}

@Composable
private fun ZonePicker(current: String, phone: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    val all = remember(current) { Timezones.options(current, Timezones.supported()) }
    val shown = remember(all, q) { Timezones.search(all, q) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Timezone") },
        text = {
            Column {
                OutlinedTextField(
                    q, { q = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search, e.g. Kolkata") }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                )
                Gap(8.dp)
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    if (shown.isEmpty()) item { Sub("No zone matches “$q”.", Modifier.padding(8.dp)) }
                    items(shown, key = { it }) { z ->
                        Row(Modifier.fillMaxWidth().clickable { onPick(z) }.padding(horizontal = 8.dp, vertical = 10.dp)) {
                            Text(Timezones.display(z), fontWeight = if (z == current) FontWeight.Bold else null, modifier = Modifier.weight(1f))
                            if (z == current) Text("current", color = Brain.c.muted, style = MaterialTheme.typography.labelSmall)
                            else if (z == phone) Text("this phone", color = Brain.c.muted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---------- Today ----------

@Composable
private fun TodayOptions() {
    val ui = LocalUi.current
    val p = prefs()
    Section("Today", "How Today shows Brain’s ranking. These only change the display, on this device.") {
        Toggle("Show candidates as a 1-3-5 board", "One big, three medium, five quick; rearrangeable.", p.board) { v ->
            ui.app.device.updatePrefs { it.copy(board = v) }
        }
        Toggle("Focus timer", "Start a timer from a task. On this device only.", p.timer) { v ->
            ui.app.device.updatePrefs { it.copy(timer = v) }
        }
        Toggle("Show Brain’s questions on Today", "Hidden questions stay in the Inbox.", !p.questionsHidden) { v ->
            ui.app.device.updatePrefs { it.copy(questionsHidden = !v) }
        }
    }
}

// ---------- reminders ----------

@Composable
private fun Reminders() {
    val ui = LocalUi.current
    val context = LocalContext.current
    val r = prefs().reminders
    var allowed by remember { mutableStateOf(Notify.canPost(context)) }
    LifecycleResumeEffect(Unit) {
        allowed = Notify.canPost(context)
        onPauseOrDispose {}
    }
    var editing by remember { mutableStateOf<String?>(null) }

    fun set(f: (ReminderPrefs) -> ReminderPrefs) = ui.app.device.updatePrefs { it.copy(reminders = f(it.reminders)) }
    fun blocked() = ui.say("Notifications are off for Brain. Allow them in Android’s settings.", "Open settings") {
        runCatching { context.startActivity(Notify.settingsIntent(context)) }
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = Notify.canPost(context)
        if (granted && allowed) { set { it.copy(enabled = true) }; ui.say("Reminders on.") } else blocked()
    }

    fun enable(on: Boolean) {
        if (!on) { set { it.copy(enabled = false) }; return }
        when {
            Notify.canPost(context) -> { set { it.copy(enabled = true) }; ui.say("Reminders on.") }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Notify.permissionGranted(context) -> ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> blocked()
        }
    }

    Section("Reminders", "A morning note of the day’s commitments, and a heads-up the evening before each payment.") {
        Toggle("Remind me", checked = r.enabled && allowed, onChange = ::enable)
        if (r.enabled && !allowed) Banner(
            "Notifications are off for Brain, so reminders can’t show. Allow them in Android’s settings.",
            BannerTone.Danger, action = "Open settings", onAction = { runCatching { context.startActivity(Notify.settingsIntent(context)) } },
        )
        Field("Morning note at") {
            FieldButton(r.morningAt, modifier = Modifier.fillMaxWidth()) { editing = "morning" }
        }
        Toggle("Heads-up the evening before a payment", checked = r.paymentEve) { v -> set { it.copy(paymentEve = v) } }
        Field("Payment heads-up at") {
            FieldButton(r.eveningAt, placeholder = !r.paymentEve, modifier = Modifier.fillMaxWidth()) { if (r.paymentEve) editing = "evening" }
        }
        Sub("Reminders come from this phone; Brain has no push server. They’re built from your commitments for the next week, " +
            "refreshed daily, and fire with the app closed. Times are in your Brain timezone. Amounts in notes are shown as written.")
        if (r.enabled && allowed) {
            Gap(6.dp)
            OutlinedButton(onClick = { ReminderScheduler.post(context, "test", "Brain reminders work", "You’ll get the day’s commitments here.") }) {
                Icon(Icons.Outlined.NotificationsActive, null)
                Spacer(Modifier.width(6.dp))
                Text("Send a test")
            }
        }
    }

    editing?.let { which ->
        val cur = if (which == "morning") r.morningAt else r.eveningAt
        val (h, m) = ReminderTiming.parseAt(cur) ?: if (which == "morning") 8 to 0 else 20 to 0
        val tp = rememberTimePickerState(initialHour = h, initialMinute = m, is24Hour = true)
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (which == "morning") "Morning note at" else "Payment heads-up at") },
            text = { TimePicker(tp) },
            confirmButton = {
                TextButton(onClick = {
                    val v = "%02d:%02d".format(tp.hour, tp.minute)
                    set { if (which == "morning") it.copy(morningAt = v) else it.copy(eveningAt = v) }
                    editing = null
                }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
}

// ---------- appearance, about ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Appearance() {
    val ui = LocalUi.current
    val theme = prefs().theme
    val options = listOf("system", "light", "dark")
    Section("Appearance") {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, t ->
                SegmentedButton(
                    selected = theme == t,
                    onClick = { ui.app.device.updatePrefs { it.copy(theme = t) } },
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                ) { Text(t.replaceFirstChar { it.uppercase() }) }
            }
        }
    }
}

@Composable
private fun About() {
    val ui = LocalUi.current
    Section("About") {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text("Version", color = Brain.c.muted, modifier = Modifier.weight(1f))
            Text("${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        }
        HDivider()
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text("Server", color = Brain.c.muted, modifier = Modifier.weight(1f))
            Text(ui.app.config.apiBaseUrl.removePrefix("https://"))
        }
    }
}
