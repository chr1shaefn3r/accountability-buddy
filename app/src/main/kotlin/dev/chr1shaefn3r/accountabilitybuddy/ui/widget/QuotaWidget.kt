package dev.chr1shaefn3r.accountabilitybuddy.ui.widget

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.chr1shaefn3r.accountabilitybuddy.AccountabilityBuddyApp
import dev.chr1shaefn3r.accountabilitybuddy.MainActivity
import dev.chr1shaefn3r.accountabilitybuddy.R
import dev.chr1shaefn3r.accountabilitybuddy.infrastructure.background.SessionReceiver
import dev.chr1shaefn3r.accountabilitybuddy.limits.application.AppQuota
import dev.chr1shaefn3r.accountabilitybuddy.limits.application.SessionOffer
import dev.chr1shaefn3r.accountabilitybuddy.limits.application.SessionStatus
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.UsageLevel
import dev.chr1shaefn3r.accountabilitybuddy.ui.LevelColors
import dev.chr1shaefn3r.accountabilitybuddy.ui.quotaDescription
import dev.chr1shaefn3r.accountabilitybuddy.ui.quotaShortText
import dev.chr1shaefn3r.accountabilitybuddy.ui.sessionTileDescription
import dev.chr1shaefn3r.accountabilitybuddy.ui.sessionTileText
import java.time.Duration

/** One app on the widget, with what is needed to draw it. */
data class WidgetApp(
    val quota: AppQuota,
    val label: String,
    val icon: Bitmap?,
)

/** What the widget shows. */
sealed interface WidgetContent {
    data object NoLimits : WidgetContent

    data object NoUsageAccess : WidgetContent

    data class Apps(
        val apps: List<WidgetApp>,
        val session: WidgetSession? = null,
    ) : WidgetContent
}

/** What the widget's session tile needs: whether a session can be started, of which length, or the running one. */
data class WidgetSession(
    val offer: SessionOffer,
    val defaultLength: Duration,
    val running: SessionStatus?,
)

/**
 * The home screen widget: the apps of the limits, each with the time it has left today.
 * Tapping an app opens it, but only while it has time left (see [OpenAppActivity]).
 */
class QuotaWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val content = load(context)
        provideContent { GlanceTheme { QuotaWidgetContent(content) } }
    }

    companion object {
        /** More apps than this never fit on a home screen widget. */
        private const val MAX_APPS = 12

        suspend fun load(context: Context): WidgetContent {
            val app = context.applicationContext as AccountabilityBuddyApp
            val quotas = AppQuota.of(app.limits.today())
            return when {
                quotas.isEmpty() -> WidgetContent.NoLimits
                !app.phone.hasUsageAccess -> WidgetContent.NoUsageAccess
                else ->
                    WidgetContent.Apps(
                        apps =
                            quotas
                                .take(
                                    MAX_APPS,
                                ).map { WidgetApp(it, app.phone.label(it.app), iconOf(context, it)) },
                        session =
                            WidgetSession(
                                offer = app.limits.sessionOffer.value,
                                defaultLength = app.preferences.defaultSessionLength.value,
                                running =
                                    app.limits.sessionStatuses.value
                                        .firstOrNull { it.session.isRunning },
                            ),
                    )
            }
        }

        /**
         * The app's own icon. An app without time left is shown greyed out, so that this
         * is not told by colour alone.
         */
        private fun iconOf(
            context: Context,
            quota: AppQuota,
        ): Bitmap? {
            val icon =
                try {
                    context.packageManager.getApplicationIcon(quota.app.packageName).toBitmap(ICON_PIXELS, ICON_PIXELS)
                } catch (_: PackageManager.NameNotFoundException) {
                    return null
                }
            if (quota.canOpen) return icon
            val greyedOut = createBitmap(ICON_PIXELS, ICON_PIXELS)
            val paint =
                Paint().apply {
                    colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
                    alpha = GREYED_OUT_ALPHA
                }
            Canvas(greyedOut).drawBitmap(icon, 0f, 0f, paint)
            return greyedOut
        }

        private const val ICON_PIXELS = 120
        private const val GREYED_OUT_ALPHA = 110
    }
}

class QuotaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuotaWidget()
}

@Composable
fun QuotaWidgetContent(content: WidgetContent) {
    val context = LocalContext.current
    Box(
        modifier =
            GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(android.R.dimen.system_app_widget_background_radius)
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .clickable(actionStartActivity<MainActivity>()),
        contentAlignment = Alignment.Center,
    ) {
        when (content) {
            WidgetContent.NoLimits -> Message(context.getString(R.string.widget_no_limits))
            WidgetContent.NoUsageAccess -> Message(context.getString(R.string.widget_no_usage_access))
            is WidgetContent.Apps -> AppsGrid(content.apps, content.session)
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text,
        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp, textAlign = TextAlign.Center),
        modifier = GlanceModifier.padding(horizontal = 8.dp),
    )
}

/**
 * The apps in a grid that follows the widget's size (see [WidgetGrid]): a larger widget
 * gets larger icons or more apps. A cell the apps do not need offers a session. The
 * last row is centred.
 */
