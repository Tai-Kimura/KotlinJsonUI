package com.kotlinjsonui.dynamic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Per-layout-root runtime value store for two-way bindings that the
 * codegen face keeps inside its generated view state.
 *
 * A declaration like `currentPage: "@{currentPage}"` on a paging
 * collection is a TWO-WAY binding: the generated code writes the page
 * back into its view state on every swipe, so sibling readers of the
 * same property (a page indicator, a label) follow along with no
 * view-model involvement. The dynamic face renders from an immutable
 * data map and had no equivalent write channel — the page indicator's
 * dots never moved on the dynamic face while codegen tracked the swipe
 * (a downstream detail hero, 2026-08-10).
 *
 * [DynamicRuntimeScope] hosts a snapshot-backed override map at each
 * layout root (screen render and collection cell render). Components
 * with a two-way contract write through [LocalDynamicRuntimeWriter];
 * the scope re-renders its subtree with `data + overrides`, so every
 * `@{prop}` reader inside the SAME layout root sees the new value.
 * Values arriving from the real data map (a view-model update) still
 * win the moment they change, and end the write for good: a view model
 * that comes back later to the value it held at the write is obeyed
 * (through 2.69.1 it got the old write again: a pager swiped from page 3
 * to 2 could not be sent back to 3;
 * kjui-dynamic-runtime-override-returns-to-old-value).
 */
val LocalDynamicRuntimeWriter = staticCompositionLocalOf<((String, Any) -> Unit)?> { null }

@Composable
fun DynamicRuntimeScope(
    data: Map<String, Any>,
    content: @Composable (Map<String, Any>) -> Unit
) {
    val overrides = remember { mutableStateMapOf<String, Any>() }
    // For each override, the upstream value observed when it was written.
    // An override only bridges until the data map itself moves: the data
    // map is the authority, so once data[key] differs from this baseline
    // the override is ignored, and taken away below.
    val baseline = remember { mutableMapOf<String, Any?>() }
    val currentData = rememberUpdatedState(data)
    // Stable identity so providing it never invalidates the whole subtree.
    val writer = remember(overrides, baseline) {
        { key: String, value: Any ->
            baseline[key] = currentData.value[key]
            overrides[key] = value
        }
    }
    // Reading the override map's entries here subscribes this scope to writes.
    val effective: Map<String, Any> =
        if (overrides.isEmpty()) {
            data
        } else {
            val live = overrides.filter { (key, value) -> data[key] == baseline[key] && data[key] != value }
            if (live.isEmpty()) data else data + live
        }
    // After the composition, which must not write what it reads. A write made since holds a baseline of its own — the
    // value of the data composed here — so it stays. Taking one away composes this scope once more, with nothing to take.
    SideEffect {
        overrides.keys.filter { data[it] != baseline[it] }.forEach {
            overrides.remove(it)
            baseline.remove(it)
        }
    }
    CompositionLocalProvider(LocalDynamicRuntimeWriter provides writer) {
        content(effective)
    }
}
