package com.legumlex.client.push

import com.legumlex.client.feature.board.COUNSEL_ALERTS_LINK
import com.legumlex.client.feature.workspace.LinkHold
import com.legumlex.client.feature.workspace.Mode
import com.legumlex.client.feature.workspace.linkHold
import com.legumlex.client.ui.navigation.Route
import org.junit.Assert.assertEquals
import org.junit.Test

class PushRoutingTest {
    @Test fun counselPushUsesDailyBoardChannel() {
        assertEquals(PushSetup.COUNSEL_CHANNEL_ID, PushSetup.channelFor(mapOf("workspace" to "counsel", "alert_id" to "5")))
        assertEquals(PushSetup.DEFAULT_CHANNEL_ID, PushSetup.channelFor(mapOf("workspace" to "portal")))
        assertEquals(PushSetup.DEFAULT_CHANNEL_ID, PushSetup.channelFor(mapOf("route" to "invoice")))
        assertEquals("legum_lex_default", PushSetup.DEFAULT_CHANNEL_ID)
    }

    @Test fun deepLinkWaitsForSplashThenGoes() {
        assertEquals(LinkHold.Wait, linkHold(null, Mode.Unknown))
        assertEquals(LinkHold.Wait, linkHold(Route.Splash.path, Mode.Counsel))
        assertEquals(LinkHold.Wait, linkHold(Route.Choose.path, Mode.Unknown))
        assertEquals(LinkHold.Wait, linkHold(Route.Home.path, Mode.Unknown))
        assertEquals(LinkHold.Go, linkHold(Route.Home.path, Mode.Counsel))
        assertEquals(LinkHold.Drop, linkHold(Route.Login.path, Mode.Unknown))
    }

    @Test fun summaryLinkIsTheAlertsList() {
        assertEquals("legumlex://counsel/alerts", COUNSEL_ALERTS_LINK)
    }
}
