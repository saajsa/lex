package com.legumlex.client.data.auth

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

// JWT token store backed by DataStore. Production should layer EncryptedSharedPreferences
// or wrap the token via androidx.security.crypto before persistence.
private val Context.dataStore by preferencesDataStore(name = "auth")

class TokenStore(private val context: Context) {
    private val tokenKey   = stringPreferencesKey("jwt")
    private val clientIdKey = stringPreferencesKey("client_id")
    private val contactIdKey = stringPreferencesKey("contact_id")
    // "client" or "lead" (SessionRole); a sign-in from before leads is a client's.
    private val roleKey      = stringPreferencesKey("role")
    private val statusKey    = stringPreferencesKey("lead_status")
    // REQ-055: the server marked this sign-in as the demo's ("1"), with its banner line.
    private val demoKey      = stringPreferencesKey("demo")
    private val demoNoteKey  = stringPreferencesKey("demo_note")
    // REQ-183: the side this sign-in opens on (client | counsel); goes with the rest at sign-out.
    private val sideKey      = stringPreferencesKey("side")

    suspend fun keptSide(): String? = context.dataStore.data.first()[sideKey]

    suspend fun keepSide(side: String?) {
        context.dataStore.edit { if (side == null) it.remove(sideKey) else it[sideKey] = side }
    }

    val token: Flow<String?> = context.dataStore.data.map { it[tokenKey] }

    suspend fun read(): String? = token.first()

    suspend fun save(jwt: String, clientId: String?, contactId: String?, role: String = "client", status: String = "") {
        // REQ-177: one phone is one person. A junior's or clerk's sign-in, push sign-in, saved workspaces and photos go first:
        // killed in between, the former person must not be left signed in beside the new one.
        if (!com.legumlex.client.data.team.AssociateStore(context).read().isNullOrBlank()) com.legumlex.client.feature.associate.AssocSession.forget(context)
        context.dataStore.edit {
            it[tokenKey] = jwt
            clientId?.let  { v -> it[clientIdKey]  = v }
            contactId?.let { v -> it[contactIdKey] = v }
            it[roleKey]   = role
            it[statusKey] = status
        }
        SessionRole.set(role, status)
    }

    /** REQ-177: a junior's or clerk's sign-in (their own store). A former associate goes first, as does a contact's token. */
    suspend fun saveAssociate(data: Map<String, Any?>) {
        com.legumlex.client.feature.associate.AssocSession.forget(context)
        clear()
        com.legumlex.client.feature.associate.AssocSession.keep(context, data)
    }

    /** Puts the stored role into SessionRole; the splash calls it before routing. */
    suspend fun loadRole() {
        val p = context.dataStore.data.first()
        SessionRole.set(p[roleKey] ?: "client", p[statusKey])
        com.legumlex.client.feature.demo.DemoSession.set(p[demoKey] == "1", p[demoNoteKey])
    }

    /** REQ-055: whether the server marked the sign-in as the demo's (`demo`, `demo_note` in its data). */
    suspend fun saveDemo(demo: Boolean, note: String?) {
        context.dataStore.edit {
            if (demo) it[demoKey] = "1" else it.remove(demoKey)
            if (demo && !note.isNullOrBlank()) it[demoNoteKey] = note else it.remove(demoNoteKey)
        }
        com.legumlex.client.feature.demo.DemoSession.set(demo, note)
    }

    /** Who this phone is signed in as, for what is kept per account (the desk's unsent draft): "guest" with no token, else the role and contact. */
    suspend fun accountKey(): String {
        val p = context.dataStore.data.first()
        if (p[tokenKey].isNullOrBlank()) return "guest"
        return (p[roleKey] ?: "client") + "-" + p[contactIdKey].orEmpty()
    }

    suspend fun saveLeadStatus(status: String) {
        context.dataStore.edit { it[statusKey] = status }
        SessionRole.set("lead", status)
    }

    suspend fun clear() {
        context.dataStore.edit { it.clear() }
        SessionRole.set(null)
        com.legumlex.client.feature.demo.DemoSession.set(false, null)
    }
}
