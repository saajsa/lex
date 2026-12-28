package com.legumlex.client.tour

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.legumlex.client.R
import com.legumlex.client.ui.navigation.Route

/** REQ-089: bump to run every tour (and hint) again for everyone; a flag from an older version no longer counts. */
const val TOUR_VERSION = 1

/** The three modes, each with its own bar and so its own tour. [tag] goes into the stored flag. */
enum class TourMode(val tag: String) { Portal("portal"), Counsel("counsel"), Lead("lead") }

fun tourModeOf(lead: Boolean, counsel: Boolean): TourMode = if (lead) TourMode.Lead else if (counsel) TourMode.Counsel else TourMode.Portal

/** The route a mode's tour starts on: the first time the person lands there. */
fun tourHomePath(mode: TourMode): String = if (mode == TourMode.Lead) Route.LeadHome.path else Route.Home.path

/** One step: [key] names the element it points at (`Modifier.tourTarget(key)`); the words are string resources. */
data class TourStep(val key: String, @StringRes val title: Int, @StringRes val body: Int)

/** Target keys, shared by the shell's elements and the step lists. */
object TourKeys {
    fun tab(route: Route) = "tab:" + route.path
    const val Consult = "consult"
    const val Print = "print"
    const val Bell = "bell"
    const val Bug = "bug"
}

fun tourSteps(mode: TourMode): List<TourStep> = when (mode) {
    TourMode.Portal -> listOf(
        TourStep(TourKeys.tab(Route.Home), R.string.tour_portal_home_t, R.string.tour_portal_home_b),
        TourStep(TourKeys.tab(Route.Consultations), R.string.tour_portal_consult_t, R.string.tour_portal_consult_b),
        TourStep(TourKeys.tab(Route.Notices), R.string.tour_portal_notices_t, R.string.tour_portal_notices_b),
        TourStep(TourKeys.Consult, R.string.tour_portal_desk_t, R.string.tour_portal_desk_b),
        TourStep(TourKeys.tab(Route.More), R.string.tour_portal_more_t, R.string.tour_portal_more_b),
        TourStep(TourKeys.Bell, R.string.tour_portal_bell_t, R.string.tour_portal_bell_b),
        // REQ-152: left out when the server has not yet said reports are on.
        TourStep(TourKeys.Bug, R.string.tour_bug_t, R.string.tour_bug_b),
    )
    TourMode.Counsel -> listOf(
        TourStep(TourKeys.tab(Route.Home), R.string.tour_counsel_home_t, R.string.tour_counsel_home_b),
        TourStep(TourKeys.tab(Route.CounselCalendar), R.string.tour_counsel_calendar_t, R.string.tour_counsel_calendar_b),
        TourStep(TourKeys.Print, R.string.tour_counsel_print_t, R.string.tour_counsel_print_b),
        TourStep(TourKeys.tab(Route.BoardCredits), R.string.tour_counsel_credits_t, R.string.tour_counsel_credits_b),
        TourStep(TourKeys.Bell, R.string.tour_counsel_bell_t, R.string.tour_counsel_bell_b),
        // REQ-152: left out when the server has not yet said reports are on.
        TourStep(TourKeys.Bug, R.string.tour_bug_t, R.string.tour_bug_b),
    )
    TourMode.Lead -> listOf(
        TourStep(TourKeys.tab(Route.LeadHome), R.string.tour_lead_home_t, R.string.tour_lead_home_b),
        TourStep(TourKeys.tab(Route.LeadEnquiries), R.string.tour_lead_enquiries_t, R.string.tour_lead_enquiries_b),
        TourStep(TourKeys.Consult, R.string.tour_lead_desk_t, R.string.tour_lead_desk_b),
        TourStep(TourKeys.tab(Route.LeadMore), R.string.tour_lead_more_t, R.string.tour_lead_more_b),
    )
}

/** Only the steps whose element is on screen now (a step never points at nothing). */
fun presentSteps(mode: TourMode, present: Set<String>): List<TourStep> = tourSteps(mode).filter { it.key in present }

/** The store behind the flags, so tests can fake it. */
interface TourPrefs {
    fun has(key: String): Boolean
    fun put(key: String)
}

class SharedTourPrefs(context: Context) : TourPrefs {
    private val p = context.applicationContext.getSharedPreferences("tour", Context.MODE_PRIVATE)
    override fun has(key: String) = p.getBoolean(key, false)
    override fun put(key: String) = p.edit().putBoolean(key, true).apply()
}

