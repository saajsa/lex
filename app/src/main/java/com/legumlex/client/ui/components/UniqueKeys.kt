package com.legumlex.client.ui.components

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable

/** One key per row: a repeated server id gets "#2", "#3"... so a lazy list never sees a duplicate (REQ-097). */
fun <T> uniqueKeys(list: List<T>, id: (T) -> Any): List<Any> {
    val seen = HashMap<Any, Int>()
    return list.map { val k = id(it); val n = (seen[k] ?: 0) + 1; seen[k] = n; if (n == 1) k else "$k#$n" }
}

/** `items(list, key = { it.id })` that cannot crash on repeated ids. */
fun <T> LazyListScope.uniqueItems(list: List<T>, id: (T) -> Any, content: @Composable (T) -> Unit) {
    val keys = uniqueKeys(list, id)
    itemsIndexed(list, key = { i, _ -> keys[i] }) { _, row -> content(row) }
}
