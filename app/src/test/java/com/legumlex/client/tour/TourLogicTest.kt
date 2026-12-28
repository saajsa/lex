package com.legumlex.client.tour

import com.legumlex.client.ui.navigation.Route
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-089: the tour's flags, step lists, start rules, sequencing with the permission rationale, replay and hints. */
class TourLogicTest {
    private class Fake : TourPrefs {
        val set = mutableSetOf<String>()
        override fun has(key: String) = key in set
        override fun put(key: String) { set += key }
    }

    @Test fun a_first_visit_is_due_and_a_flag_is_per_person_and_mode() {
        val p = Fake()
        assertTrue(tourDue(p, TourMode.Portal, "client-7"))
        tourEnded(p, TourMode.Portal, "client-7", replay = false)
        assertFalse(tourDue(p, TourMode.Portal, "client-7"))
        assertTrue(tourDue(p, TourMode.Counsel, "client-7"))   // another mode of the same person
        assertTrue(tourDue(p, TourMode.Portal, "client-8"))    // another person on the same phone
    }

    @Test fun a_tour_counts_as_seen_when_it_starts_so_a_cut_short_run_never_returns() {
        val p = Fake()
        tourBegan(p, TourMode.Portal, "client-7", replay = false)   // started, never finished
        assertFalse(tourDue(p, TourMode.Portal, "client-7"))
        tourBegan(p, TourMode.Lead, "lead-3", replay = true)         // a replay changes nothing
        assertTrue(tourDue(p, TourMode.Lead, "lead-3"))
    }

    @Test fun a_new_tour_version_runs_again() {
        val p = Fake()
        p.put("seen_portal_client-7_v${TOUR_VERSION - 1}")
        assertTrue(tourDue(p, TourMode.Portal, "client-7"))
        assertTrue(tourSeenKey(TourMode.Portal, "client-7").endsWith("_v$TOUR_VERSION"))
    }

    @Test fun a_replay_leaves_the_flag_alone() {
        val p = Fake()
        tourEnded(p, TourMode.Lead, "lead-3", replay = true)
        assertTrue(tourDue(p, TourMode.Lead, "lead-3"))
        assertTrue(p.set.isEmpty())
    }

    @Test fun the_mode_follows_lead_then_counsel() {
        assertEquals(TourMode.Lead, tourModeOf(lead = true, counsel = true))
        assertEquals(TourMode.Counsel, tourModeOf(lead = false, counsel = true))
        assertEquals(TourMode.Portal, tourModeOf(lead = false, counsel = false))
    }

    @Test fun every_mode_has_four_to_seven_steps_with_distinct_keys() {
        for (m in TourMode.entries) {
            val s = tourSteps(m)
            assertTrue("$m has ${s.size}", s.size in 4..7)
            assertEquals(s.size, s.map { it.key }.toSet().size)
        }
        assertEquals(Route.Home.path, tourHomePath(TourMode.Portal))
        assertEquals(Route.LeadHome.path, tourHomePath(TourMode.Lead))
    }

    @Test fun the_steps_follow_each_modes_own_bar() {
        assertTrue(TourKeys.tab(Route.Notices) in tourSteps(TourMode.Portal).map { it.key })
        assertTrue(TourKeys.Print in tourSteps(TourMode.Counsel).map { it.key })
        assertFalse(TourKeys.Print in tourSteps(TourMode.Portal).map { it.key })
        assertTrue(TourKeys.tab(Route.LeadEnquiries) in tourSteps(TourMode.Lead).map { it.key })
        assertFalse(TourKeys.Bell in tourSteps(TourMode.Lead).map { it.key }) // a lead has no bell
    }

    @Test fun a_step_whose_element_is_not_on_screen_is_left_out() {
        val keys = tourSteps(TourMode.Portal).map { it.key }.toSet() - TourKeys.Bell
        val s = presentSteps(TourMode.Portal, keys)
        assertEquals(tourSteps(TourMode.Portal).size - 1, s.size)
        assertTrue(presentSteps(TourMode.Portal, emptySet()).isEmpty())
    }

    @Test fun the_tour_starts_only_when_due_settled_closed_and_on_the_mode_home() {
        val home = Route.Home.path
        assertTrue(tourShouldStart(true, true, home, TourMode.Portal, false))
        assertFalse(tourShouldStart(false, true, home, TourMode.Portal, false))      // already seen
        assertFalse(tourShouldStart(true, false, home, TourMode.Portal, false))      // not settled
        assertFalse(tourShouldStart(true, true, home, TourMode.Portal, true))        // already open
        assertFalse(tourShouldStart(true, true, Route.More.path, TourMode.Portal, false))
        assertFalse(tourShouldStart(true, true, home, TourMode.Lead, false))         // a lead's home is its own
        assertTrue(tourShouldStart(true, true, Route.LeadHome.path, TourMode.Lead, false))
    }