/** Per person (the account key: role and contact) and mode, and per version. */
fun tourSeenKey(mode: TourMode, account: String) = "seen_${mode.tag}_${account}_v$TOUR_VERSION"
fun hintSeenKey(hint: String, account: String) = "hint_${hint}_${account}_v$TOUR_VERSION"

fun tourDue(prefs: TourPrefs, mode: TourMode, account: String) = !prefs.has(tourSeenKey(mode, account))

/** A finished or skipped first run is remembered; a replay leaves the flag as it was. */
fun tourEnded(prefs: TourPrefs, mode: TourMode, account: String, replay: Boolean) {
    if (!replay) prefs.put(tourSeenKey(mode, account))
}

/**
 * A first run counts as seen the moment it starts, not when it ends: a tour cut short (app closed, screen left, a refresh) must not
 * come back. The flag lives in its own preferences file, so sign-out, account switches and updates leave it; only clearing app data resets it.
 */
fun tourBegan(prefs: TourPrefs, mode: TourMode, account: String, replay: Boolean) = tourEnded(prefs, mode, account, replay)

/** The tour starts by itself when it is due, the person is on the mode's home, and the shell has settled. */
fun tourShouldStart(due: Boolean, settled: Boolean, route: String?, mode: TourMode, open: Boolean) =
    due && settled && !open && route?.substringBefore("?") == tourHomePath(mode)

/** REQ-087's permission rationale waits while a tour is due or open; with none due it asks as it always did. */
fun permissionMayAsk(tourDue: Boolean, tourOpen: Boolean) = !tourDue && !tourOpen

/** Which hint a screen carries, by route; null for a screen with none. */
fun hintKeyFor(route: String?, counsel: Boolean): String? = when (route?.substringBefore("?")) {
    Route.Consultations.path -> if (counsel) null else "consultations"
    Route.Notices.path -> if (counsel) null else "notices"
    Route.Matters.path -> if (counsel) null else "matters"
    Route.CounselCalendar.path -> if (counsel) "calendar" else null
    Route.BoardCredits.path -> if (counsel) "credits" else null
    else -> null
}

@StringRes
fun hintText(hint: String): Int? = when (hint) {
    "consultations" -> R.string.hint_consultations
    "notices" -> R.string.hint_notices
    "matters" -> R.string.hint_matters
    "calendar" -> R.string.hint_calendar
    "credits" -> R.string.hint_credits
    else -> null
}

/** A hint shows once per person and key, and never while a tour is open or still to come. */
fun hintVisible(prefs: TourPrefs, hint: String, account: String?, tourBusy: Boolean) =
    account != null && !tourBusy && !prefs.has(hintSeenKey(hint, account))

/**
 * The spotlight's cut-out: the target inflated by [inflatePx], clamped to the overlay, never a negative size
 * (an unknown target, Rect.Zero, gives an empty rect).
 */
fun spotlightRect(bounds: Rect, overlaySize: Size, inflatePx: Float): Rect {
    val w = overlaySize.width.coerceAtLeast(0f); val h = overlaySize.height.coerceAtLeast(0f)
    val g = inflatePx.coerceAtLeast(0f)
    val l = (bounds.left - g).coerceIn(0f, w); val t = (bounds.top - g).coerceIn(0f, h)
    val r = (bounds.right + g).coerceIn(l, w); val b = (bounds.bottom + g).coerceIn(t, h)
    return Rect(l, t, r, b)
}

/** Round for a small target (half its smaller side), at most [maxPx] for a wide one. */
fun spotlightRadius(r: Rect, maxPx: Float): Float = minOf(maxPx, minOf(r.width, r.height) / 2f).coerceAtLeast(0f)

/** Space between the card and its target: more when the card sits above (a lower-half target), in dp. */
const val CARD_GAP_BELOW_DP = 14
const val CARD_GAP_ABOVE_DP = 20

/** Where the tour card sits: [below] the target (target in the top half) or above it, and its distance in px from that screen edge. */
data class CardPlacement(val below: Boolean, val paddingPx: Float)

/**
 * Never a negative or NaN padding: before the first layout the overlay is 0 high and the target unknown, and a target taller
 * than the overlay would otherwise give one (a negative padding throws).
 */
fun cardPlacement(targetTop: Float, targetBottom: Float, overlayHeight: Float, gapBelowPx: Float, gapAbovePx: Float): CardPlacement {
    val below = (targetTop + targetBottom) / 2f < overlayHeight / 2f
    val raw = if (below) targetBottom + gapBelowPx else overlayHeight - targetTop + gapAbovePx
    return CardPlacement(below, if (raw.isNaN()) 0f else raw.coerceAtLeast(0f))
}
