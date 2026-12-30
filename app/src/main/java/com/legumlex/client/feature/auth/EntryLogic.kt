package com.legumlex.client.feature.auth

import android.content.Context

// REQ-158: the entry window's decisions, with no screen in them.

/** The two sides of the window (and the flag that remembers the one used last). */
enum class Side(val tag: String) { Counsel("counsel"), Client("client");
    companion object { fun of(tag: String?) = entries.firstOrNull { it.tag == tag } }
}

/** The device-local flag: the side this device used last, or none. Behind an interface so tests can fake it. */
interface SideFlag {
    fun side(): Side?
    fun set(s: Side)
}

class SharedSideFlag(context: Context) : SideFlag {
    private val p = context.applicationContext.getSharedPreferences("first_run", Context.MODE_PRIVATE)
    override fun side() = Side.of(p.getString("side", null))
    override fun set(s: Side) = p.edit().putString("side", s.tag).apply()
}

/** When the corner mark replays its fold: a change of side, never the side the window arrived on, never with animations off. */
class SideChange(private var last: Side) {
    fun plays(now: Side, reducedMotion: Boolean): Boolean = (now != last && !reducedMotion).also { last = now }
}

/** The window opens on the side used last; a new install opens on Client. */
fun openingSide(flag: SideFlag): Side = flag.side() ?: Side.Client

/**
 * REQ-055: the demo's sign-in is email and password only (it refuses mobile codes, has no Google client and no guest desk):
 * when the server says it is the demo host, or the build is the closed-test one.
 */
fun demoSignIn(config: Map<String, Any?>?, target: String): Boolean = config?.get("demo") == true || target == "demo"

enum class Way(val label: String) { Google("Sign In With Google"), Mobile("Sign In With Your Mobile"), Email("Sign In With Email And Password") }

/** The logos each side offers, as on the web window. */
fun signInWays(side: Side, demo: Boolean): List<Way> = when {
    demo -> listOf(Way.Email)
    side == Side.Client -> listOf(Way.Google, Way.Mobile, Way.Email)
    else -> listOf(Way.Google, Way.Mobile)
}

/** Where the window is. The code boxes are Mobile with a code already sent. SignUp and Counsel are the two sign ups, whose screens are their own (ClientScreen, CounselScreen). */
enum class EntryStep { Landing, Ways, Mobile, Email, SignUp, Counsel }

/** One step back; null on the landing page (Back then leaves the app). [codeSent]: the code goes back to the number first. */
fun entryBack(step: EntryStep, codeSent: Boolean, ways: List<Way>): EntryStep? = when (step) {
    EntryStep.Landing -> null
    EntryStep.Mobile -> if (codeSent) EntryStep.Mobile else EntryStep.Ways
    EntryStep.Email -> if (ways.size > 1) EntryStep.Ways else EntryStep.Landing
    EntryStep.Ways, EntryStep.SignUp, EntryStep.Counsel -> EntryStep.Landing
}

/** The step shown once the side or the offered ways change: a way the new side lacks goes back to the logos. */
fun entryStepFor(step: EntryStep, ways: List<Way>): EntryStep = when (step) {
    EntryStep.Landing -> step
    EntryStep.SignUp, EntryStep.Counsel -> EntryStep.Landing
    EntryStep.Mobile -> if (Way.Mobile in ways) step else openSignIn(ways)
    EntryStep.Email -> if (Way.Email in ways) step else openSignIn(ways)
    EntryStep.Ways -> openSignIn(ways)
}

/** Sign In opens on the logos; with only one way, on that way. */
fun openSignIn(ways: List<Way>): EntryStep = if (ways == listOf(Way.Email)) EntryStep.Email else EntryStep.Ways

/** The splash hands its finished mark to the window: set once as the splash leaves for it, taken once by the window. */
object EntryHandOver {
    @Volatile private var fromSplash = false
    @Volatile private var signIn = false
    fun fromSplash() { fromSplash = true }
    fun takeSplash(): Boolean = fromSplash.also { fromSplash = false }
    /** Another screen's Sign In link: the window opens on the logos, not the landing page. */
    fun wantSignIn() { signIn = true }
    fun takeSignIn(): Boolean = signIn.also { signIn = false }
    @Volatile private var counsel = false
    /** A lead's Register As Counsel: the window opens on the counsel sign up. */
    fun wantCounsel() { counsel = true }
    fun takeCounsel(): Boolean = counsel.also { counsel = false }
    @Volatile private var client = false
    /** A lead's Onboard Now (or Fix And Resubmit): the window opens on the client sign up. */
    fun wantClient() { client = true }
    fun takeClient(): Boolean = client.also { client = false }
}
