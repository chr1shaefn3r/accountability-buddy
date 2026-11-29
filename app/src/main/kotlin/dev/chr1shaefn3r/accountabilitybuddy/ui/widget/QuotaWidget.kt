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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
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
import dev.chr1shaefn3r.accountabilitybuddy.limits.application.AppQuota
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.UsageLevel
import dev.chr1shaefn3r.accountabilitybuddy.ui.LevelColors
import dev.chr1shaefn3r.accountabilitybuddy.ui.quotaDescription
import dev.chr1shaefn3r.accountabilitybuddy.ui.quotaShortText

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
    ) : WidgetContent
}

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
        /** More apps than this never fit next to each other on a home screen. */
        private const val MAX_APPS = 6

        suspend fun load(context: Context): WidgetContent {
            val app = context.applicationContext as AccountabilityBuddyApp
            val quotas = AppQuota.of(app.limits.today())
            return when {
                quotas.isEmpty() -> WidgetContent.NoLimits
                !app.phone.hasUsageAccess -> WidgetContent.NoUsageAccess
                else ->
                    WidgetContent.Apps(
                        quotas.take(MAX_APPS).map { WidgetApp(it, app.phone.label(it.app), iconOf(context, it)) },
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
            is WidgetContent.Apps -> AppsRow(content.apps)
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

private val ITEM_MIN_WIDTH = 32.dp
private val BAR_HEIGHT = 4.dp
private val TEXT_HEIGHT = 15.dp
private val MIN_ICON = 20.dp
private val MAX_ICON = 40.dp

/** The apps side by side, as many as fit. The bar and the text are left out when the widget is too low for them. */
@Composable
private fun AppsRow(apps: List<WidgetApp>) {
    val size = LocalSize.current
    val fitting = ((size.width - 8.dp) / ITEM_MIN_WIDTH).toInt().coerceIn(1, apps.size)
    val showBar = size.height >= 44.dp
    val showText = size.height >= 56.dp
    val itemWidth = (size.width - 8.dp) / fitting
    val heightForIcon =
        size.height - 8.dp - (if (showBar) BAR_HEIGHT + 3.dp else 0.dp) - (if (showText) TEXT_HEIGHT else 0.dp)
    val iconSize = minOf(heightForIcon, itemWidth - 6.dp, MAX_ICON).coerceAtLeast(MIN_ICON)
    Row(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        apps.take(fitting).forEach { AppItem(it, iconSize, showBar, showText, GlanceModifier.defaultWeight()) }
    }
}

@Composable
private fun AppItem(
    app: WidgetApp,
    iconSize: Dp,
    showBar: Boolean,
    showText: Boolean,
    modifier: GlanceModifier,
) {
    val context = LocalContext.current
    val quota = app.quota
    val color = levelColor(quota.level)
    Column(
        modifier =
            modifier.fillMaxHeight().clickable(
                actionStartActivity(OpenAppActivity.intentFor(context, quota.app)),
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = app.icon?.let(::ImageProvider) ?: ImageProvider(R.drawable.ic_limits),
            contentDescription = quotaDescription(app.label, quota),
            modifier = GlanceModifier.size(iconSize),
        )
        if (showBar) {
            Spacer(GlanceModifier.height(3.dp))
            LinearProgressIndicator(
                progress = quota.usedShare,
                modifier = GlanceModifier.width(iconSize + 4.dp).height(BAR_HEIGHT),
                color = color,
                backgroundColor = GlanceTheme.colors.surfaceVariant,
            )
        }
        if (showText) {
            Text(
                quotaShortText(quota),
                style =
                    TextStyle(
                        color = if (quota.level == UsageLevel.NORMAL) GlanceTheme.colors.onSurface else color,
                        fontSize = 11.sp,
                        fontWeight = if (quota.level == UsageLevel.NORMAL) FontWeight.Normal else FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
            )
        }
    }
}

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