@Composable
private fun AppsGrid(
    apps: List<WidgetApp>,
    session: WidgetSession?,
) {
    val grid = WidgetGrid.plan(apps.size, LocalSize.current, offerSession = session != null)
    val cells: List<WidgetApp?> = apps.take(grid.shown) + if (grid.sessionTile) listOf(null) else emptyList()
    Column(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        cells.chunked(grid.columns).forEach { row ->
            Row(
                modifier = GlanceModifier.fillMaxWidth().height(grid.cellHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                row.forEach { cell ->
                    if (cell !=
                        null
                    ) {
                        AppItem(cell, grid)
                    } else if (session != null) {
                        SessionItem(session, grid)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppItem(
    app: WidgetApp,
    grid: WidgetGrid,
) {
    val context = LocalContext.current
    val quota = app.quota
    val color = levelColor(quota.level)
    Column(
        modifier =
            GlanceModifier
                .width(grid.cellWidth)
                .fillMaxHeight()
                .clickable(actionStartActivity(OpenAppActivity.intentFor(context, quota.app))),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = app.icon?.let(::ImageProvider) ?: ImageProvider(R.drawable.ic_limits),
            contentDescription = quotaDescription(app.label, quota),
            modifier = GlanceModifier.size(grid.iconSize),
        )
        if (grid.showBar) {
            Spacer(GlanceModifier.height(3.dp))
            LinearProgressIndicator(
                progress = quota.usedShare,
                modifier = GlanceModifier.width(grid.iconSize + 4.dp).height(4.dp),
                color = color,
                backgroundColor = GlanceTheme.colors.surfaceVariant,
            )
        }
        if (grid.showText) {
            Text(
                quotaShortText(quota),
                style =
                    TextStyle(
                        color = if (quota.level == UsageLevel.NORMAL) GlanceTheme.colors.onSurface else color,
                        fontSize = if (grid.largeText) 13.sp else 11.sp,
                        fontWeight = if (quota.level == UsageLevel.NORMAL) FontWeight.Normal else FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
            )
        }
    }
}

/**
 * The session tile: starts a session of the default length with one tap, or shows what a
 * running session has left and opens the app, where it can be stopped.
 */
@Composable
private fun SessionItem(
    session: WidgetSession,
    grid: WidgetGrid,
) {
    val context = LocalContext.current
    val running = session.running.takeIf { session.offer == SessionOffer.ALREADY_RUNNING }
    val canStart = session.offer == SessionOffer.AVAILABLE
    val color =
        when {
            running != null -> levelColor(running.level)
            canStart -> GlanceTheme.colors.primary
            // Material's look of something switched off: the text colour at 38%.
            else -> ColorProvider(day = Color(DISABLED_ON_LIGHT), night = Color(DISABLED_ON_DARK))
        }
    val action =
        if (running != null) {
            actionStartActivity<MainActivity>()
        } else {
            actionSendBroadcast(SessionReceiver.startDefaultIntent(context))
        }
    Column(
        modifier = GlanceModifier.width(grid.cellWidth).fillMaxHeight().clickable(action),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(if (running != null) R.drawable.ic_limits else R.drawable.ic_session_start),
            contentDescription = sessionTileDescription(session.offer, session.defaultLength, running),
            modifier = GlanceModifier.size(grid.iconSize),
            colorFilter = ColorFilter.tint(color),
        )
        if (grid.showBar) {
            Spacer(GlanceModifier.height(3.dp))
            if (running != null) {
                LinearProgressIndicator(
                    progress = (running.used.toMillis().toFloat() / running.session.length.toMillis()).coerceIn(0f, 1f),
                    modifier = GlanceModifier.width(grid.iconSize + 4.dp).height(4.dp),
                    color = color,
                    backgroundColor = GlanceTheme.colors.surfaceVariant,
                )
            } else {
                Spacer(GlanceModifier.height(4.dp))
            }
        }
        if (grid.showText) {
            Text(
                sessionTileText(session.offer, session.defaultLength, running),
                style =
                    TextStyle(
                        color = color,
                        fontSize = if (grid.largeText) 13.sp else 11.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
            )
        }
    }
}

private const val DISABLED_ON_LIGHT = 0x611D1B20
private const val DISABLED_ON_DARK = 0x61E6E0E9

/** The same colours as on "My limits": the theme's colour, orange, dark orange, the theme's error colour. */
@Composable
private fun levelColor(level: UsageLevel): ColorProvider =
    when (level) {
        UsageLevel.NORMAL -> GlanceTheme.colors.primary
        UsageLevel.WARNING ->
            ColorProvider(
                day = Color(LevelColors.WARNING_ON_LIGHT),
                night = Color(LevelColors.WARNING_ON_DARK),
            )
        UsageLevel.LAST_WARNING ->
            ColorProvider(
                day = Color(LevelColors.LAST_WARNING_ON_LIGHT),
                night = Color(LevelColors.LAST_WARNING_ON_DARK),
            )
        UsageLevel.REACHED -> GlanceTheme.colors.error
    }
