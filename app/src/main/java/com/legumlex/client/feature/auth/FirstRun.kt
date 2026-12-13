package com.legumlex.client.feature.auth

import android.content.Context

// REQ-103 W4: the first run. Before sign-in, on a device that has never been through it: three cards, then a chat that asks who the app is for and
// sends the person down a route that already exists (the orb's petals). The logic here has no screen in it.

/** The four answers, as the chat words them (Title Case is for labels; these are sentences). */
enum class FirstRunAnswer(val label: String) {
    Matter("I have a matter or a question for the firm"),
    Account("I want to open an account"),
    Counsel("I am an advocate joining the platform"),
    SignIn("I already have an account"),
}

/** The petal an answer takes (the same routing as the orb's arc); null for Sign In, which is the sign-in screen as it is. */
fun firstRunPetal(a: FirstRunAnswer): Petal? = when (a) {
    FirstRunAnswer.Matter -> Petal.DiscussMatter
    FirstRunAnswer.Account -> Petal.OpenAccount
    FirstRunAnswer.Counsel -> Petal.RegisterCounsel
    FirstRunAnswer.SignIn -> null
}

/** Where an answer leads under the server's switches: the petal's route, or null (plain sign-in; also when a switch has shut that petal). */
fun firstRunRoute(a: FirstRunAnswer, s: DeskSwitches): PetalRoute? = firstRunPetal(a)?.let { petalRoute(it, s) }

/** The device-local flag, behind an interface so tests can fake it. Nothing but this one flag is kept. */
interface FirstRunFlag {
    fun seen(): Boolean
    fun markSeen()
    fun reset()
}

class SharedFirstRunFlag(context: Context) : FirstRunFlag {
    private val p = context.applicationContext.getSharedPreferences("first_run", Context.MODE_PRIVATE)
    override fun seen() = p.getBoolean("seen", false)
    override fun markSeen() = p.edit().putBoolean("seen", true).apply()
    override fun reset() = p.edit().remove("seen").apply()
}

/** The first run shows only to a device with no stored sign-in that has not seen it; a signed-in device counts it seen for good. */
fun firstRunDue(flag: FirstRunFlag, signedIn: Boolean): Boolean {
    if (signedIn) { flag.markSeen(); return false }
    return !flag.seen()
}

/** An answer waiting for the sign-in screen to pick up once its switches are read (in memory only; nothing personal). */
object FirstRunHandoff {
    @Volatile var pending: FirstRunAnswer? = null
    fun take(): FirstRunAnswer? = pending.also { pending = null }
}
