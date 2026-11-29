package dev.chr1shaefn3r.accountabilitybuddy.ui.widget

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Looper
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import dev.chr1shaefn3r.accountabilitybuddy.TestApp
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.AppId
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.Limit
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.LimitId
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import org.robolectric.shadows.ShadowUsageStatsManager
import java.time.Duration
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Tapping an app on the widget: it opens only while the app has time left. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = TestApp::class)
class OpenAppActivityTest {
    private val app: TestApp get() = ApplicationProvider.getApplicationContext()
    private val video = AppId("com.example.video")
    private val tenMinutes = Limit(LimitId("video"), "Video", Duration.ofMinutes(10), setOf(video))

    @Before
    fun setUp() {
        shadowOf(app.getSystemService(AppOpsManager::class.java))
            .setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_ALLOWED)
        install(video, "Video Player")
    }

    private fun install(
        id: AppId,
        label: String,
    ) {
        val application =
            ApplicationInfo().apply {
                packageName = id.packageName
                nonLocalizedLabel = label
            }
        val packages = shadowOf(app.packageManager)
        packages.installPackage(
            PackageInfo().apply {
                packageName = id.packageName
                applicationInfo = application
            },
        )
        val launcher = ComponentName(id.packageName, "${id.packageName}.Main")
        packages.addOrUpdateActivity(
            ActivityInfo().apply {
                packageName = id.packageName
                name = launcher.className
                applicationInfo = application
                nonLocalizedLabel = label
                exported = true
            },
        )
        packages.addIntentFilterForActivity(
            launcher,
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
        )
    }

    private fun videoWasUsedFor(duration: Duration) {
        val closed = app.clock.instant().minusSeconds(30)
        val usage = shadowOf(app.getSystemService(UsageStatsManager::class.java))
        listOf(
            closed.minus(duration) to UsageEvents.Event.ACTIVITY_RESUMED,
            closed to UsageEvents.Event.ACTIVITY_PAUSED,
        ).forEach { (at, type) ->
            usage.addEvent(
                ShadowUsageStatsManager.EventBuilder
                    .buildEvent()
                    .setTimeStamp(at.toEpochMilli())
                    .setPackage(video.packageName)
                    .setClass("Player")
                    .setEventType(type)
                    .build(),
            )
        }
    }

    /** Taps the app on the widget and returns what was started, once the step is done. */
    private fun tap(target: AppId): Intent? {
        val activity =
            Robolectric.buildActivity(OpenAppActivity::class.java, OpenAppActivity.intentFor(app, target)).setup().get()
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (!activity.isFinishing && System.nanoTime() < deadline) {
            Thread.sleep(20)
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertTrue(activity.isFinishing, "the step leaves no screen behind")
        return shadowOf(activity).nextStartedActivity
    }

    @Test
    fun `an app with time left is opened`() {
        videoWasUsedFor(Duration.ofMinutes(3))
        runBlocking { app.limits.save(tenMinutes) }

        val started = tap(video)

        assertEquals(video.packageName, started?.component?.packageName)
    }

    @Test
    fun `an app in the last warning is still opened`() {
        videoWasUsedFor(Duration.ofSeconds(9 * 60 + 40))
        runBlocking { app.limits.save(tenMinutes) }

        assertEquals(video.packageName, tap(video)?.component?.packageName)
    }

    @Test
    fun `an app without time left is not opened, and the sender is told why`() {
        videoWasUsedFor(Duration.ofMinutes(11))
        runBlocking { app.limits.save(tenMinutes) }

        val started = tap(video)

        assertNull(started)
        assertEquals("Video Player: no time left today", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `an app that no limit applies to any more is opened`() {
        val started = tap(video)

        assertEquals(video.packageName, started?.component?.packageName)
    }

    @Test
    fun `an app that is no longer installed is not opened`() {
        val gone = AppId("com.example.gone")

        assertNull(tap(gone))
        assertEquals("com.example.gone cannot be opened", ShadowToast.getTextOfLatestToast())
    }
}
