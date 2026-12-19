package com.bodhiscan.tv.ui.screens

import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import com.bodhiscan.tv.data.model.TapeSession

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    session: TapeSession,
    onDismiss: () -> Unit,
    ads: RumorConfig? = null,
    adSession: String = "",
    modifier: Modifier = Modifier
) {
    BackHandler { onDismiss() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    key(session, lifecycle) {
        val video = session.video
        var playback by remember { mutableStateOf<RumorPlayback?>(null) }
        var view by remember { mutableStateOf<PlayerView?>(null) }
        var failed by remember { mutableStateOf(false) }
        var controls by remember { mutableStateOf(false) }
        Box(modifier.fillMaxSize().background(Color.Black).testTag("video_player_screen")) {
            AndroidView(factory = { context ->
                PlayerView(context).apply {
                    useController = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                    setShowNextButton(false)
                    setShowPreviousButton(false)
                    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener {
                        controls = it == View.VISIBLE
                    })
                    contentDescription = video.title
                    view = this
                    playback = RumorPlayback(
                        context, this, video.videoUrl, ads, adSession, onDismiss,
                        { failed = true }, session, lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                    )
                    requestFocus()
                }
            }, modifier = Modifier.fillMaxSize())
            if (failed) {
                val retryFocus = remember { FocusRequester() }
                LaunchedEffect(Unit) { retryFocus.requestFocus() }
                Column(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.88f)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("Playback interrupted", color = Color.White)
                    Text("Check the connection. If the link expired, sign in again.", color = Color.LightGray)
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = {
                            failed = false
                            playback?.retry()
                            view?.requestFocus()
                        }, modifier = Modifier.focusRequester(retryFocus).testTag("player_retry")) { Text("Retry") }
                        Button(onClick = onDismiss, modifier = Modifier.testTag("player_error_back")) {
                            Text("Back to tapes")
                        }
                    }
                }
            } else if (controls) {
                Text(video.title, color = Color.White, maxLines = 1,
                    modifier = Modifier.align(Alignment.TopStart).padding(16.dp).testTag("player_video_title"))
            }
        }
        DisposableEffect(lifecycle) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_STOP -> playback?.stop()
                    Lifecycle.Event.ON_START -> playback?.start()
                    else -> Unit
                }
            }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                playback?.release(view)
                playback = null
                view = null
            }
        }
    }
}
