package dev.chr1shaefn3r.accountabilitybuddy.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.chr1shaefn3r.accountabilitybuddy.infrastructure.notifications.Notifications
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.Session
import java.time.Duration

/** The session length that [minutes], as typed, stands for, or null if it is not one a session can have. */
fun sessionLengthOf(minutes: String): Duration? =
    minutes.toLongOrNull()?.let(Duration::ofMinutes)?.takeIf { it in Session.MIN_LENGTH..Session.MAX_LENGTH }

/** A session length in whole minutes, typed or picked from the usual lengths. */
@Composable
fun SessionLengthInput(
    minutes: String,
    onMinutesChange: (String) -> Unit,
) {
    Column {
        OutlinedTextField(
            value = minutes,
            onValueChange = { typed -> onMinutesChange(typed.filter(Char::isDigit).take(MAX_MINUTE_DIGITS)) },
            label = { Text("Minutes") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Notifications.SESSION_PRESETS_MINUTES.forEach {
                SuggestionChip(onClick = { onMinutesChange(it.toString()) }, label = { Text("$it min") })
            }
        }
    }
}

private const val MAX_MINUTE_DIGITS = 4
