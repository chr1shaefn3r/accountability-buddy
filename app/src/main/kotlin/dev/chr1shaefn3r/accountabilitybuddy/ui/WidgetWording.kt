package dev.chr1shaefn3r.accountabilitybuddy.ui

import dev.chr1shaefn3r.accountabilitybuddy.limits.application.AppQuota
import dev.chr1shaefn3r.accountabilitybuddy.limits.application.SessionOffer
import dev.chr1shaefn3r.accountabilitybuddy.limits.application.SessionStatus
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.UsageLevel
import java.time.Duration

// The words of the home screen widget, and of what its taps answer.

/** The few characters under an app on the widget: the time it has left today. */
fun quotaShortText(quota: AppQuota): String =
    when {
        !quota.canOpen -> "0m"
        quota.left < Duration.ofMinutes(1) -> "<1m"
        else -> quota.left.asText()
    }

/** What a screen reader says about an app on the widget. */
fun quotaDescription(
    label: String,
    quota: AppQuota,
): String =
    when (quota.level) {
        UsageLevel.REACHED -> "$label: no time left today"
        UsageLevel.NORMAL -> "$label: ${leftText(quota.left)}"
        else -> "$label: ${quota.level.asText().lowercase()}, ${leftText(quota.left)}"
    }

/** Why an app was not opened from the widget. */
fun noTimeLeftText(label: String): String = "$label: no time left today"

/** The few characters under the widget's session tile: the length to start, or what a running session has left. */
fun sessionTileText(
    offer: SessionOffer,
    defaultLength: Duration,
    running: SessionStatus?,
): String {
    if (offer != SessionOffer.ALREADY_RUNNING || running == null) return defaultLength.asText()
    val left = running.session.length - running.used
    return when {
        running.session.isUsedUp || left <= Duration.ZERO -> "0m"
        left < Duration.ofMinutes(1) -> "<1m"
        else -> left.asText()
    }
}

/** What a screen reader says about the widget's session tile. */
fun sessionTileDescription(
    offer: SessionOffer,
    defaultLength: Duration,
    running: SessionStatus?,
): String =
    when {
        offer == SessionOffer.ALREADY_RUNNING && running != null -> {
            val left = running.session.length - running.used
            if (running.session.isUsedUp ||
                left <= Duration.ZERO
            ) {
                "Session: no time left"
            } else {
                "Session: ${leftText(left)}"
            }
        }
        offer == SessionOffer.ALL_LIMITS_REACHED -> "No session can be started: all your limits are reached"
        else -> "Start a ${defaultLength.asText()} session"
    }

fun sessionStartedText(length: Duration): String = "Session of ${length.asText()} started"

/** Why a session could not be started. */
fun sessionNotStartedText(offer: SessionOffer): String =
    when (offer) {
        SessionOffer.ALL_LIMITS_REACHED -> "All your limits are reached, so no session can be started today."
        SessionOffer.ALREADY_RUNNING -> "A session is already running."
        SessionOffer.NO_LIMITS -> "Set a limit first: a session counts the apps of your limits."
        SessionOffer.AVAILABLE -> ""
    }
