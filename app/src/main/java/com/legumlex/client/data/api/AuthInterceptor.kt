package com.legumlex.client.data.api

import com.legumlex.client.data.auth.SessionEvents
import com.legumlex.client.data.auth.TokenStore
import com.legumlex.client.data.team.AssociateStore
import com.legumlex.client.data.team.Bearer
import com.legumlex.client.data.team.TeamSession
import com.legumlex.client.data.team.bearerFor
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response

// Attaches the JWT to every authenticated request as a standard Bearer token.
// The customers_api Authorization_token library (after the prefix-stripping
// patch in tokenIsExist/token) normalizes both "Bearer <jwt>" and raw JWTs,
// so this is the safer, more standard form.
//
// A 401 on a request that carried the sign-in means that sign-in is over:
// SessionEvents takes the app back to the sign-in screen. Only while the
// token sent is still the stored one, so a burst of 401s ends it once.
class AuthInterceptor(private val tokens: TokenStore, private val associate: AssociateStore? = null) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        val skip = req.header("X-Skip-Auth") == "1"
        if (skip) return chain.proceed(req.newBuilder().removeHeader("X-Skip-Auth").build())

        // REQ-177: an associate reading a counsel's workspace asks the board routes with ?w=, with a token of their own (never the other kind's).
        val path = req.url.encodedPath.substringAfter("/v1/")
        val w = TeamSession.w.takeIf { path.startsWith("board/") }
        val url = if (w == null) req.url else req.url.newBuilder().setQueryParameter("w", w.toString()).build()
        val contact = runBlocking { tokens.read() }
        val other = if (contact.isNullOrBlank()) runBlocking { associate?.read() } else null
        val kind = bearerFor(path, w != null, !contact.isNullOrBlank(), !other.isNullOrBlank())
        val jwt = when (kind) { Bearer.Contact -> contact; Bearer.Associate -> other; Bearer.None -> null }
        val rebuilt = req.newBuilder().url(url).apply { if (jwt != null) header("Authorization", "Bearer $jwt") }.build()
        val res = chain.proceed(rebuilt)
        if (res.code == 401 && jwt != null) {
            if (kind == Bearer.Contact && SessionEvents.ends(jwt, runBlocking { tokens.read() })) SessionEvents.end()
            if (kind == Bearer.Associate && SessionEvents.ends(jwt, runBlocking { associate?.read() })) TeamSession.end()
        }
        if (res.code == 403 && w != null) runCatching {
            // Only peeked: the screen still reads the body.
            val o = org.json.JSONObject(res.peekBody(16_384).string())
            val code = o.optString("code")
            if (code == "no_right" || com.legumlex.client.data.team.isNotOpen(code)) TeamSession.refuse(code, o.optString("message"))
        }
        return res
    }
}
