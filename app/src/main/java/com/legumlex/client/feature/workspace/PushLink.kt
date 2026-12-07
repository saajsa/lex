package com.legumlex.client.feature.workspace

import com.legumlex.client.ui.navigation.Route

/** REQ-087 A5: what to do with a tapped push's deep link right now. */
enum class LinkHold { Wait, Drop, Go }

/**
 * A cold start opens on Splash, which settles the workspace and then replaces the whole back stack, so a link followed earlier is lost
 * (a counsel case push landed on Home). Hold it until the app has settled on a screen of its own with its workspace known;
 * a person at Sign In has no sign-in to open it with, so it is dropped.
 */
fun linkHold(route: String?, mode: Mode): LinkHold = when {
    route == null || route == Route.Splash.path || route == Route.Choose.path -> LinkHold.Wait
    route == Route.Login.path -> LinkHold.Drop
    mode == Mode.Unknown -> LinkHold.Wait
    else -> LinkHold.Go
}
