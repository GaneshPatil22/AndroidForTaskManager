package com.corelearnly.brain.ui.components

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import com.corelearnly.brain.domain.DayKey
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Pick a calendar day. Days are keys in the user's zone; the picker works in
 * UTC millis purely as a calendar, so no zone maths leaks in.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPickerDialog(
    initial: DayKey?,
    min: DayKey? = null,
    max: DayKey? = null,
    confirm: String = "Choose",
    onDismiss: () -> Unit,
    onPick: (DayKey) -> Unit,
) {
    fun ms(k: DayKey) = LocalDate.parse(k).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    fun key(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString()
    val lo = min?.let(::ms)
    val hi = max?.let(::ms)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.let(::ms),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) =
                (lo == null || utcTimeMillis >= lo) && (hi == null || utcTimeMillis <= hi)
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(enabled = state.selectedDateMillis != null, onClick = { state.selectedDateMillis?.let { onPick(key(it)) } }) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state = state, showModeToggle = false) }
}
