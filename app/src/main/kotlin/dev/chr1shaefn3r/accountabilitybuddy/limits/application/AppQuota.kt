package dev.chr1shaefn3r.accountabilitybuddy.limits.application

import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.AppId
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.UsageLevel
import java.time.Duration

/**
 * How much time an app has left today: the quota of the tightest limit it belongs to.
 * This is what the home screen widget shows per app.
 */
data class AppQuota(
    val app: AppId,
    val level: UsageLevel,
    val left: Duration,
    /** The share of the tightest limit that is used up, from 0 to 1. */
    val usedShare: Float,
) {
    /** An app is opened from the widget only while it has time left. */
    val canOpen: Boolean get() = level != UsageLevel.REACHED

    companion object {
        /** One quota per app of [limits], in the order of the limits and of the apps within them. */
        fun of(limits: List<LimitStatus>): List<AppQuota> =
            limits
                .flatMap { status ->
                    status.limit.apps
                        .sortedBy { it.packageName }
                        .map { it to quotaOf(status) }
                }.groupBy({ it.first }, { it.second })
                .map { (app, quotas) -> quotas.maxWith(TIGHTEST_LAST).copy(app = app) }

        private fun quotaOf(status: LimitStatus): AppQuota {
            val budget = status.limit.budget
            val level = status.level
            val left =
                if (level ==
                    UsageLevel.REACHED
                ) {
                    Duration.ZERO
                } else {
                    (budget - status.used).coerceAtLeast(Duration.ZERO)
                }
            val share =
                if (level ==
                    UsageLevel.REACHED
                ) {
                    1f
                } else {
                    (status.used.toMillis().toFloat() / budget.toMillis()).coerceIn(0f, 1f)
                }
            return AppQuota(AppId(""), level, left, share)
        }

        private fun Duration.coerceAtLeast(minimum: Duration): Duration = if (this < minimum) minimum else this

        /** The tightest quota compares greatest: the higher level, then the less time left. */
        private val TIGHTEST_LAST = compareBy<AppQuota>({ it.level }, { -it.left.toMillis() })
    }
}
