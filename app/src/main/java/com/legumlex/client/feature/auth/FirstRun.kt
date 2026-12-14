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

/** The two sides of the app (REQ-103 A5): the Counsel workspace, or the client's portal. */
enum class Side(val tag: String) { Counsel("counsel"), Client("client");
    companion object { fun of(tag: String?) = values().firstOrNull { it.tag == tag } }
}

/** The device-local flag: the side this device chose (counsel | client), or none. Behind an interface so tests can fake it. Nothing else is kept. */
interface SideFlag {
    fun side(): Side?
    fun set(s: Side)
    fun clear()
}

class SharedSideFlag(context: Context) : SideFlag {
    private val p = context.applicationContext.getSharedPreferences("first_run", Context.MODE_PRIVATE)
    override fun side() = Side.of(p.getString("side", null))
    override fun set(s: Side) = p.edit().putString("side", s.tag).apply()
    override fun clear() = p.edit().remove("side").apply()
}

/** Where a launch with no stored sign-in starts: the remembered side's splash, or null for the choice screen. A signed-in device ignores the flag (and leaves it). */
fun launchSide(flag: SideFlag, signedIn: Boolean): Side? = if (signedIn) null else flag.side()

/**
 * Where a horizontal drag ends: past 30% of the width, or a fling in the same direction, commits; anything else returns the seam to the centre (null).
 * Left chooses Counsel, right chooses Client (the owner's rule). [dx] and [velocity] are in px and px/s, [width] the screen's.
 */
fun dragVerdict(dx: Float, velocity: Float, width: Float, flingPx: Float): Side? {
    if (width <= 0f || dx == 0f) return null
    val far = kotlin.math.abs(dx) >= 0.3f * width
    val flung = kotlin.math.abs(velocity) >= flingPx && (velocity < 0f) == (dx < 0f)
    return if (far || flung) (if (dx < 0f) Side.Counsel else Side.Client) else null
}

/** The side splash's second button: Open An Account for a client, Register As Counsel for counsel; both ride the orb petals' routes. */
fun sideSecondary(side: Side): FirstRunAnswer = if (side == Side.Client) FirstRunAnswer.Account else FirstRunAnswer.Counsel

/** An answer waiting for the sign-in screen to pick up once its switches are read (in memory only; nothing personal). */
object FirstRunHandoff {
    @Volatile var pending: FirstRunAnswer? = null
    fun take(): FirstRunAnswer? = pending.also { pending = null }
}

/** The side screen's light panel needs this much height (dp) plus the bottom inset: chip, three rows, the buttons and Change Side with their margins. */
const val SIDE_PANEL_DP = 268f

/** The diagonal cut's two ends (px from the top): the panel's top edge at the left, and at the right, where it has risen by 10% of the width. */
data class SideCut(val leftY: Float, val rightY: Float)

fun sideCut(width: Float, height: Float, bottomInset: Float, density: Float): SideCut {
    val left = height - (SIDE_PANEL_DP * density + bottomInset)
    return SideCut(left, left - 0.10f * width)
}

/** The words on a side's screen, in one place. */
object SideCopy {
    fun tag(side: Side) = if (side == Side.Client) "Client" else "Counsel"
    fun heading(side: Side) = if (side == Side.Client) "Your Legal Matters" else "Counsel Workspace"
    fun benefits(side: Side): List<String> =
        if (side == Side.Client) listOf("Your Cases And Hearings", "Consult Your Advocate", "Documents And Invoices In One Place")
        else listOf("Daily Board Of Your Hearings", "Court Dates And Orders Tracked", "Your Cases In One Place")
    /** The card's heading (two lines), its vertical label, its bullet label, its right-hand block, the pick bar and the swipe instruction. */
    fun cardHeading(side: Side) = if (side == Side.Client) listOf("YOUR LEGAL", "MATTERS") else listOf("COUNSEL", "WORKSPACE")
    fun vertical(side: Side) = if (side == Side.Client) "CLIENT." else "COUNSEL."
    fun forLabel(side: Side) = if (side == Side.Client) "FOR CLIENTS" else "FOR ADVOCATES"
    fun block(side: Side) = if (side == Side.Client) listOf("CASES", "ADVOCATE", "DOCUMENTS") else listOf("HEARINGS", "ORDERS", "CASES")
    fun bar(side: Side) = if (side == Side.Client) "I AM CLIENT" else "I AM COUNSEL"
    fun swipe(side: Side) = if (side == Side.Client) "SWIPE RIGHT" else "SWIPE LEFT"
    fun second(side: Side) = if (side == Side.Client) "Open An Account" else "Register As Counsel"
}
