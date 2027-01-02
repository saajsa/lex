package com.legumlex.client.feature.associate

import android.content.Context
import android.net.Uri
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.api.uriToFilePart
import com.legumlex.client.data.auth.TokenStore
import com.legumlex.client.data.team.AssociateStore
import com.legumlex.client.data.team.TeamSession
import com.legumlex.client.feature.board.BoardHub
import com.legumlex.client.push.PushSetup
import java.io.File
import okhttp3.MultipartBody

/** The one workspace a sign-in lands in: set by the entry window, taken once by the team's pages. */
object AssocLanding {
    @Volatile private var workspace: Int? = null
    fun set(clientId: Int) { workspace = clientId }
    fun take(): Int? = workspace.also { workspace = null }

    /** Set by the app's own start (never by an alert or a link), taken once: the team's pages may then go straight to an office. */
    @Volatile private var start = false
    fun fromStart() { start = true }
    fun takeStart(): Boolean = start.also { start = false }
}

/** What signing in and out does to this phone. */
object AssocSession {
    /** Any answer may carry a new `data.token` (a sign-in, a changed mobile): it replaces the one before, and push follows it. */
    suspend fun keep(context: Context, data: Map<String, Any?>) {
        val jwt = data["token"] as? String ?: return
        // A counsel who serves elsewhere keeps their own sign-in; the server sends them no other.
        if (!TokenStore(context).read().isNullOrBlank()) return
        AssociateStore(context).save(jwt)
        PushSetup.registerAssociate()
    }

    /** The token, the push sign-in, the photos and the saved board of the workspaces read: all go. */
    suspend fun forget(context: Context) {
        AssociateStore(context).clear()
        PushSetup.clear()
        Photos.clear()
        BoardHub.clear()
        wipeFiles(context.cacheDir)
    }

    /** What of others' workspaces is on the disk. */
    fun wipeFiles(cacheDir: File) {
        File(cacheDir, "board").deleteRecursively()
        File(cacheDir, "docs/join_photo.jpg").delete()
    }

    /** A right was taken away: what was kept of that workspace goes (cases, orders, sheets). */
    fun dropSaved(cacheDir: File, clientId: Int) { File(cacheDir, "board/w$clientId").deleteRecursively() }

    suspend fun signOut(context: Context) {
        // Offline, the token still goes from this phone.
        com.legumlex.client.data.auth.SessionEvents.leaving = com.legumlex.client.data.team.AssociateStore(context).read()
        kotlinx.coroutines.withTimeoutOrNull(5_000) { runCatching { ApiClient.team(context).signOut() } }
        forget(context)
    }

    /** Enter a workspace: the board screens then read it with ?w=, and nothing of another is kept. */
    fun enter(clientId: Int) { BoardHub.clear(); TeamSession.enter(clientId) }
    fun leave() { TeamSession.leave(); BoardHub.clear() }
    /** Only while another's workspace is read: one's own diary, loaded meanwhile, is never wiped by a late leave. */
    fun leaveIfReading() { if (TeamSession.w != null) leave() }
}

/** The picked file as the multipart `file` field; throws in the person's words. */
suspend fun filePart(context: Context, uri: Uri): MultipartBody.Part =
    uriToFilePart(context, uri) ?: throw com.legumlex.client.data.team.TeamError(0, null, "The file could not be read. Please choose it again.")
