package com.legumlex.client.feature.board

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.launch

/*
 * Counsel Home, first steps (REQ-008 7g): while board/home says first_steps.show, the Bring Your Cases card and Load Credits stand in place of the
 * Specialty Trait and the tiles. The server decides what counts as "no cases yet" (show); the app only draws it.
 */

/** board/home `first_steps`: show, how many cases, the balance, and what the trial gave (all optional; absent means today's Home). */
data class FirstSteps(val show: Boolean, val cases: Int, val balance: Int, val trialCredits: Int, val trialGiven: Boolean)

internal fun parseFirstSteps(d: Any?): FirstSteps? {
    val m = d as? Map<*, *> ?: return null
    if (m["show"] != true) return null
    fun n(k: String) = (m[k] as? Number)?.toInt() ?: m[k]?.toString()?.toIntOrNull() ?: 0
    return FirstSteps(true, n("cases"), n("balance"), n("trial_credits"), m["trial_given"] == true)
}

@Composable
internal fun FirstStepsBlock(fs: FirstSteps, onRefresh: () -> Unit, onCredits: () -> Unit, onOpenCase: ((Int) -> Unit)? = null) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val scope = rememberCoroutineScope()
    var importing by rememberSaveable { mutableStateOf(false) }
    var byCnr by rememberSaveable { mutableStateOf(false) }
    var byNumber by rememberSaveable { mutableStateOf(false) }
    var wallet by remember { mutableStateOf<CreditsData?>(null) }
    var deposit by remember { mutableStateOf<DepositSeed?>(null) }
    val view by BoardHub.view.collectAsState()
    val pending = awaitingApproval()
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth().clip(shape).background(Lex.colors.card).border(1.dp, Lex.colors.border, shape)) {
            Text("Bring Your Cases", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Lex.colors.foreground, modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp))
            CaseRow("Add By Case Number", Icons.Outlined.Search, yellow = true, locked = pending) { byNumber = true }
            RowDivider()
            CaseRow("Add By CNR", Icons.Outlined.QrCode2, yellow = false, locked = pending) { byCnr = true }
            RowDivider()
            CaseRow("Import Cases", Icons.Outlined.FileDownload, yellow = false, locked = false) { importing = true }
        }
        // REQ-111: Load Credits opens the deposit sheet in place, as the wall does; awaiting approval has no credits to load.
        if (!pending) Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Lex.colors.foreground).clickable {
                scope.launch { repo.credits().onSuccess { c -> wallet = c; BoardHub.applyBalance(c.balance); if (c.creditView !== CreditView.UNKNOWN) BoardHub.setView(c.creditView); if (c.creditView.custom != null || view.custom != null) deposit = DepositSeed(null) } }
            }.padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Outlined.AccountBalanceWallet, null, tint = Lex.colors.background, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Load Credits", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Lex.colors.background)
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
    if (byNumber) CaseNumberWizard(onClose = { byNumber = false }, onBuy = { byNumber = false; onCredits() }, onOpenCase = onOpenCase, onAdded = { _, bal ->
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
private fun RowDivider() = Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp).background(Lex.colors.border))

/** One full-width row of fixed height: icon tile, title, chevron. A locked row (awaiting approval) shows the badge and does not open. */
@Composable
private fun CaseRow(title: String, icon: ImageVector, yellow: Boolean, locked: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(60.dp).then(if (locked) Modifier else Modifier.clickable(onClick = onClick)).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(if (yellow) com.legumlex.client.feature.auth.DeskYellow else Lex.colors.muted), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (yellow) Color(0xFF151513) else Lex.colors.foreground, modifier = Modifier.size(20.dp))
        }
        Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Lex.colors.foreground)
        if (locked) AwaitingApproval() else Icon(Icons.Outlined.ChevronRight, null, tint = Lex.colors.mutedForeground, modifier = Modifier.size(20.dp))
    }
}
