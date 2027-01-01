package com.legumlex.client.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.util.Log
import com.legumlex.client.BuildConfig
import com.pusher.pushnotifications.PushNotifications
import kotlinx.coroutines.launch

/**
 * Pusher Beams bootstrap for the client app.
 *
 * Beams uses FCM under the hood — make sure google-services.json is in app/.
 * Each contact subscribes to interest `contact-{id}`; the server fires
 * notifications via `do_push_to_client($contactId, …)` in the customers_api
 * module's push_helper.php.
 *
 * Beams instance ID is read from BuildConfig (set in local.properties as
 * BEAMS_INSTANCE_ID). If blank, every call here is a no-op so dev builds
 * without Beams configured still run cleanly.
 */
object PushSetup {
    private const val TAG = "ClientPush"
    const val DEFAULT_CHANNEL_ID = "legum_lex_default"
    const val COUNSEL_CHANNEL_ID = "legum_lex_daily_board"

    /** REQ-087 A3: a counsel push (workspace=counsel) posts to the Daily Board channel; every other push keeps the Updates channel. */
    fun channelFor(data: Map<String, String>): String = if (data["workspace"] == "counsel") COUNSEL_CHANNEL_ID else DEFAULT_CHANNEL_ID

    private var started = false
    private var appContext: Context? = null

    /** False when the build has no google-services.json (Firebase never initialised): no push can arrive. */
    fun firebaseReady(context: Context): Boolean = com.google.firebase.FirebaseApp.getApps(context.applicationContext).isNotEmpty()

    /** Call once from Application.onCreate. Safe to call repeatedly. */
    fun init(context: Context) {
        appContext = context.applicationContext
        ensureChannel(context)
        if (started) return
        val id = BuildConfig.BEAMS_INSTANCE_ID
        if (id.isBlank()) {
            Log.w(TAG, "BEAMS_INSTANCE_ID not set — skipping Pusher Beams init")
            return
        }
        if (!firebaseReady(context)) {
            Log.w(TAG, "Firebase is not initialised (no google-services.json in this build): push is off")
            return
        }
        runCatching {
            PushNotifications.start(context.applicationContext, id)
            started = true
        }.onFailure { Log.e(TAG, "Beams init failed", it) }
    }

    /**
     * Sign this device in to Beams as the contact (REQ-087 A2). The interest is added first, so pushes still arrive while the server
     * is held or off (503) or the phone is offline; once the sign-in succeeds the interest goes, so one push is not delivered twice.
     */
    fun registerContact(contactId: Int) {
        if (!started || contactId < 1) return
        val interest = interestFor(contactId)
        runCatching { PushNotifications.addDeviceInterest(interest) }.onFailure { Log.e(TAG, "addDeviceInterest failed", it) }
        val api = com.legumlex.client.data.api.ApiClient.get(appContext ?: return)
        runCatching {
            PushNotifications.setUserId(
                interest,
                ApiTokenProvider { api.pushBeamsToken(it) },
                object : com.pusher.pushnotifications.BeamsCallback<Void, com.pusher.pushnotifications.PusherCallbackError> {
                    override fun onSuccess(vararg values: Void) { runCatching { PushNotifications.removeDeviceInterest(interest) } }
                    // Quiet: there is nothing to show; the interest still serves.
                    override fun onFailure(error: com.pusher.pushnotifications.PusherCallbackError) { Log.w(TAG, "Beams sign-in not made: ${error.message}") }
                },
            )
        }.onFailure { Log.e(TAG, "setUserId failed", it) }
    }

    /** Every launch with a saved sign-in: the device is signed in to Beams again (a no-op for a lead or a signed-out phone). */
    fun resume(context: Context) {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            val key = com.legumlex.client.data.auth.TokenStore(context.applicationContext).accountKey()
            if (key.startsWith("client-")) key.removePrefix("client-").toIntOrNull()?.let { registerContact(it) }
            if (key == "guest" && !com.legumlex.client.data.team.AssociateStore(context.applicationContext).read().isNullOrBlank()) registerAssociate()
        }
    }

    /** REQ-177: an associate's device. The Beams user changes with every end of their sessions, so the old state goes first. */
    fun registerAssociate() {
        if (!started) return
        val context = appContext ?: return
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            val api = com.legumlex.client.data.api.ApiClient.team(context)
            val store = com.legumlex.client.data.team.AssociateStore(context)
            val asked = store.read() ?: return@launch
            val user = runCatching { api.pushToken().let { (it["user_id"] ?: (it["data"] as? Map<*, *>)?.get("user_id")) as? String } }.getOrNull() ?: return@launch
            // A late answer must not clear the next person's push sign-in.
            if (store.read() != asked || !com.legumlex.client.data.auth.TokenStore(context).read().isNullOrBlank()) return@launch
            runCatching {
                PushNotifications.clearAllState()
                PushNotifications.setUserId(user, ApiTokenProvider { api.pushToken() }, object : com.pusher.pushnotifications.BeamsCallback<Void, com.pusher.pushnotifications.PusherCallbackError> {
                    override fun onSuccess(vararg values: Void) = Unit
                    override fun onFailure(error: com.pusher.pushnotifications.PusherCallbackError) { Log.w(TAG, "Beams sign-in not made: ${error.message}") }
                })
            }.onFailure { Log.e(TAG, "setUserId failed", it) }
        }
    }

    /** Sign-out and account switch: the user, the interests and the device's state all go, so the next account does not inherit them. */
    fun clear() {
        if (!started) return
        runCatching { PushNotifications.clearAllState() }.onFailure { Log.e(TAG, "clearAllState failed", it) }
    }

    /**
     * Notification channels must exist before any notify() call. We create
     * here (not in the FCM service) so cold-boot deliveries that wake the
     * service before any Activity has run still post to the right channel.
     */
    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Creating an existing channel only refreshes its name and description; the person's own settings for it stay.
        nm.createNotificationChannel(
            NotificationChannel(DEFAULT_CHANNEL_ID, "Updates", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Replies, document requests, hearing dates and invoices in your Client Portal."
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(COUNSEL_CHANNEL_ID, "Daily Board", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Your morning list, moved dates and court results from the Daily Board."
            }
        )
    }

    private fun interestFor(contactId: Int) = "contact-$contactId"
}
