package com.legumlex.client.push

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.theme.Lex

/** REQ-087 A1: the notification permission (Android 13+) is asked once, with a reason first; a quiet row says when notifications are off. */
object NotificationAccess {
    private const val PREFS = "push_prefs"
    private const val ASKED = "notification_permission_asked"

    fun enabled(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun needsPermission(context: Context) = Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    /** Whether the reason-then-prompt should show now: once per install, never again after the person has answered or dismissed it. */
    fun shouldAsk(context: Context): Boolean = needsPermission(context) &&
        !context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ASKED, false)

    fun markAsked(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ASKED, true).apply()

    fun openSettings(context: Context) {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** The one-line reason, then the system prompt. [active] is true only where the app is signed in and settled; it asks at most once. */
@Composable
fun AskNotificationsOnce(active: Boolean) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    androidx.compose.runtime.LaunchedEffect(active) { if (active && NotificationAccess.shouldAsk(context)) open = true }
    if (!open) return
    AlertDialog(
        onDismissRequest = { NotificationAccess.markAsked(context); open = false },
        title = { Text("Allow Notifications?") },
        text = { Text("Hearing dates, new orders and replies reach you on this phone only if notifications are allowed.") },
        confirmButton = { TextButton({ NotificationAccess.markAsked(context); open = false; launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Continue", color = Lex.colors.foreground) } },
        dismissButton = { TextButton({ NotificationAccess.markAsked(context); open = false }) { Text("Not Now", color = Lex.colors.mutedForeground) } },
        containerColor = Lex.colors.card,
    )
}

/** A quiet row for Profile and both bells: shown only while notifications are off, and checked again on every return to the app. */
@Composable
fun NotificationsOffRow(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(NotificationAccess.enabled(context)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) on = NotificationAccess.enabled(context) }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    if (on) return
    LexCard(modifier) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Notifications Are Off", style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground)
                Text("Hearing dates and replies will not reach this phone.", style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
            }
            LegumSecondaryButton("Turn On", { NotificationAccess.openSettings(context) }, Modifier.width(112.dp)) // the button fills its width by default, which left the text no room
        }
    }
}

/** REQ-087: a debug build without google-services.json has no Firebase, so no push can arrive; said on Profile. Never in a release (the build refuses one). */
@Composable
fun PushNotSetUpNote(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    if (!com.legumlex.client.BuildConfig.DEBUG || PushSetup.firebaseReady(context)) return
    LexCard(modifier) {
        Text("Notifications Are Not Set Up In This Build", Modifier.padding(14.dp), style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground)
    }
}
