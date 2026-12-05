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
        assertTrue(shellPadsStatusBar(Route.LeadOnboard.path))
        assertTrue(shellPadsStatusBar(Route.NewConsultation.path))
        assertTrue(shellPadsStatusBar(Route.BoardSheet.path))
    }

    @Test fun selfInsettingViewersAreNotPaddedTwice() {
        listOf(Route.CaseDocViewer.path, Route.AhcDocumentViewer.path, Route.DocFileViewer.path, Route.NoticeDocViewer.path,
            Route.VideoLobby.path, Route.DoLanding.path).forEach { assertFalse(it, shellPadsStatusBar(it)); assertTrue(it, drawsOwnDarkStatusBar(it)) }
        assertFalse(drawsOwnDarkStatusBar(Route.LeadOnboard.path))
        assertFalse(drawsOwnDarkStatusBar(Route.Home.path))
    }
}
