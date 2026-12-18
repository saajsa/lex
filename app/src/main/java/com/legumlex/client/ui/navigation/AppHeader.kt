package com.legumlex.client.ui.navigation

import com.legumlex.client.tour.tourTarget
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.feature.counsel.isVerified
import com.legumlex.client.ui.brand.LegumMark
import com.legumlex.client.ui.theme.Lex

/**
 * App-wide header — Mylex's top bar on a phone: the mark with "Legum Lex /
 * Client Portal" on the left (a back arrow before it on non-root screens), the
 * bell and the contact's initials on the right; the initials open Profile.
 * Owned by the top-level Scaffold so every screen shares one chrome.
 *
 * The bar consumes the status-bar inset (statusBarsPadding), so the Scaffold's
 * content padding places screen bodies cleanly beneath it.
 */
@Composable
fun AppHeader(
    showBack: Boolean,
    onBack: () -> Unit,
    onNotifications: () -> Unit = {},
    unreadCount: Int = 0,
    onOffice: (() -> Unit)? = null,
    initials: String? = null,
    avatarUrl: String? = null,
    onProfile: () -> Unit = {},
    /** A lead has no notifications: the bell is the client's. */
    showBell: Boolean = true,
    subtitle: String = "Client Portal",
    /** The Counsel workspace's mark: the subtitle is spaced capitals ("COUNSEL"). */
    spacedSubtitle: Boolean = false,
    /** The Counsel header (REQ-107): no mark, no credits, no right-hand avatar; [cardName] shows a profile card on the left. */
    counsel: Boolean = false,
    /** Counsel, off Home: the short name beside the avatar; null on Home (left side empty). */
    cardName: String? = null,
    /** The Counsel workspace's Sign Out symbol button, beside the profile circle. */
    onSignOut: (() -> Unit)? = null,
    /** Switch Workspace beside Sign Out, for a person who holds both workspaces. */
    onSwitchWorkspace: (() -> Unit)? = null,
    /** Where the switch goes ("Counsel Workspace" or "Client Portal"): its name on a long press and to a screen reader. */
    switchLabel: String = "",
    /** The account switch, beside the bell (shown only to a person with more than one account). */
    accountSwitch: (@Composable () -> Unit)? = null,
) {
    // Chrome: a solid step deeper than the page, with a hairline where they meet.
    Surface(color = Lex.colors.chrome, tonalElevation = 0.dp, shadowElevation = 0.dp) {
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            // REQ-085 A7: on a narrow phone with every symbol present the row must not clip. The words give way first (they
            // ellipsise to nothing), then the symbol buttons shrink from 48 to 40 dp.
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val symbols = listOf(showBack, onOffice != null, accountSwitch != null, showBell, onSwitchWorkspace != null, onSignOut != null).count { it }
            val rowWidth = maxWidth
            val btn = headerButtonSize(rowWidth.value, symbols, false, initials != null && !counsel).dp
            Row(
                Modifier.fillMaxWidth().height(56.dp).padding(start = if (showBack) 4.dp else 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showBack) {
                    IconButton(onClick = onBack, modifier = Modifier.size(btn)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Lex.colors.foreground)
                    }
                }
                if (counsel && cardName != null && initials != null) {
                    // Counsel off Home: the greeting group; Home keeps the mark and word mark below.
                    ProfileCard(cardName, initials, avatarUrl, onProfile)
                    Spacer(Modifier.weight(1f))
                } else {
                LegumMark(size = 24.dp, fillColor = Lex.colors.foreground)
                Spacer(Modifier.width(10.dp))
                // Words that cannot show whole are not shown at all ("Legu…" reads as broken); asked again when the width changes.
                val wordsFitState = androidx.compose.runtime.remember(rowWidth) { androidx.compose.runtime.mutableStateOf(true) }
                val wordsFit = wordsFitState.value
                val fits: (androidx.compose.ui.text.TextLayoutResult) -> Unit = { if (it.hasVisualOverflow) wordsFitState.value = false }
                Column(Modifier.weight(1f).then(if (wordsFit) Modifier else Modifier.alpha(0f).clearAndSetSemantics {})) {
                    // On a screen with a back arrow the Counsel header drops the "Legum Lex" word, so the mark and
                    // COUNSEL fit on one line on a narrow screen.
                    if (!(showBack && spacedSubtitle)) Text(
                        "Legum Lex", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground, lineHeight = 18.sp,
                        maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, onTextLayout = fits,
                    )
                    Text(
                        subtitle, fontSize = 11.5.sp, color = Lex.colors.mutedForeground, lineHeight = 14.sp, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        letterSpacing = if (spacedSubtitle) 2.4.sp else androidx.compose.ui.unit.TextUnit.Unspecified,
                        fontWeight = if (spacedSubtitle) FontWeight.SemiBold else null, onTextLayout = fits,
                    )
                }
                }
                // The Digital Office, beside the bell (owner, 2026-10-20: it left
                // the bottom bar when Consult took the centre).
                if (onOffice != null) IconButton(onClick = onOffice, modifier = Modifier.size(btn)) {
                    Icon(Icons.Outlined.Videocam, contentDescription = "Digital Office", tint = Lex.colors.secondaryForeground)
                }
                accountSwitch?.invoke()
                if (showBell) Box {
                    IconButton(onClick = onNotifications, modifier = Modifier.size(btn)) {
                        Icon(Icons.Outlined.Notifications, contentDescription = "Notifications", tint = Lex.colors.secondaryForeground, modifier = Modifier.tourTarget(com.legumlex.client.tour.TourKeys.Bell))
                    }
                    if (unreadCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = (-6).dp, y = 6.dp)
                                .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                                .clip(CircleShape)
                                .background(Lex.colors.danger.solid)
                                .border(2.dp, Lex.colors.chrome, CircleShape)
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.5.sp,
                                color = androidx.compose.ui.graphics.Color.White,
                            )
                        }
                    }
                }
                if (onSwitchWorkspace != null) SwitchButton(switchLabel.ifBlank { "Switch Workspace" }, btn, onSwitchWorkspace)
                if (initials != null && !counsel) {
                    Spacer(Modifier.width(4.dp))
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Lex.colors.muted)
                            .border(1.dp, Lex.colors.border, CircleShape)
                            .clickable(onClick = onProfile),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(initials, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                        // Their photo over the initials, when they have one.
                        if (avatarUrl != null) {
                            coil.compose.AsyncImage(
                                model = avatarUrl, contentDescription = "Your profile",
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier.size(36.dp).clip(CircleShape),
                            )
                        }
                    }
                }
                // Owner, 24 Nov 2026: Sign Out is always last, at the far right, after the profile circle.
                if (onSignOut != null) SignOutButton(btn, onSignOut)
            }
            }
            HorizontalDivider(color = Lex.colors.chromeRule, thickness = 1.dp)
        }
    }
}

