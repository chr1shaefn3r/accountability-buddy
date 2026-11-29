package dev.chr1shaefn3r.accountabilitybuddy.ui.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import dev.chr1shaefn3r.accountabilitybuddy.AccountabilityBuddyApp
import dev.chr1shaefn3r.accountabilitybuddy.limits.application.AppQuota
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.AppId
import dev.chr1shaefn3r.accountabilitybuddy.ui.noTimeLeftText
import kotlinx.coroutines.launch

/**
 * Opens an app from the widget, but only while it has time left. It has no screen of its
 * own: it looks at today's usage, then either opens the app or says why not, and is gone.
 */
class OpenAppActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target = intent.data?.schemeSpecificPart?.let(::AppId)
        if (target == null) {
            finish()
            return
        }
        lifecycleScope.launch {
            open(target)
            finish()
        }
    }

    private suspend fun open(target: AppId) {
        val app = application as AccountabilityBuddyApp
        val label = app.phone.label(target)
        // Looked at afresh: the widget may show a state that is a few seconds old.
        val quota = AppQuota.of(app.limits.today()).firstOrNull { it.app == target }
        if (quota?.canOpen == false) {
            Toast.makeText(this, noTimeLeftText(label), Toast.LENGTH_SHORT).show()
            return
        }
        val launch = packageManager.getLaunchIntentForPackage(target.packageName)
        if (launch == null) {
            Toast.makeText(this, "$label cannot be opened", Toast.LENGTH_SHORT).show()
            return
        }
        startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    companion object {
        /** One intent per app: the app is in the data, so that each icon gets its own tap action. */
        fun intentFor(
            context: Context,
            app: AppId,
        ): Intent =
            Intent(context, OpenAppActivity::class.java).setData(Uri.fromParts("package", app.packageName, null))
    }
}
