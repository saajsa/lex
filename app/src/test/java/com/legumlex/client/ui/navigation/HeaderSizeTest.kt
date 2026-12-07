package com.legumlex.client.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

/** REQ-085 A7: the header's symbol buttons keep 48 dp while the row fits, and shrink to 40 dp on a narrow phone. */
class HeaderSizeTest {
    @Test fun a_usual_phone_keeps_full_size_buttons() {
        // 411 dp, Counsel with a back arrow: back, bell, switch, sign out, the chip and the profile circle.
        assertEquals(48f, headerButtonSize(411f, symbols = 4, chip = true, profile = true))
        // The Client Portal: bell, switch, sign out.
        assertEquals(48f, headerButtonSize(360f, symbols = 3, chip = false, profile = true))
    }

    @Test fun a_narrow_phone_with_every_symbol_shrinks_them_and_still_fits() {
        val w = 360f
        val size = headerButtonSize(w, symbols = 5, chip = true, profile = true)   // back, account switch, bell, switch, sign out
        assertEquals(40f, size)
        // The fixed parts at 40 dp, with no room left for the words, still fit the row (no clipping).
        val fixed = 24f + 34f + 56f + 40f + 5 * size
        assert(fixed <= w) { "row needs $fixed dp of $w" }
    }
}
