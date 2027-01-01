package com.legumlex.client.feature.team.counsel

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.team.TeamView
import com.legumlex.client.data.team.parseTeam
import com.legumlex.client.data.team.teamCall
import com.legumlex.client.data.team.teamError
import com.legumlex.client.feature.board.BoardHub
import com.legumlex.client.feature.board.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Photos are kept in memory only, and dropped with the board at sign-out (BoardHub.clear). */
object TeamPhotos {
    private val map = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()
    fun get(key: String) = map[key]
    fun put(key: String, b: ImageBitmap) { map[key] = b }
    fun clear() = map.clear()
}

class TeamViewModel(app: Application) : AndroidViewModel(app) {
    private val api = ApiClient.team(app)

    var team by mutableStateOf<TeamView?>(null)
        private set
    /** Why the Team could not be read; shown with Try Again while nothing is on screen. */
    var error by mutableStateOf<String?>(null)
        private set
    /** The server's sentence after an act, or its refusal. */
    var said by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
        private set

    fun load() = viewModelScope.launch { read() }

    private suspend fun read() {
        teamCall { api.team() }
            .onSuccess { show(parseTeam(it)); error = null }
            .onFailure { error = teamError(it).say }
    }

    private fun show(t: TeamView) { team = t; BoardHub.setTeamWaiting(t.waiting) }

    private fun act(done: () -> Unit = {}, call: suspend () -> Map<String, Any?>) {
        if (busy) return
        busy = true; said = null
        viewModelScope.launch {
            teamCall(call)
                .onSuccess { show(parseTeam(it)); said = it["message"].str().ifBlank { null }; done() }
                .onFailure { val e = teamError(it); said = e.say; if (reloadAfter(e.http)) read() }
            busy = false
        }
    }

    fun link(make: Boolean) = act { api.link(if (make) "new" else "off") }
    // The application leaves the list with the answer, and the screen goes back by itself (popping here too would leave the Team).
    fun accept(member: Int, role: String) = act { api.accept(member, role) }
    fun permissions(member: Int, access: Boolean, list: Boolean, orders: Boolean) =
        act { api.permissions(member, if (access) 1 else 0, if (list) 1 else 0, if (orders) 1 else 0) }
    fun resignation(answer: String, member: Int, lastDay: String, laterDay: String? = null, done: () -> Unit = {}) =
        act(done) { api.resignationAnswer(answer, member, lastDay, laterDay) }

    suspend fun photo(person: Int): ImageBitmap? = cached("p$person") { api.teamFile("photo", person).use { it.bytes() } }
    suspend fun holderPhoto(clientId: Int): ImageBitmap? = cached("c$clientId") { api.counselPhoto(clientId).use { it.bytes() } }

    private suspend fun cached(key: String, fetch: suspend () -> ByteArray): ImageBitmap? = TeamPhotos.get(key)
        ?: runCatching { withContext(Dispatchers.IO) { fetch().let { BitmapFactory.decodeByteArray(it, 0, it.size) } } }
            .getOrNull()?.asImageBitmap()?.also { TeamPhotos.put(key, it) }

    /** The CV into the private cache under cache/board, which sign-out wipes. */
    suspend fun cv(person: Int): Result<File> = runCatching {
        withContext(Dispatchers.IO) {
            val dir = File(getApplication<Application>().cacheDir, "board").apply { mkdirs() }
            File(dir, "team_cv_$person.pdf").also { f ->
                try {
                    api.teamFile("cv", person).use { body -> f.outputStream().use { body.byteStream().copyTo(it) } }
                    coroutineContext.ensureActive()   // the page was left while it downloaded: nothing stays
                } catch (e: Throwable) { f.delete(); throw e }
            }
        }
    }
}
