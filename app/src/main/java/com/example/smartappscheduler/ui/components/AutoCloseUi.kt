package com.example.smartappscheduler.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.smartappscheduler.scheduler.AutoCloseController
import com.example.smartappscheduler.scheduler.AutoCloseRules
import kotlinx.coroutines.delay

/** Off / 1 / 2 / 5 minutes, or any whole number of minutes the user types. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoClosePicker(
    seconds: Int,
    onChange: (Int) -> Unit,
    accessAllowed: Boolean,
    onFixAccess: () -> Unit
) {
    val minutes = seconds / 60
    var custom by remember { mutableStateOf(seconds > 0 && minutes !in AutoCloseRules.PRESET_MINUTES) }
    var text by remember { mutableStateOf(if (custom) minutes.toString() else "") }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Close app after", style = MaterialTheme.typography.titleSmall)
        Text(
            "Pick how long the app stays open. Then it goes to your Home screen.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !custom && seconds == 0,
                onClick = { custom = false; onChange(0) },
                label = { Text("Off") },
                modifier = Modifier.testTag("autoclose_off")
            )
            AutoCloseRules.PRESET_MINUTES.forEach { preset ->
                FilterChip(
                    selected = !custom && minutes == preset,
                    onClick = { custom = false; onChange(preset * 60) },
                    label = { Text("$preset min") },
                    modifier = Modifier.testTag("autoclose_$preset")
                )
            }
            FilterChip(
                selected = custom,
                onClick = { custom = true; text = if (minutes > 0) minutes.toString() else "" },
                label = { Text("Custom") },
                modifier = Modifier.testTag("autoclose_custom")
            )
        }
        if (custom) {
            val valid = AutoCloseRules.parseMinutes(text) != null
            OutlinedTextField(
                value = text,
                onValueChange = { typed ->
                    text = typed.filter { it.isDigit() }.take(3)
                    // An invalid entry is stored as -1 so Save can refuse it.
                    onChange(AutoCloseRules.parseMinutes(text)?.times(60) ?: -1)
                },
                label = { Text("Minutes (1–180)") },
                isError = text.isNotEmpty() && !valid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("autoclose_minutes_field")
            )
        }
        if (seconds != 0 && !accessAllowed) {
            TextButton(onClick = onFixAccess, modifier = Modifier.testTag("autoclose_grant")) {
                Text("Turn on auto-close access")
            }
        }
    }
}

/** Countdown shown inside this app while another app is on a timer. */
@Composable
fun AutoCloseBanner(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val run by AutoCloseController.run.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) { AutoCloseController.current(context) }
    LaunchedEffect(run) {
        while (run != null) {
            now = System.currentTimeMillis()
            AutoCloseController.onTimer(context)
            delay(1_000)
        }
    }

    val active = run ?: return
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).testTag("autoclose_banner")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                "Closing ${active.appName} in ${AutoCloseRules.remainingLabel(active.closeAtMillis, now)}",
                style = MaterialTheme.typography.titleSmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { AutoCloseController.extend(context) }) { Text("+1 min") }
                TextButton(onClick = { AutoCloseController.cancel(context) }) { Text("Keep open") }
            }
        }
    }
}

@Composable
fun HowToUseDialog(onDismiss: () -> Unit) {
    val steps = listOf(
        "Schedule" to "Add an app, time and days.",
        "Close app after" to "Choose 1, 2, 5 or your own minutes.",
        "Test" to "Plays the alert. Tap Open App in the notification to try the timer.",
        "Open" to "Opens the app now and starts its timer.",
        "Edit / Delete" to "Change or remove a schedule.",
        "Switch" to "Pause or resume a schedule.",
        "+1 min / Keep open" to "Add time or cancel closing."
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("How to use") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                steps.forEach { (name, help) ->
                    Column {
                        Text(name, style = MaterialTheme.typography.titleSmall)
                        Text(help, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
        modifier = Modifier.testTag("how_to_dialog")
    )
}

/** Plain disclosure shown before the user is sent to Accessibility settings. */
@Composable
fun AutoCloseAccessDialog(onAgree: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Allow auto-close") },
        text = {
            Text(
                "Auto-close uses an Android accessibility service. It only checks which app is in front " +
                    "and presses Home when your timer ends. It does not read your screen or send data.\n\n" +
                    "Next: tap “Smart App Scheduler auto-close” and turn it on. If it is greyed out, open " +
                    "App info, tap ⋮, then “Allow restricted settings”."
            )
        },
        confirmButton = { TextButton(onClick = onAgree) { Text("Open settings") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } }
    )
}
