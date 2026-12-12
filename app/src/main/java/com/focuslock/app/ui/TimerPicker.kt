package com.focuslock.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.app.R
import com.focuslock.app.lockdown.Store
import com.focuslock.app.service.LockdownService
import kotlinx.coroutines.delay

/** Preset chips (15m … 4h) plus a Custom chip opening the H/M/S dialog. */
@Composable
fun TimerPresetsRow(selectedMs: Long, onSelect: (Long) -> Unit, onCustom: () -> Unit) {
    val presets = listOf(
        "15m" to 15L * 60_000L,
        "30m" to 30L * 60_000L,
        "1h" to 60L * 60_000L,
        "2h" to 120L * 60_000L,
        "4h" to 240L * 60_000L
    )
    val customSelected = presets.none { it.second == selectedMs }
    // Centered directly under the big timer digits (the row scrolls only
    // when the presets don't fit the screen width).
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            presets.forEach { (label, ms) ->
                TimerPill(label, ms == selectedMs) { onSelect(ms) }
            }
            TimerPill(stringResource(R.string.timer_chip_custom), customSelected, onCustom)
        }
    }
}

@Composable
private fun TimerPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Any-duration timer: hours + minutes + seconds fields.
 * Minutes may exceed 59 (e.g. 90 = 1h30m), hours up to 999 — capped only by a
 * 7-day sanity ceiling so the exact alarm stays meaningful.
 */
@Composable
fun CustomTimerDialog(onDone: (Long) -> Unit, onDismiss: () -> Unit) {
    var hours by remember { mutableStateOf("0") }
    var minutes by remember { mutableStateOf("30") }
    var seconds by remember { mutableStateOf("0") }
    var error by remember { mutableStateOf<String?>(null) }
    val errPositive = stringResource(R.string.timer_error_positive)
    val errMax = stringResource(R.string.timer_error_max)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.timer_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hours,
                        onValueChange = { v -> hours = v.filter { it.isDigit() }.take(3); error = null },
                        label = { Text(stringResource(R.string.timer_hours)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minutes,
                        onValueChange = { v -> minutes = v.filter { it.isDigit() }.take(3); error = null },
                        label = { Text(stringResource(R.string.timer_mins)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = seconds,
                        onValueChange = { v -> seconds = v.filter { it.isDigit() }.take(2); error = null },
                        label = { Text(stringResource(R.string.timer_seconds)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    stringResource(R.string.timer_dialog_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                error?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val h = (hours.toIntOrNull() ?: 0).coerceIn(0, 999)
                val m = (minutes.toIntOrNull() ?: 0).coerceIn(0, 999)
                val s = (seconds.toIntOrNull() ?: 0).coerceIn(0, 59)
                val totalSec = h * 3600L + m * 60L + s
                when {
                    totalSec <= 0L -> error = errPositive
                    totalSec > 7L * 24 * 3600 -> error = errMax
                    else -> onDone(totalSec * 1000L)
                }
            }) { Text(stringResource(R.string.timer_set)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } }
    )
}

/** Live countdown text while a session runs (shared by Home + App Block). */
@Composable
fun SessionCountdownText() {
    var remaining by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            val s = Store.session.value ?: break
            remaining = Store.remainingMs(s)
            if (remaining <= 0L) break
            delay(500)
        }
    }
    Text(
        LockdownService.formatDuration(remaining),
        fontSize = 60.sp,
        fontFamily = FontFamily.Monospace,
        color = Color(0xFFFFA726),
        textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(8.dp))
    Spacer(Modifier.width(0.dp))
}
