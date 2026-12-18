package com.legumlex.client.feature.board

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import com.legumlex.client.feature.counsel.canAddCertificate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ArrowOutward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.feature.auth.DeskYellow
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Counsel Home, first steps (REQ-008 7g, REQ-111 A1): while board/home says first_steps.show, two big swipeable cards stand in place of the Specialty
 * Trait and the tiles: Bring Your Cases (opens a sheet of three: Add By Case Number, Add By CNR, Import Cases) and Load Credits (the deposit sheet).
 * The server decides what counts as "no cases yet" (show); every figure on the cards is the server's, none is made up here.
 */

/**
 * board/home `first_steps`: show, how many cases, the balance, and what the trial gave (all optional; absent means today's Home).
 * [searchTenths] is the search price in tenths of a credit (6 = 0.6); null while the server does not send it, and the figure then does not show.
 */
data class FirstSteps(val show: Boolean, val cases: Int, val balance: Int, val trialCredits: Int, val trialGiven: Boolean, val searchTenths: Int? = null)

internal fun parseFirstSteps(d: Any?): FirstSteps? {
    val m = d as? Map<*, *> ?: return null
    if (m["show"] != true) return null
    fun n(k: String) = (m[k] as? Number)?.toInt() ?: m[k]?.toString()?.toIntOrNull() ?: 0
    val tenths = ((m["search_tenths"] as? Number)?.toInt() ?: m["search_tenths"]?.toString()?.toIntOrNull())?.takeIf { it > 0 }
    return FirstSteps(true, n("cases"), n("balance"), n("trial_credits"), m["trial_given"] == true, tenths)
}

/** What the two cards and the sheet print, all from the server's figures. A null price or district means the server gave none: that line is left out. */
internal data class FirstStepFigures(
    val cases: Int, val balance: Int, val district: String, val searchPrice: String?, val cnrCredits: Int?,
    val trialLeft: Int?, val balanceFill: Float,
)

/** The mockup's balance bar: the trial left as a share of what the trial gave (never under 4%), else full when credits are held, else empty. */
internal fun firstStepFigures(fs: FirstSteps, homeDistrict: String, districts: List<String>, trialLeft: Int?, costAdd: Int?): FirstStepFigures {
    val fill = when {
        trialLeft != null -> (100 * trialLeft.toDouble() / maxOf(1, fs.trialCredits)).roundToInt().coerceIn(4, 100) / 100f
        fs.balance > 0 -> 1f
        else -> 0f
    }
    return FirstStepFigures(
        fs.cases, fs.balance, homeDistrict.ifBlank { districts.firstOrNull().orEmpty() },
        fs.searchTenths?.let { tenthsLabel(it) }, costAdd?.takeIf { it > 0 }, trialLeft, fill,
    )
}

/** 6 -> "0.6", 10 -> "1", 15 -> "1.5". */
internal fun tenthsLabel(t: Int): String = if (t % 10 == 0) (t / 10).toString() else "${t / 10}.${t % 10}"

private val Ink = Color(0xFF1E1E1C)
private val Paper = Color(0xFFF4F3EF)
private val SheetInk = Color(0xFF141413)
private val Warm = Color(0xFFA9A7A2)

/** Next card peeks: the page is the width less a margin on the right. */
private val Peek = 56.dp

