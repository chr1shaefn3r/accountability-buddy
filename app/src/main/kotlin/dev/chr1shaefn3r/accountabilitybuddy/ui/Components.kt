package dev.chr1shaefn3r.accountabilitybuddy.ui

import android.content.pm.PackageManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.AppId
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.UsageLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap

/**
 * The top bar of every page below the two main destinations.
 *
 * A page that edits something is a full-screen dialog in Material terms: it is left with
 * a close icon ([closes]) and offers its confirming action, such as Save, in [actions].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageTopBar(
    title: String,
    onBack: () -> Unit,
    closes: Boolean = false,
    actions: @Composable () -> Unit = {},
) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                if (closes) {
                    Icon(Icons.Default.Close, contentDescription = "Close without saving")
                } else {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            }
        },
        actions = { actions() },
    )
}

/** What a screen without content shows: what it is for, and the one action that fills it. */
@Composable
fun EmptyState(
    text: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction) { Text(action) }
        }
    }
}

/** The launcher icon of an installed app. Purely decorative: the app's name is always shown next to it. */
@Composable
fun AppIcon(
    app: AppId,
    size: Dp = 40.dp,
) {
    val context = LocalContext.current
    // Remembered per app: when a row comes to show another app, it must not keep the icon of the one before.
    var icon by remember(app) { mutableStateOf(loadedIcons[app]) }
    LaunchedEffect(app) {
        if (icon != null) return@LaunchedEffect
        icon =
            withContext(Dispatchers.IO) {
                try {
                    context.packageManager
                        .getApplicationIcon(app.packageName)
                        .toBitmap(ICON_PIXELS, ICON_PIXELS)
                        .asImageBitmap()
                        .also { loadedIcons[app] = it }
                } catch (_: PackageManager.NameNotFoundException) {
                    null
                }
            }
    }
    Box(Modifier.size(size)) {
        icon?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
    }
}

private const val ICON_PIXELS = 96

/** Icons loaded once are shown at once the next time, instead of popping in again. */
private val loadedIcons = ConcurrentHashMap<AppId, ImageBitmap>()

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismiss: String = "Cancel",
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss) } },
    )
}

/** A dialog that asks for one line of text. */
@Composable
fun TextInputDialog(
    title: String,
    label: String,
    initial: String,
    confirm: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    text: String? = null,
    allowEmpty: Boolean = false,
) {
    var value by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                text?.let {
                    Text(it)
                    Spacer(Modifier.height(16.dp))
                }
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it.take(MAX_NAME_LENGTH) },
                    label = { Text(label) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value.trim()) }, enabled = allowEmpty || value.isNotBlank()) {
                Text(confirm)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

const val MAX_NAME_LENGTH = 30

/**
 * The colour that goes with a level: the theme's own colour while all is normal, orange
 * for the warning, dark orange for the last warning, the theme's error colour at the end.
 * The oranges are fixed, because the wallpaper colours of the theme have no orange; they
 * are chosen to be readable on cards in the light and in the dark theme.
 */
@Composable
fun levelColor(level: UsageLevel): Color {
    val dark = isSystemInDarkTheme()
    return when (level) {
        UsageLevel.NORMAL -> MaterialTheme.colorScheme.primary
        UsageLevel.WARNING -> Color(if (dark) LevelColors.WARNING_ON_DARK else LevelColors.WARNING_ON_LIGHT)
        UsageLevel.LAST_WARNING ->
            Color(
                if (dark) LevelColors.LAST_WARNING_ON_DARK else LevelColors.LAST_WARNING_ON_LIGHT,
            )
        UsageLevel.REACHED -> MaterialTheme.colorScheme.error
    }
}

/** The fixed colours of the warnings, shared by the app and the widget. */
object LevelColors {
    const val WARNING_ON_LIGHT = 0xFFA84D00
    const val WARNING_ON_DARK = 0xFFFFB74D
    const val LAST_WARNING_ON_LIGHT = 0xFF9A3412
    const val LAST_WARNING_ON_DARK = 0xFFFF8A50
}

/**
 * A progress bar for a time budget, in the colour of its level, with a small vertical
 * mark where the warning and the last warning begin.
 */
@Composable
fun BudgetBar(
    used: Duration,
    budget: Duration,
    level: UsageLevel,
    modifier: Modifier = Modifier,
) {
    val fraction = (used.toMillis().toFloat() / budget.toMillis()).coerceIn(0f, 1f)
    val markColor = MaterialTheme.colorScheme.onSurfaceVariant
    val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(modifier.fillMaxWidth().height(12.dp), contentAlignment = Alignment.Center) {
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
            color = levelColor(level),
            // Without a gap the rest of the track stays visible however little is left;
            // the default gap and the rounded ends would hide the last few percent.
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        Canvas(Modifier.fillMaxSize()) {
            UsageLevel.entries.filter { it.isWarning }.forEach {
                val fromStart = size.width * it.fromPercent / PERCENT
                val x = if (rightToLeft) size.width - fromStart else fromStart
                drawLine(markColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
            }
        }
    }
}

private const val PERCENT = 100f
