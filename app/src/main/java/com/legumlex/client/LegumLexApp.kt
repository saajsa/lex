package com.legumlex.client

import android.app.Application
import android.app.NotificationManager
import androidx.core.content.getSystemService
import com.legumlex.client.push.PushSetup
import com.razorpay.Checkout

class LegumLexApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // REQ-055: the demo's error reports (nothing is saved or sent outside a demo sign-in).
        com.legumlex.client.feature.demo.ErrorReports.install(this)
        // Hearing reminders come from the firm, by email and push; the app's
        // own alarms never fired. Installs that created their channel lose it.
        getSystemService<NotificationManager>()?.deleteNotificationChannel("hearing_reminders")
        // Beams / FCM bootstrap — no-op if BEAMS_INSTANCE_ID is blank,
        // so dev builds without push configured still run cleanly.
        PushSetup.init(this)
        PushSetup.resume(this)
        // Razorpay's sheet loads faster on first use when warmed (its docs ask for it).
        Checkout.preload(applicationContext)
    }
}