@Composable
private fun cardScale(state: PagerState, page: Int): Pair<Float, Float> {
    val off = abs((state.currentPage - page) + state.currentPageOffsetFraction).coerceIn(0f, 1f)
    return (1f - 0.06f * off) to (1f - 0.3f * off)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FirstStepsBlock(
    fs: FirstSteps, onRefresh: () -> Unit, onCredits: () -> Unit, onOpenCase: ((Int) -> Unit)? = null,
    homeDistrict: String = "", districts: List<String> = emptyList(),
) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val scope = rememberCoroutineScope()
    var importing by rememberSaveable { mutableStateOf(false) }
    var byCnr by rememberSaveable { mutableStateOf(false) }
    var byNumber by rememberSaveable { mutableStateOf(false) }
    var sheet by rememberSaveable { mutableStateOf(false) }
    var wallet by remember { mutableStateOf<CreditsData?>(null) }
    var deposit by remember { mutableStateOf<DepositSeed?>(null) }
    var costAdd by remember { mutableStateOf<Int?>(null) }
    val view by BoardHub.view.collectAsState()
    val pending = awaitingApproval()
    val figures = firstStepFigures(fs, homeDistrict, districts, view.trial?.left, costAdd)
    LaunchedEffect(Unit) { repo.credits().onSuccess { costAdd = shownCost(it.costAdd) } }
    val pager = rememberPagerState { 2 }
    val openCredits = {
        scope.launch {
            repo.credits().onSuccess { c -> wallet = c; BoardHub.applyBalance(c.balance); if (c.creditView !== CreditView.UNKNOWN) BoardHub.setView(c.creditView); if (c.creditView.custom != null || view.custom != null) deposit = DepositSeed(null) }
                .onFailure { Toast.makeText(context, it.boardMessage(), Toast.LENGTH_LONG).show() } // REQ-112 A4
        }
        Unit
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Start\nYour Diary", fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 37.sp, letterSpacing = (-0.7).sp, color = Lex.colors.foreground, modifier = Modifier.padding(top = 4.dp))
        // Both cards sit in a pager: the next one peeks, and the one in hand is full size.
        HorizontalPager(pager, contentPadding = PaddingValues(end = Peek), pageSpacing = 14.dp, modifier = Modifier.fillMaxWidth()) { page ->
            val (scale, alpha) = cardScale(pager, page)
            val lift = Modifier.graphicsLayer { scaleX = scale; scaleY = scale; this.alpha = alpha }
            if (page == 0) CasesCard(figures, lift) { sheet = true }
            else CreditsCard(figures, locked = pending, lift) { openCredits() }
        }
        Dots(2, pager.currentPage, dark = Lex.colors.isDark, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
    if (sheet) {
        ModalBottomSheet(onDismissRequest = { sheet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SheetInk, contentColor = Paper) {
            WaysSheet(figures, pending, onClose = { sheet = false },
                onNumber = { sheet = false; byNumber = true }, onCnr = { sheet = false; byCnr = true }, onImport = { sheet = false; importing = true })
        }
    }
    val d = wallet; val seed = deposit; val custom = d?.creditView?.custom ?: view.custom
    if (seed != null && d != null && custom != null) {
        DepositSheet(
            seed, custom, d.quickLoad, d.packs.map { PaywallPack(it.key, it.label, it.credits, it.price, "") }, d.firstLoadMatched, d.card, d.balance,
            onClose = { deposit = null }, onDone = { deposit = null; onRefresh() },
        )
    }
    if (importing) ImportFlow(onClose = { importing = false }, onChanged = onRefresh)
    if (byNumber) CaseNumberWizard(onClose = { byNumber = false }, onBuy = { byNumber = false; onCredits() }, onOpenCase = onOpenCase, searchTenths = fs.searchTenths, onAdded = { _, bal ->
        byNumber = false
        BoardHub.applyBalance(bal)
        Toast.makeText(context, "Case added. Balance: ${creditsLabel(bal)}.", Toast.LENGTH_LONG).show()
        onRefresh()
    })
    if (byCnr) CnrWizard(onClose = { byCnr = false }, onBuy = { byCnr = false; onCredits() }, onAdded = { _, bal ->
        byCnr = false
        BoardHub.applyBalance(bal)
        Toast.makeText(context, "Case added. Balance: ${creditsLabel(bal)}.", Toast.LENGTH_LONG).show()
        onRefresh()
    })
}


@Composable
private fun Dots(n: Int, current: Int, dark: Boolean, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(n) { i ->
            Box(Modifier.height(8.dp).width(if (i == current) 22.dp else 8.dp).clip(RoundedCornerShape(4.dp)).background(if (i == current) DeskYellow else if (dark) Color(0xFF4A4945) else Color(0xFFB5B3AE)))
        }
    }
}

/** The mockup's pill that stands where the arrow would be on a paid card while the registration is under review. */
@Composable
private fun ApprovalPill(onInk: Boolean) {
    // REQ-116: the stage's own word; Verify To Unlock opens the certificate sheet.
    val n by BoardHub.notice.collectAsState()
    Text(com.legumlex.client.feature.counsel.lockLabel(n?.state) ?: "Awaiting Approval", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (onInk) Paper else Color(0xFF2F2F2F),
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(if (onInk) Ink else Color(0xFFE4E3E1))
            .then(if (n.canAddCertificate()) Modifier.clickable { com.legumlex.client.feature.counsel.VerifyBus.show() } else Modifier)
            .padding(horizontal = 10.dp, vertical = 6.dp))
}

/** One big card: round DeskYellow icon top left, the arrow circle (or the approval pill) top right, the title, then the context rows. */
@Composable
private fun BigCard(
    title: String, icon: ImageVector, bg: Color, ink: Color, line: Color, locked: Boolean, height: Dp, iconBg: Color, iconInk: Color, titleSize: Int,
    modifier: Modifier, onClick: () -> Unit, context: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth().height(height).clip(shape).background(bg).then(if (locked) Modifier else Modifier.clickable(onClick = onClick)).padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(CircleShape).background(iconBg), contentAlignment = Alignment.Center) { Icon(icon, null, tint = iconInk, modifier = Modifier.size(24.dp)) }
            if (locked) ApprovalPill(onInk = bg == Ink)
            else Box(Modifier.size(40.dp).border(1.5.dp, line, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.ArrowOutward, null, tint = ink, modifier = Modifier.size(18.dp)) }
        }
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = titleSize.sp, lineHeight = (titleSize * 1.1f).sp, letterSpacing = (-0.3).sp, color = ink)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { context() }
    }
}

