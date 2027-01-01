package com.legumlex.client.push

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.RemoteMessage
import com.legumlex.client.MainActivity
import com.legumlex.client.R
import com.pusher.pushnotifications.fcm.MessagingService

/**
 * Beams hands us the FCM payload via [MessagingService.onMessageReceived].
 * Beams doesn't display anything itself; FCM's auto-display is foreground-
 * skipping and OEM-flaky, so we post the notification ourselves to make
 * behavior identical in foreground, background, and killed state.
 *
 * Data payload routing convention (mirrors server-side push_helper):
 *   route=consultation, consultation_id=42, kind=reply | doc_request | ...
 *   route=invoice,      invoice_id=17
 *   route=hearing,      hearing_id=99
 *   route=project,      project_id=12   (a stage moved, concluded, or needs the client)
 */
class ClientFcmService : MessagingService() {

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        val notif = remoteMessage.notification
        val data  = remoteMessage.data
        val title = notif?.title ?: data["title"] ?: "Legum Lex"
        val body  = notif?.body  ?: data["body"]  ?: ""

        // REQ-087 A2: the same alert never shows twice (it may reach the device by interest and by user).
        if (!SeenAlerts.firstTime(data["alert_id"])) return
        // REQ-087 A4: a push for another account on this phone says so, and a tap opens the account switcher, not this session.
        val signed = kotlinx.coroutines.runBlocking { com.legumlex.client.data.auth.TokenStore(applicationContext).accountKey() }.substringAfter('-', "")
        if (isForOtherAccount(data, signed)) { showForOtherAccount(remoteMessage, title); return }
        // A push for a workspace this person no longer holds is not shown (the server drops these too).
        if (data["route"] != "associate" && com.legumlex.client.feature.workspace.workspaceForPush(data["workspace"], com.legumlex.client.feature.workspace.WorkspaceSession.workspaces.value,
                com.legumlex.client.feature.workspace.WorkspaceSession.mode.value) == com.legumlex.client.feature.workspace.PushRoute.Drop) return

        Log.d(TAG, "show: $title | $body data=$data")

        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            // Forward the data payload so the Activity / NavGraph can route.
            // The route key tells the activity which detail to deep-link to;
            // see the deep-link uri builder below.
            data.forEach { (k, v) -> putExtra(k, v) }
            // Deep-link URI lets Compose Navigation's handleDeepLink pick the
            // right destination without us having to special-case routing in
            // MainActivity. Fall back to no data if we don't recognise route.
            buildDeepLinkUri(data)?.let { setData(it) }
        }
        val pi = PendingIntent.getActivity(
            applicationContext, notificationId(remoteMessage), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val channel = PushSetup.channelFor(data)
        val builder = NotificationCompat.Builder(applicationContext, channel)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
        // REQ-183: an alert names its side.
        com.legumlex.client.feature.workspace.alertSide(data["workspace"], title)?.let { builder.setSubText(it) }

        // AHC-funnel-specific embellishments. The server's push_helper sends
        // route=ahc with kind=progress|ready|advocate_question for the three
        // funnel notification variants in the design.
        if (data["route"] == "ahc") {
            when (data["kind"]) {
                "progress" -> {
                    val pct = data["progress"]?.toIntOrNull() ?: 0
                    builder.setProgress(100, pct, /* indeterminate = */ pct == 0)
                    builder.setOngoing(true)
                    builder.setAutoCancel(false)
                }
                "ready" -> {
                    builder.addAction(0, "View report", pi)
                }
                "advocate_question" -> {
                    builder.addAction(0, "Reply", pi)
                    builder.addAction(0, "View", pi)
                }
            }
        }

        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // A counsel alert (REQ-038 038.1) is posted under its stable alert_id, so the same alert never shows twice, and grouped.
        if (com.legumlex.client.feature.board.isCounselAlert(data)) {
            builder.setGroup(COUNSEL_GROUP)
            nm.notify(data["alert_id"], ALERT_ID, builder.build())
            // REQ-087 A7: the group summary opens the Alerts list, not the newest alert.
            val listIntent = Intent(applicationContext, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("workspace", "counsel")
                setData(Uri.parse(com.legumlex.client.feature.board.COUNSEL_ALERTS_LINK))
            }
            val listPi = PendingIntent.getActivity(applicationContext, ALERT_ID, listIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val summary = NotificationCompat.Builder(applicationContext, channel)
                .setSmallIcon(R.drawable.ic_stat_notification).setContentTitle("Counsel Alerts")
                .setGroup(COUNSEL_GROUP).setGroupSummary(true).setAutoCancel(true).setContentIntent(listPi).build()
            nm.notify(COUNSEL_GROUP, ALERT_ID, summary)
            return
        }
        nm.notify(notificationId(remoteMessage), builder.build())
    }

    private fun showForOtherAccount(m: RemoteMessage, title: String) {
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_OTHER_ACCOUNT, "1")
            // REQ-178: kept so the alert opens once its own account is signed in. No data URI here: it would open in this session.
            m.data.forEach { (k, v) -> putExtra(k, v) }
        }
        val pi = PendingIntent.getActivity(applicationContext, notificationId(m), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(applicationContext, PushSetup.channelFor(m.data))
            .setSmallIcon(R.drawable.ic_stat_notification).setContentTitle("For your other account").setContentText(title)
            .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(pi).build()
        (applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(notificationId(m), n)
    }

    /**
     * Build a `legumlex://...` URI from the data payload so the Compose
     * NavController can deep-link straight to the right detail screen via
     * the existing navDeepLink registrations.
     */
    private fun buildDeepLinkUri(data: Map<String, String>): Uri? {
        // REQ-178: a counsel tap carries no URI: MainActivity builds it from the extras and opens it once. A URI here is also followed by
        // NavHost itself, which restarts the task for a notification's intent, and the alert was then handled twice.
        if (data["workspace"] == "counsel") return null
        return when (data["route"]) {
            "consultation" -> data["consultation_id"]
                ?.takeIf { it.isNotBlank() }
                ?.let { Uri.parse("legumlex://consultation/$it") }
            "invoice" -> data["invoice_id"]
                ?.takeIf { it.isNotBlank() }
                ?.let { Uri.parse("legumlex://invoice/$it") }
            "hearing" -> data["hearing_id"]
                ?.takeIf { it.isNotBlank() }
                ?.let { Uri.parse("legumlex://hearing/$it") }
            "profile" -> Uri.parse("legumlex://profile")
            "project" -> data["project_id"]
                ?.takeIf { it.isNotBlank() }
                ?.let { Uri.parse("legumlex://project/$it") }
            else -> null
        }
    }

    /**
     * Stable id per (route, target) so duplicate pushes about the same thing
     * (e.g. multiple replies in a thread before the user taps) collapse into
     * one notification instead of stacking. Falls back to a unique id when
     * route/target isn't present.
     */
    private fun notificationId(m: RemoteMessage): Int {
        val key = (m.data["route"] ?: "?") + ":" + (
            m.data["consultation_id"]
                ?: m.data["invoice_id"]
                ?: m.data["hearing_id"]
                ?: m.data["project_id"]
                ?: System.currentTimeMillis().toString()
        )
        return key.hashCode()
    }

    private companion object {
        const val TAG = "ClientFcm"
        const val COUNSEL_GROUP = "counsel_alerts"
        const val ALERT_ID = 38_1
    }
}
