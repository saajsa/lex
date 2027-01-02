package com.legumlex.client.data.team

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/*
 * The second kind of sign-in (REQ-177): a junior or clerk has a token of their own, kept beside the contact's token (the same
 * private DataStore treatment, its own file, so signing out of one never touches the other). Never sent to a client route.
 */
private val Context.associateStore by preferencesDataStore(name = "associate")

class AssociateStore(private val context: Context) {
    private val key = stringPreferencesKey("jwt")
    private val office = androidx.datastore.preferences.core.intPreferencesKey("office")
    suspend fun read(): String? = context.associateStore.data.map { it[key] }.first()
    suspend fun save(jwt: String) { context.associateStore.edit { it[key] = jwt } }
    suspend fun clear() { context.associateStore.edit { it.clear() }; TeamSession.leave() }
    /** The office last opened (the counsel's client id, nothing else), for the next start; gone with [clear]: sign-out and a change of account. */
    suspend fun lastOffice(): Int? = context.associateStore.data.map { it[office] }.first()
    suspend fun keepOffice(clientId: Int) { context.associateStore.edit { it[office] = clientId } }
}

object TeamSession {
    /** The workspace being read (the counsel's client id), added to every `board/` call as ?w=; null in the person's own app. */
    @Volatile var w: Int? = null
        private set
    private val _entered = MutableStateFlow<Int?>(null)
    val entered: StateFlow<Int?> = _entered
    fun enter(clientId: Int) { w = clientId; _entered.value = clientId }
    fun leave() { w = null; _entered.value = null }

    /** The server refused the associate's token: the shell forgets it and goes to the entry page. */
    private val _ended = MutableStateFlow(0)
    val ended: StateFlow<Int> = _ended
    fun end() { _ended.value += 1 }

    /** A 403 on a call that read a workspace: (`not_open` | `rest_*` | `no_right`, the server's sentence). */
    private val _refused = kotlinx.coroutines.flow.MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 4)
    val refused: kotlinx.coroutines.flow.SharedFlow<Pair<String, String>> = _refused
    fun refuse(code: String, message: String) { _refused.tryEmit(code to message) }
}

enum class Bearer { Contact, Associate, None }

/**
 * Which token a call takes. [path] is the part after `/v1/`. `associate…` and `board…?w=` take the contact token of a counsel who serves
 * elsewhere, else the associate's; every other route takes only the contact's.
 */
fun bearerFor(path: String, hasW: Boolean, contact: Boolean, associate: Boolean): Bearer = when {
    contact -> Bearer.Contact
    associate && (path == "associate" || path.startsWith("associate/") || (hasW && path.startsWith("board/"))) -> Bearer.Associate
    else -> Bearer.None
}
