package com.legumlex.client.compose

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.legumlex.client.feature.profile.AccountsState
import com.legumlex.client.feature.profile.accountsNow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Test

private class NoApplier : AbstractApplier<Unit>(Unit) {
    override fun insertTopDown(index: Int, instance: Unit) {}
    override fun insertBottomUp(index: Int, instance: Unit) {}
    override fun remove(index: Int, count: Int) {}
    override fun move(from: Int, to: Int, count: Int) {}
    override fun onClear() {}
}

/** AppShell's shape around the account switcher: the read, then a saveable. With `state?.collectAsState()` here this test fails as the app did. */
@Composable
private fun Shell(state: StateFlow<AccountsState>?) {
    val all = accountsNow(state)
    rememberSaveable { mutableStateOf(all.size) }
}

class SlotTableTest {
    @Test fun signed_out_then_in_then_out() {
        val composition = Composition(NoApplier(), Recomposer(Dispatchers.Unconfined))
        val accounts = MutableStateFlow(AccountsState())
        for (state in listOf(null, accounts, null, accounts)) composition.setContent { Shell(state) }
        composition.dispose()
    }
}
