package dev.chr1shaefn3r.accountabilitybuddy.infrastructure.persistence

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.AnnouncedWarnings
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.Day
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.PendingReport
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.UsageLevel
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PreferencesTest {
    private val context: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun `nothing was announced to begin with`() {
        assertEquals(AnnouncedWarnings.NONE, Preferences(context).announcedWarnings)
    }

    @Test
    fun `announced warnings are remembered, also after the app was closed`() {
        val announced =
            AnnouncedWarnings(
                Day(LocalDate.of(2026, 11, 12)),
                mapOf(
                    "0b6d5c7e-limit" to UsageLevel.WARNING,
                    "a=b" to UsageLevel.LAST_WARNING,
                    "reached" to UsageLevel.REACHED,
                    "calm" to UsageLevel.NORMAL,
                ),
            )

        Preferences(context).announcedWarnings = announced

        assertEquals(announced, Preferences(context).announcedWarnings)
    }

    @Test
    fun `the last closed day and the display name are remembered`() {
        val preferences = Preferences(context)

        preferences.lastClosedDay = Day(LocalDate.of(2026, 11, 11))
        preferences.displayName = "Alex"

        assertEquals(Day(LocalDate.of(2026, 11, 11)), Preferences(context).lastClosedDay)
        assertEquals("Alex", Preferences(context).displayName)
    }

    @Test
    fun `reports that are still to be sent are remembered, also after the app was closed`() {
        val reachedAt = Instant.parse("2026-11-12T20:00:00Z")
        val pending =
            listOf(
                PendingReport(
                    "limit-1",
                    "Social \"Media\"",
                    Duration.ofHours(1),
                    reachedAt,
                    reachedAt.plusSeconds(720),
                ),
                PendingReport("session-1", "Session", Duration.ofMinutes(15), reachedAt, reachedAt.plusSeconds(180)),
            )
        assertEquals(emptyList(), Preferences(context).pendingReports)

        Preferences(context).pendingReports = pending

        assertEquals(pending, Preferences(context).pendingReports)
    }

    @Test
    fun `the default session length is 15 minutes until it is changed`() {
        assertEquals(Duration.ofMinutes(15), Preferences(context).defaultSessionLength.value)
    }

    @Test
    fun `a changed default session length is remembered, also after the app was closed`() {
        val preferences = Preferences(context)

        preferences.changeDefaultSessionLength(Duration.ofMinutes(25))

        assertEquals(Duration.ofMinutes(25), preferences.defaultSessionLength.value)
        assertEquals(Duration.ofMinutes(25), Preferences(context).defaultSessionLength.value)
    }

    @Test
    fun `a default session length must be a length a session can have`() {
        val preferences = Preferences(context)

        assertFailsWith<IllegalArgumentException> { preferences.changeDefaultSessionLength(Duration.ZERO) }
        assertFailsWith<IllegalArgumentException> { preferences.changeDefaultSessionLength(Duration.ofHours(25)) }
        assertEquals(Duration.ofMinutes(15), preferences.defaultSessionLength.value)
    }
}
