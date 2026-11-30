package com.bodhiscan.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.bodhiscan.tv.ads.RumorConfig
import com.bodhiscan.tv.ads.RumorPlayback
import com.bodhiscan.tv.data.model.VideoItem

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    video: VideoItem,
    onDismiss: () -> Unit,
    ads: RumorConfig? = null,
    adSession: String = "",
    modifier: Modifier = Modifier
) {
    BackHandler { onDismiss() }
    // AndroidView.factory is not rerun for ordinary recomposition. Recreate and
    // release the player when the selected tape changes. A late config response
    // applies to the next tape; it must not restart content already playing.
    key(video.videoUrl) {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        var playback by remember { mutableStateOf<RumorPlayback?>(null) }
        var view by remember { mutableStateOf<PlayerView?>(null) }
        var failed by remember { mutableStateOf(false) }
        Box(modifier.fillMaxSize().background(Color.Black).testTag("video_player_screen")) {
            AndroidView(factory = { context ->
                PlayerView(context).apply {
                    useController = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                    setShowNextButton(false); setShowPreviousButton(false)
                    contentDescription = video.title
                    view = this
                    playback = RumorPlayback(context, this, video.videoUrl, ads, adSession, onDismiss, { failed = true })
                    requestFocus()
                }
            }, modifier = Modifier.fillMaxSize())
            if (failed) {
                Button(onClick = onDismiss, modifier = Modifier.align(Alignment.Center).testTag("player_error_back")) {
                    Text("Playback unavailable · Back to tapes")
                }
            }
            Text(video.title, color=Color.White, modifier=Modifier.align(Alignment.TopStart).padding(16.dp).testTag("player_video_title"))
        }
        DisposableEffect(lifecycle) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) playback?.player?.pause()
            }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer); playback?.release(view); playback=null; view=null }
        }
    }
}
