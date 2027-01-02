package com.legumlex.client.ui.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-065: the shell keeps header-hidden screens clear of the status bar, except the viewers that do it themselves. */
class ShellInsetTest {
    @Test fun headerScreensAreNotPaddedByTheShell() {
        assertFalse(shellPadsStatusBar(Route.Home.path))   // AppHeader takes the inset
    }

    @Test fun wizardsAndTheDeskArePadded() {
        assertTrue(shellPadsStatusBar(Route.LeadAhc.path))
        assertTrue(shellPadsStatusBar(Route.NewConsultation.path))
        assertTrue(shellPadsStatusBar(Route.BoardSheet.path))
        // REQ-184 C: the associate's pages keep clear themselves, so that Home can run under the bar.
        assertFalse(shellPadsStatusBar(Route.Associate.path)); assertFalse(drawsOwnDarkStatusBar(Route.Associate.path))
    }

    @Test fun selfInsettingViewersAreNotPaddedTwice() {
        listOf(Route.CaseDocViewer.path, Route.AhcDocumentViewer.path, Route.DocFileViewer.path, Route.NoticeDocViewer.path,
            Route.VideoLobby.path, Route.DoLanding.path).forEach { assertFalse(it, shellPadsStatusBar(it)); assertTrue(it, drawsOwnDarkStatusBar(it)) }
        assertFalse(drawsOwnDarkStatusBar(Route.LeadAhc.path))
        assertFalse(drawsOwnDarkStatusBar(Route.Home.path))
    }
}