@Composable
private fun Bar(fill: Float, track: Color, on: Color, modifier: Modifier = Modifier) {
    Box(modifier.height(6.dp).clip(RoundedCornerShape(3.dp)).background(track)) { Box(Modifier.fillMaxWidth(fill.coerceIn(0f, 1f)).fillMaxHeight().background(on)) }
}

/** "<b>0</b> In Your Diary": a bold figure then its words. */
@Composable
private fun Figure(n: String, rest: String, color: Color) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(n, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = color, maxLines = 1)
        Text(rest, fontSize = 13.sp, color = color, maxLines = 1, modifier = Modifier.padding(bottom = 2.dp))
    }
}

@Composable
private fun Medallion(size: Dp, bg: Color, ring: Color, ringWidth: Dp = 2.dp, content: @Composable () -> Unit = {}) {
    Box(Modifier.size(size).clip(CircleShape).background(bg).border(ringWidth, ring, CircleShape), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun CasesCard(f: FirstStepFigures, modifier: Modifier, onOpen: () -> Unit) {
    BigCard("Bring Your Cases", Icons.Outlined.AccountBalance, Ink, Paper, Color(0xFF4A4945), false, 300.dp, DeskYellow, Ink, 30, modifier, onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy((-9).dp)) {
                Medallion(32.dp, DeskYellow, Ink) { Icon(Icons.Outlined.Search, null, tint = Ink, modifier = Modifier.size(15.dp)) }
                Medallion(32.dp, Color(0xFFE4E3E1), Ink) { Icon(Icons.Outlined.QrCode2, null, tint = Ink, modifier = Modifier.size(15.dp)) }
                Medallion(32.dp, Color(0xFFCFCDC8), Ink) { Icon(Icons.Outlined.FileDownload, null, tint = Ink, modifier = Modifier.size(15.dp)) }
            }
            Text("Number · CNR · Import", fontSize = 13.sp, color = Warm)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Figure(f.cases.toString(), "In Your Diary", Paper)
            Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF3A3935))) { Box(Modifier.width(6.dp).fillMaxHeight().background(DeskYellow)) }
        }
    }
}

@Composable
private fun CreditsCard(f: FirstStepFigures, locked: Boolean, modifier: Modifier, onOpen: () -> Unit) {
    val dark = Lex.colors.isDark
    val bg = if (dark) Color(0xFF2E2E2C) else Color(0xFFCFCDC8)
    val ink = if (dark) Paper else Ink
    val mu = if (dark) Warm else Color(0xFF4A4945)
    val ring = bg
    BigCard("Load Credits", Icons.Outlined.AccountBalanceWallet, bg, ink, if (dark) Color(0xFF4A4945) else Color(0xFF9C9A95), locked, 300.dp, DeskYellow, Ink, 30, modifier, onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                Medallion(30.dp, DeskYellow, ring) { Text("₹", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Ink) }
                Medallion(30.dp, DeskYellow, ring)
                Medallion(30.dp, DeskYellow, ring)
            }
            f.searchPrice?.let { Text("From $it A Search", fontSize = 13.sp, color = mu) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Figure(creditsText(f.balance), "Credits", ink)
            Bar(f.balanceFill, if (dark) Color(0xFF4A4945) else Color(0xFFB5B3AE), if (dark) DeskYellow else Ink, Modifier.weight(1f))
            if (f.trialLeft != null) Text("Trial", fontSize = 12.sp, color = mu)
        }
    }
}

