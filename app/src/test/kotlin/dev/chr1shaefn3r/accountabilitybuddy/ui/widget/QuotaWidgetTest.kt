package dev.chr1shaefn3r.accountabilitybuddy.ui.widget

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.testing.unit.hasSendBroadcastAction
import androidx.glance.appwidget.testing.unit.hasStartActivityClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasAnyDescendant
import androidx.glance.testing.unit.hasContentDescription
import androidx.glance.testing.unit.hasContentDescriptionEqualTo
import androidx.glance.testing.unit.hasStartActivityClickAction
import androidx.glance.testing.unit.hasText
import androidx.glance.testing.unit.hasTextEqualTo
import androidx.test.core.app.ApplicationProvider
import dev.chr1shaefn3r.accountabilitybuddy.MainActivity
import dev.chr1shaefn3r.accountabilitybuddy.TestApp
import dev.chr1shaefn3r.accountabilitybuddy.infrastructure.background.SessionReceiver
import dev.chr1shaefn3r.accountabilitybuddy.limits.application.AppQuota
import dev.chr1shaefn3r.accountabilitybuddy.limits.application.SessionOffer
import dev.chr1shaefn3r.accountabilitybuddy.limits.application.SessionStatus
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.AppId
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.Session
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.SessionId
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.UsageLevel
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.test.Test

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = TestApp::class)
class QuotaWidgetTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val twoByOne = DpSize(130.dp, 70.dp)

    private fun app(
        name: String,
        level: UsageLevel,
        left: Duration,
        share: Float,
    ) = WidgetApp(
        AppQuota(AppId("com.example.$name"), level, left, share),
        name.replaceFirstChar(Char::uppercase),
        null,
    )

    private val threeApps =
        WidgetContent.Apps(
            listOf(
                app("browser", UsageLevel.NORMAL, Duration.ofMinutes(42), 0.3f),
                app("instagram", UsageLevel.WARNING, Duration.ofMinutes(5), 0.83f),
                app("tiktok", UsageLevel.REACHED, Duration.ZERO, 1f),
            ),
        )

    @Test
    fun `each app is shown with the time it has left`() =
        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(twoByOne)
            provideComposable { QuotaWidgetContent(threeApps) }

            onNode(hasTextEqualTo("42m")).assertExists()
            onNode(hasTextEqualTo("5m")).assertExists()
            onNode(hasTextEqualTo("0m")).assertExists()
        }

    @Test
    fun `each app tells a screen reader its level and what is left`() =
        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(twoByOne)
            provideComposable { QuotaWidgetContent(threeApps) }

            onNode(hasContentDescriptionEqualTo("Browser: 42m left")).assertExists()
            onNode(hasContentDescriptionEqualTo("Instagram: warning, 5m left")).assertExists()
            onNode(hasContentDescriptionEqualTo("Tiktok: no time left today")).assertExists()
        }

    @Test
    fun `tapping an app goes through the check whether it has time left, also when it has none`() =
        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(twoByOne)
            provideComposable { QuotaWidgetContent(threeApps) }

            for (name in listOf("browser", "instagram", "tiktok")) {
                val intent = OpenAppActivity.intentFor(context, AppId("com.example.$name"))
                onNode(
                    hasStartActivityClickAction(
                        intent,
                    ).and(hasAnyDescendant(hasContentDescription(name, ignoreCase = true))),
                ).assertExists()
            }
        }

    @Test
    fun `a low widget leaves out the minutes, the icons stay`() =
        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(DpSize(130.dp, 48.dp))
            provideComposable { QuotaWidgetContent(threeApps) }

            onNode(hasTextEqualTo("42m")).assertDoesNotExist()
            onNode(hasContentDescriptionEqualTo("Browser: 42m left")).assertExists()
        }

    @Test
    fun `a narrow widget stacks the apps rather than leave one out`() =
        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(DpSize(72.dp, 70.dp))
            provideComposable { QuotaWidgetContent(threeApps) }

            onNode(hasContentDescriptionEqualTo("Browser: 42m left")).assertExists()
            onNode(hasContentDescriptionEqualTo("Instagram: warning, 5m left")).assertExists()
            onNode(hasContentDescriptionEqualTo("Tiktok: no time left today")).assertExists()
        }

    @Test
    fun `a tiny widget shows as many apps as fit`() =
        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(DpSize(48.dp, 48.dp))
            provideComposable { QuotaWidgetContent(threeApps) }

            onNode(hasContentDescriptionEqualTo("Browser: 42m left")).assertExists()
            onNode(hasContentDescriptionEqualTo("Instagram: warning, 5m left")).assertDoesNotExist()
        }

    @Test
    fun `a 2x2 widget shows all apps with their minutes`() =
        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(DpSize(130.dp, 150.dp))
            provideComposable { QuotaWidgetContent(threeApps) }

            onNode(hasTextEqualTo("42m")).assertExists()
            onNode(hasTextEqualTo("5m")).assertExists()
            onNode(hasTextEqualTo("0m")).assertExists()
        }

    @Test
    fun `without limits the widget says how to fill it, and opens the app`() =
        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(twoByOne)
            provideComposable { QuotaWidgetContent(WidgetContent.NoLimits) }

            onNode(hasText("Set a limit to see it here")).assertExists()
            onNode(hasStartActivityClickAction<MainActivity>()).assertExists()
        }

    @Test
    fun `without usage access the widget says so`() =
        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(twoByOne)
            provideComposable { QuotaWidgetContent(WidgetContent.NoUsageAccess) }

            onNode(hasText("Open the app to allow usage access")).assertExists()
        }

    // ---- Session tile ---------------------------------------------------------------

    private val twoByTwo = DpSize(130.dp, 150.dp)
    private val quarter = Duration.ofMinutes(15)

    private fun withSession(
        offer: SessionOffer,
        running: SessionStatus? = null,
    ) = threeApps.copy(session = WidgetSession(offer, quarter, running))

    @Test
    fun `a 2x2 widget with three apps offers a session of the default length`() =
        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(twoByTwo)
            provideComposable { QuotaWidgetContent(withSession(SessionOffer.AVAILABLE)) }

            onNode(hasContentDescriptionEqualTo("Start a 15m session")).assertExists()
            onNode(hasTextEqualTo("15m")).assertExists()
            onNode(
                hasSendBroadcastAction(SessionReceiver.startDefaultIntent(context))
                    .and(hasAnyDescendant(hasContentDescriptionEqualTo("Start a 15m session"))),
            ).assertExists()
        }

    @Test
    fun `a 2x1 widget with three apps has no room for the session tile`() =
        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(twoByOne)
            provideComposable { QuotaWidgetContent(withSession(SessionOffer.AVAILABLE)) }

            onNode(hasContentDescriptionEqualTo("Start a 15m session")).assertDoesNotExist()
            onNode(hasContentDescriptionEqualTo("Tiktok: no time left today")).assertExists()
        }

    @Test
    fun `while a session runs the tile shows what it has left and opens the app`() =
        runGlanceAppWidgetUnitTest {
            val started = java.time.Instant.parse("2026-12-01T20:00:00Z")
            val running = SessionStatus(Session(SessionId("1"), quarter, started), Duration.ofMinutes(7))
            setContext(context)
            setAppWidgetSize(twoByTwo)
            provideComposable { QuotaWidgetContent(withSession(SessionOffer.ALREADY_RUNNING, running)) }

            onNode(hasContentDescriptionEqualTo("Session: 8m left")).assertExists()
            onNode(hasTextEqualTo("8m")).assertExists()
            // The tile opens the app, and so does the widget around it.
            onAllNodes(
                hasStartActivityClickAction<MainActivity>()
                    .and(hasAnyDescendant(hasContentDescriptionEqualTo("Session: 8m left"))),
            ).assertCountEquals(2)
            onNode(hasSendBroadcastAction(SessionReceiver.startDefaultIntent(context))).assertDoesNotExist()
        }

    @Test
    fun `when all limits are reached the tile says that no session can be started`() =
        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(twoByTwo)
            provideComposable { QuotaWidgetContent(withSession(SessionOffer.ALL_LIMITS_REACHED)) }

            onNode(
                hasContentDescriptionEqualTo("No session can be started: all your limits are reached"),
            ).assertExists()
        }
}
