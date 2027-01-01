package com.legumlex.client.data.auth

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

// The server refused the stored sign-in (it expired, or the contact signed
// out elsewhere). AuthInterceptor reports it here; the app shell forgets the
// sign-in and returns to the sign-in screen, which shows `notice` once.
object SessionEvents {
    private val _ended = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val ended: SharedFlow<Unit> = _ended.asSharedFlow()

    val notice = MutableStateFlow<String?>(null)

    // When the last refusal came; Splash compares it with its own start so an
    // expired sign-in met while opening goes to sign-in, not an empty Home.
    @Volatile var endedAt = 0L

    fun endedSince(t0: Long) = endedAt >= t0

    // The sign-in being signed out here. The server revokes it before the phone drops it, and a request still
    // running is refused in between: that refusal is not "your session has ended".
    @Volatile var leaving: String? = null

    /** Whether a 401 for the token [sent] ends a session: only the stored one, and not one this phone is signing out. */
    fun ends(sent: String, stored: String?): Boolean = sent == stored && sent != leaving

    fun end() {
        endedAt = System.currentTimeMillis()
        notice.value = "Your session has ended. Please sign in again."
        _ended.tryEmit(Unit)
    }
}