/** The sheet: a pager of three ways to bring cases. Paid ways are locked (badge, no open) while the registration is under review; Import is free. */
@Composable
private fun WaysSheet(f: FirstStepFigures, pending: Boolean, onClose: () -> Unit, onNumber: () -> Unit, onCnr: () -> Unit, onImport: () -> Unit) {
    val pager = rememberPagerState { 3 }
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Bring Your Cases", fontWeight = FontWeight.SemiBold, fontSize = 26.sp, color = Paper)
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, "Close", tint = Paper, modifier = Modifier.size(22.dp)) }
        }
        Spacer(Modifier.height(14.dp))
        HorizontalPager(pager, contentPadding = PaddingValues(start = 20.dp, end = 20.dp + Peek), pageSpacing = 14.dp, modifier = Modifier.fillMaxWidth()) { page ->
            val (scale, alpha) = cardScale(pager, page)
            val lift = Modifier.graphicsLayer { scaleX = scale; scaleY = scale; this.alpha = alpha }
            when (page) {
                0 -> WayCard("Add By Case Number", Icons.Outlined.Search, DeskYellow, Ink, Color(0xFF4A3F0C), true, pending, lift, onNumber) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (f.district.isNotBlank()) Row(Modifier.clip(RoundedCornerShape(14.dp)).background(Ink).padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Outlined.LocationOn, null, tint = DeskYellow, modifier = Modifier.size(12.dp))
                            Text(f.district, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        f.searchPrice?.let { Text("$it Credit A Search", fontSize = 13.sp, color = Color(0xFF4A3F0C)) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(6) { i -> Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (i == 0) Ink else Ink.copy(alpha = 0.25f))) }
                        }
                        Text("${CASE_NUMBER_STEPS.size} Steps", fontSize = 12.sp, color = Color(0xFF4A3F0C), maxLines = 1)
                    }
                }
                1 -> WayCard("Add By CNR", Icons.Outlined.QrCode2, Color(0xFFE4E3E1), Ink, Color(0xFF4A4945), true, pending, lift, onCnr) {
                    f.cnrCredits?.let { Text(if (it == 1) "1 Credit" else "$it Credits", fontSize = 13.sp, color = Color(0xFF4A4945)) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            repeat(16) { Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(2.dp)).background(Ink.copy(alpha = 0.22f))) }
                        }
                        Text("$CNR_LENGTH Characters", fontSize = 12.sp, color = Color(0xFF4A4945), maxLines = 1)
                    }
                }
                else -> WayCard("Import Cases", Icons.Outlined.FileDownload, Color(0xFFCFCDC8), Ink, Color(0xFF4A4945), false, pending, lift, onImport) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                            listOf("eC" to Paper, "XLS" to Color(0xFFE4E3E1), "CSV" to DeskYellow).forEach { (t, c) ->
                                Box(Modifier.size(width = 30.dp, height = 36.dp).clip(RoundedCornerShape(5.dp)).background(c).border(2.dp, Color(0xFFCFCDC8), RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) { Text(t, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = Ink) }
                            }
                        }
                        Text("eCourts App · Spreadsheet", fontSize = 13.sp, color = Color(0xFF4A4945))
                    }
                    Figure("All", "Your Cases At Once", Ink)
                }
            }
        }
        Dots(3, pager.currentPage, dark = true, modifier = Modifier.padding(top = 18.dp).align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun WayCard(
    title: String, icon: ImageVector, bg: Color, ink: Color, mu: Color, paid: Boolean, pending: Boolean, modifier: Modifier, onClick: () -> Unit, context: @Composable () -> Unit,
) {
    // Yellow card: the icon wears ink on yellow reversed (yellow on ink), as the mockup has it.
    val yellow = bg == DeskYellow
    BigCard(title, icon, bg, ink, Ink.copy(alpha = 0.35f), paid && pending, 262.dp, if (yellow) Ink else DeskYellow, if (yellow) DeskYellow else Ink, 27, modifier, onClick, context)
}