    @Test fun the_permission_rationale_waits_for_the_tour() {
        assertFalse(permissionMayAsk(tourDue = true, tourOpen = false))
        assertFalse(permissionMayAsk(tourDue = false, tourOpen = true))
        assertTrue(permissionMayAsk(tourDue = false, tourOpen = false)) // none due: as before
    }

    @Test fun a_hint_shows_once_per_person_and_key() {
        val p = Fake()
        assertTrue(hintVisible(p, "notices", "client-7", tourBusy = false))
        p.put(hintSeenKey("notices", "client-7"))
        assertFalse(hintVisible(p, "notices", "client-7", false))
        assertTrue(hintVisible(p, "notices", "client-8", false))
        assertTrue(hintVisible(p, "matters", "client-7", false))
    }

    @Test fun no_hint_during_a_tour_or_before_the_person_is_known() {
        val p = Fake()
        assertFalse(hintVisible(p, "notices", "client-7", tourBusy = true))
        assertFalse(hintVisible(p, "notices", null, tourBusy = false))
    }

    @Test fun hints_sit_on_their_screens_for_their_mode() {
        assertEquals("consultations", hintKeyFor(Route.Consultations.path, counsel = false))
        assertEquals("notices", hintKeyFor(Route.Notices.path, false))
        assertEquals("matters", hintKeyFor(Route.Matters.path, false))
        assertEquals("calendar", hintKeyFor(Route.CounselCalendar.path, true))
        assertEquals("credits", hintKeyFor(Route.BoardCredits.path, true))
        assertNull(hintKeyFor(Route.Notices.path, true))
        assertNull(hintKeyFor(Route.Home.path, false))
        assertNull(hintKeyFor(null, false))
        for (k in listOf("consultations", "notices", "matters", "calendar", "credits")) assertTrue(k, hintText(k) != null)
    }

    @Test fun the_card_padding_is_never_negative() {
        // Before the first layout: no overlay height, no target (Rect.Zero). This crashed the device once.
        val zero = cardPlacement(0f, 0f, 0f, 28f, 40f)
        assertTrue(zero.paddingPx >= 0f)
        // A target taller than the overlay, and one beyond its foot, stay non-negative.
        assertTrue(cardPlacement(-200f, 3000f, 1000f, 28f, 40f).paddingPx >= 0f)
        assertTrue(cardPlacement(2500f, 2600f, 1000f, 28f, 40f).paddingPx >= 0f)
        assertTrue(cardPlacement(Float.NaN, Float.NaN, 1000f, 28f, 40f).paddingPx >= 0f)
    }

    @Test fun the_card_goes_below_a_top_target_and_above_a_lower_one() {
        val top = cardPlacement(100f, 200f, 2000f, 28f, 40f)
        assertTrue(top.below); assertEquals(228f, top.paddingPx, 0.01f)       // clear of the target's bottom by the below gap
        val low = cardPlacement(1800f, 1900f, 2000f, 28f, 40f)
        assertFalse(low.below); assertEquals(240f, low.paddingPx, 0.01f)      // clear of the target's top by the larger above gap
        assertTrue(CARD_GAP_ABOVE_DP > CARD_GAP_BELOW_DP)
    }

    @Test fun the_spotlight_is_inflated_clamped_and_never_negative() {
        val o = Size(1000f, 2000f)
        assertEquals(Rect(96f, 196f, 204f, 304f), spotlightRect(Rect(100f, 200f, 200f, 300f), o, 4f))
        assertEquals(Rect(0f, 0f, 54f, 54f), spotlightRect(Rect(2f, 2f, 50f, 50f), o, 4f))            // clamped at the top left
        assertEquals(Rect(946f, 1946f, 1000f, 2000f), spotlightRect(Rect(950f, 1950f, 998f, 1998f), o, 4f)) // and at the foot
        val zero = spotlightRect(Rect.Zero, Size.Zero, 4f)
        assertTrue(zero.width >= 0f && zero.height >= 0f)
        val far = spotlightRect(Rect(5000f, 5000f, 5100f, 5100f), o, 4f)                                // wholly off screen
        assertTrue(far.width >= 0f && far.height >= 0f)
        assertTrue(spotlightRect(Rect(100f, 200f, 200f, 300f), o, -9f).width >= 100f)                   // a negative inflate is ignored
    }

    @Test fun a_small_target_is_round_and_a_wide_one_is_rounded() {
        assertEquals(24f, spotlightRadius(Rect(0f, 0f, 48f, 48f), 36f), 0.01f)   // half the side: a circle
        assertEquals(36f, spotlightRadius(Rect(0f, 0f, 600f, 120f), 36f), 0.01f) // capped
        assertEquals(0f, spotlightRadius(Rect.Zero, 36f), 0.01f)
    }
}
