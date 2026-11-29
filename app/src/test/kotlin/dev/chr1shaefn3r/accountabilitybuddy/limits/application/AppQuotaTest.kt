package dev.chr1shaefn3r.accountabilitybuddy.limits.application

import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.AppId
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.Limit
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.LimitId
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.UsageLevel
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppQuotaTest {
    private val instagram = AppId("instagram")
    private val tiktok = AppId("tiktok")
    private val browser = AppId("browser")
    private val hour = Duration.ofHours(1)

    private fun status(
        name: String,
        budget: Duration,
        used: Duration,
        apps: Set<AppId>,
        hit: Boolean = used >= budget,
    ) = LimitStatus(Limit(LimitId(name), name, budget, apps), used, hit)

    @Test
    fun `each app of a limit has the limit's quota`() {
        val quotas = AppQuota.of(listOf(status("Social", hour, Duration.ofMinutes(48), setOf(instagram))))

        assertEquals(
            listOf(AppQuota(instagram, UsageLevel.WARNING, left = Duration.ofMinutes(12), usedShare = 0.8f)),
            quotas,
        )
    }

    @Test
    fun `apps are listed in the order of their limits, each once`() {
        val quotas =
            AppQuota.of(
                listOf(
                    status("Browsing", hour, Duration.ZERO, setOf(browser)),
                    status("Social", hour, Duration.ZERO, setOf(instagram, tiktok)),
                    status("Videos", hour, Duration.ZERO, setOf(tiktok)),
                ),
            )

        assertEquals(listOf(browser, instagram, tiktok), quotas.map { it.app })
    }

    @Test
    fun `an app in several limits has the quota of the tightest one`() {
        val quotas =
            AppQuota.of(
                listOf(
                    status("Social", hour, Duration.ofMinutes(30), setOf(instagram, tiktok)),
                    status("Videos", Duration.ofMinutes(20), Duration.ofMinutes(19), setOf(tiktok)),
                ),
            )

        val forTiktok = quotas.single { it.app == tiktok }
        assertEquals(UsageLevel.LAST_WARNING, forTiktok.level)
        assertEquals(Duration.ofMinutes(1), forTiktok.left)
        assertEquals(UsageLevel.NORMAL, quotas.single { it.app == instagram }.level)
    }

    @Test
    fun `an app whose limit is reached cannot be opened and has nothing left`() {
        val quota = AppQuota.of(listOf(status("Social", hour, Duration.ofMinutes(75), setOf(instagram)))).single()

        assertEquals(UsageLevel.REACHED, quota.level)
        assertEquals(Duration.ZERO, quota.left)
        assertEquals(1f, quota.usedShare)
        assertFalse(quota.canOpen)
    }

    @Test
    fun `an app with time left can be opened, also in the last warning`() {
        val quota = AppQuota.of(listOf(status("Social", hour, Duration.ofMinutes(58), setOf(instagram)))).single()

        assertEquals(UsageLevel.LAST_WARNING, quota.level)
        assertTrue(quota.canOpen)
    }

    @Test
    fun `a limit raised after it was hit gives its apps time again`() {
        val quota =
            AppQuota
                .of(
                    listOf(
                        status("Social", hour.multipliedBy(2), Duration.ofMinutes(65), setOf(instagram), hit = false),
                    ),
                ).single()

        assertEquals(UsageLevel.NORMAL, quota.level)
        assertEquals(Duration.ofMinutes(55), quota.left)
        assertTrue(quota.canOpen)
    }

    @Test
    fun `without limits there are no quotas`() {
        assertEquals(emptyList(), AppQuota.of(emptyList()))
    }
}
