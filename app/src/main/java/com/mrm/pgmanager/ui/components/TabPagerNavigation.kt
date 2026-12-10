package com.mrm.pgmanager.ui.components

import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.mrm.pgmanager.ui.designsystem.MotionPrefs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * One pending tab animation per pager. Even a tap back to the current page must
 * cancel the previous destination: currentPage can still be the starting page
 * while an animation is running. A navigation lock also cancels pending motion.
 */
@Composable
internal fun rememberTabPagerNavigation(
    state: PagerState,
    enabled: Boolean = true
): (Int) -> Unit {
    val scope = rememberCoroutineScope()
    var pending by remember(state) { mutableStateOf<Job?>(null) }
    LaunchedEffect(state, enabled) {
        if (!enabled) {
            val anchor = state.settledPage.coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
            pending?.cancel()
            state.stopScroll()
            // Cancellation alone can leave a half-visible page. A form/editor
            // lock keeps the last settled page fully in view, not its neighbour.
            state.scrollToPage(anchor)
        }
    }
    return { page ->
        if (enabled && page in 0 until state.pageCount) {
            pending?.cancel()
            pending = scope.launch {
                if (MotionPrefs.reduceMotion) state.scrollToPage(page)
                else state.animateScrollToPage(page)
            }
        }
    }
}

/**
 * Horizontal swipe always belongs to the main menus, including inside
 * Manage Panel (its inner tab pagers are tap-only). The only exception is
 * the navigation lock: an open editor or dirty draft must not be swiped away.
 */
internal fun mainPagerSwipeEnabled(navigationLocked: Boolean): Boolean = !navigationLocked