/** REQ-107 A1: round avatar 40 dp (photo, else initials) and a two-line greeting over the short name; no pill; opens Profile. */
@Composable
private fun ProfileCard(name: String, initials: String, avatarUrl: String?, onClick: () -> Unit) {
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    Row(Modifier.height(48.dp).widthIn(max = 220.dp).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(com.legumlex.client.feature.auth.DeskYellow), contentAlignment = Alignment.Center) {
            Text(initials, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = androidx.compose.ui.graphics.Color.Black)
            if (avatarUrl != null) coil.compose.AsyncImage(
                model = avatarUrl, contentDescription = "Your profile",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.size(40.dp).clip(CircleShape),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(greeting(hour), style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp), color = Lex.colors.mutedForeground, maxLines = 1)
            // REQ-116: the Verified mark follows the name once the firm has checked the certificate.
            val verified = com.legumlex.client.feature.board.BoardHub.notice.collectAsState().value.isVerified()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f, fill = false), fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                if (verified) com.legumlex.client.feature.counsel.VerifiedMark(Modifier.padding(start = 5.dp))
            }
        }
    }
}

/** The greeting for a local hour of day (0 to 23). */
internal fun greeting(hour: Int): String = when {
    hour < 12 -> "Good Morning"
    hour < 17 -> "Good Afternoon"
    else -> "Good Evening"
}

/** The card's short name: the first name, or "Adv. X" when the name starts with a title. */
internal fun shortName(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "Profile"
        parts[0].trimEnd('.').lowercase() in setOf("adv", "advocate", "mr", "mrs", "ms", "dr", "shri", "smt") && parts.size > 1 -> "Adv. ${parts[1]}"
        else -> parts[0]
    }
}

@Composable
private fun CountBadge(count: Int, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Box(
        modifier = modifier
            .offset(x = (-6).dp, y = 6.dp)
            .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
            .clip(CircleShape)
            .background(bg)
            .border(2.dp, Lex.colors.chrome, CircleShape)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (count > 9) "9+" else count.toString(), fontWeight = FontWeight.Bold, fontSize = 9.5.sp, color = fg)
    }
}

/** Sign Out as a symbol button; a long press names it. The confirm dialog is the caller's. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SwitchButton(label: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    androidx.compose.material3.TooltipBox(
        positionProvider = com.legumlex.client.feature.board.OnScreenTooltip,
        tooltip = { PlainTooltip { Text(label) } },
        state = androidx.compose.material3.rememberTooltipState(),
    ) {
        IconButton(onClick = onClick, modifier = Modifier.size(size)) {
            Icon(Icons.Outlined.SwapHoriz, contentDescription = label, tint = Lex.colors.secondaryForeground)
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SignOutButton(size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    androidx.compose.material3.TooltipBox(
        positionProvider = com.legumlex.client.feature.board.OnScreenTooltip,
        tooltip = { PlainTooltip { Text("Sign Out") } },
        state = androidx.compose.material3.rememberTooltipState(),
    ) {
        IconButton(onClick = onClick, modifier = Modifier.size(size)) {
            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = "Sign Out", tint = Lex.colors.secondaryForeground)
        }
    }
}

/**
 * The header's symbol-button size (dp) for a row this wide: 48 while the row's fixed parts fit, else 40. Fixed parts: the side
 * padding (24), the mark and its gap (34), each symbol (48), the credits chip (56), the profile circle (40) and room for a few
 * letters of the words (40). The words themselves always give way first.
 */
internal fun headerButtonSize(width: Float, symbols: Int, chip: Boolean, profile: Boolean): Float {
    val fixed = 24f + 34f + 40f + (if (chip) 56f else 0f) + (if (profile) 40f else 0f)
    return if (fixed + symbols * 48f <= width) 48f else 40f
}
