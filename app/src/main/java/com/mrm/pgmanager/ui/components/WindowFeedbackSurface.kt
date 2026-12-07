package com.mrm.pgmanager.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.mrm.pgmanager.ui.feedback.AppFeedback
import com.mrm.pgmanager.ui.feedback.FeedbackEvent
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

private val LocalFeedbackDepth = staticCompositionLocalOf { 0 }

/** میزبان داخلِ همان پنجره است؛ اندازهٔ پیام هندسهٔ فرم/لنگرِ شیت را عوض نمی‌کند. */
@Composable
internal fun WindowFeedbackSurface(content: @Composable () -> Unit) {
    val depth = LocalFeedbackDepth.current + 1
    val channel = remember(depth) { Channel<FeedbackEvent>(Channel.BUFFERED) }
    val events = remember(channel) { channel.receiveAsFlow() }
    var windowToken by remember(channel) { mutableStateOf<Any?>(null) }
    DisposableEffect(channel, depth) {
        val token = AppFeedback.windows.register(depth) { channel.trySend(it).isSuccess }
        windowToken = token
        onDispose { AppFeedback.windows.unregister(token); channel.close() }
    }
    CompositionLocalProvider(LocalFeedbackDepth provides depth) {
        Box {
            content()
            Box(Modifier.matchParentSize()) {
                // Window forms can have several stacked footer actions (copy, share, save,
                // close). Put feedback below the header, not over any of those footers.
                // Only the overlay is positioned; sheet content/anchors do not change.
                // Below the status bar AND the editor header (48dp target + spacing):
                // a bare 56dp sat on the header in full-screen editors.
                AppFeedbackHost(modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding()
                    .padding(top = 72.dp).fillMaxWidth(), events = events, windowToken = windowToken)
            }
        }
    }
}
