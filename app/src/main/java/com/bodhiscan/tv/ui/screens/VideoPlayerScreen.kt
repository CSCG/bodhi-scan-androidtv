package com.bodhiscan.tv.ui.screens

import android.view.KeyEvent
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.bodhiscan.tv.ads.RumorConfig
import com.bodhiscan.tv.ads.RumorPlayback
import com.bodhiscan.tv.data.model.TapeSession
import com.bodhiscan.tv.data.model.VideoChapter
import com.bodhiscan.tv.data.model.activeChapterIndex
import com.bodhiscan.tv.ui.theme.BodhiCardBg
import com.bodhiscan.tv.ui.theme.BodhiCardFocused
import com.bodhiscan.tv.ui.theme.BodhiCardInner
import com.bodhiscan.tv.ui.theme.BodhiCyan
import com.bodhiscan.tv.ui.theme.BodhiTextGrey
import com.bodhiscan.tv.ui.theme.BodhiTextWhite
import kotlinx.coroutines.delay

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    session: TapeSession,
    onDismiss: () -> Unit,
    ads: RumorConfig? = null,
    adSession: String = "",
    modifier: Modifier = Modifier
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    key(session, lifecycle) {
        val video = session.video
        val hasChapters = video.chapters.size >= 2
        var playback by remember { mutableStateOf<RumorPlayback?>(null) }
        var view by remember { mutableStateOf<PlayerView?>(null) }
        var failed by remember { mutableStateOf(false) }
        var controls by remember { mutableStateOf(false) }
        var showChapters by remember { mutableStateOf(false) }
        var activeChapterIdx by remember { mutableIntStateOf(-1) }

        BackHandler {
            if (showChapters) {
                showChapters = false
                view?.requestFocus()
            } else {
                onDismiss()
            }
        }

        LaunchedEffect(showChapters, playback, video.chapters) {
            if (showChapters && hasChapters) {
                while (true) {
                    activeChapterIdx = activeChapterIndex(
                        video.chapters,
                        playback?.currentContentPositionMs() ?: session.positionMs
                    )
                    delay(1000L)
                }
            }
        }

        Box(
            modifier
                .fillMaxSize()
                .background(Color.Black)
                .onPreviewKeyEvent { event ->
                    val native = event.nativeKeyEvent
                    if (hasChapters && !failed && native.action == KeyEvent.ACTION_DOWN &&
                        native.repeatCount == 0 &&
                        (native.keyCode == KeyEvent.KEYCODE_MENU ||
                            native.keyCode == KeyEvent.KEYCODE_INFO ||
                            native.keyCode == KeyEvent.KEYCODE_BOOKMARK)
                    ) {
                        showChapters = !showChapters
                        if (!showChapters) view?.requestFocus()
                        true
                    } else false
                }
                .testTag("video_player_screen")
        ) {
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
                        {
                            showChapters = false
                            failed = true
                        }, session, lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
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
            } else if (showChapters && hasChapters) {
                PlayerChaptersOverlay(
                    chapters = video.chapters,
                    activeIndex = activeChapterIdx,
                    onSelect = { chapter ->
                        playback?.seekToContentMs(chapter.seconds * 1000L)
                        showChapters = false
                        view?.requestFocus()
                    },
                    onClose = {
                        showChapters = false
                        view?.requestFocus()
                    }
                )
            } else if (controls) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        video.title,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(end = 16.dp)
                            .testTag("player_video_title")
                    )
                    if (hasChapters) {
                        val chapterBtnInteraction = remember { MutableInteractionSource() }
                        val btnFocused by chapterBtnInteraction.collectIsFocusedAsState()
                        Text(
                            text = "Chapters (${video.chapters.size})",
                            color = if (btnFocused) Color.Black else BodhiTextWhite,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (btnFocused) BodhiCyan else BodhiCardBg.copy(alpha = 0.85f))
                                .border(
                                    width = if (btnFocused) 2.dp else 1.dp,
                                    color = if (btnFocused) BodhiCyan else Color(0xFF475569),
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .clickable(chapterBtnInteraction, indication = null) {
                                    activeChapterIdx = activeChapterIndex(
                                        video.chapters,
                                        playback?.currentContentPositionMs() ?: session.positionMs
                                    )
                                    showChapters = true
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                .testTag("player_chapters_button")
                        )
                    }
                }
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
                playback?.release()
                playback = null
                view = null
            }
        }
    }
}

@Composable
internal fun PlayerChaptersOverlay(
    chapters: List<VideoChapter>,
    activeIndex: Int,
    onSelect: (VideoChapter) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val initialIndex = remember { activeIndex.coerceAtLeast(0).coerceAtMost((chapters.size - 1).coerceAtLeast(0)) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val initialFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (chapters.isNotEmpty()) {
            listState.scrollToItem(initialIndex)
            initialFocus.requestFocus()
        }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClose
            )
            .testTag("player_chapters_overlay"),
        contentAlignment = Alignment.CenterEnd
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(420.dp)
                .background(BodhiCardBg.copy(alpha = 0.96f))
                .border(1.dp, Color(0xFF263242))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Chapters",
                    color = BodhiCyan,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${chapters.size} markers · Back to close",
                    color = BodhiTextGrey,
                    fontSize = 12.sp
                )
            }
            Spacer(Modifier.height(14.dp))
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(chapters.size) { index ->
                    val chapter = chapters[index]
                    val isActive = index == activeIndex
                    val interaction = remember { MutableInteractionSource() }
                    val isFocused by interaction.collectIsFocusedAsState()
                    val rowBg = when {
                        isFocused -> BodhiCyan
                        isActive -> BodhiCardFocused
                        else -> BodhiCardInner
                    }
                    val rowBorder = when {
                        isFocused -> BodhiCyan
                        isActive -> BodhiCyan.copy(alpha = 0.8f)
                        else -> Color.Transparent
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(rowBg)
                            .border(if (isActive || isFocused) 1.5.dp else 0.dp, rowBorder, RoundedCornerShape(6.dp))
                            .then(if (index == initialIndex) Modifier.focusRequester(initialFocus) else Modifier)
                            .clickable(interaction, indication = null) { onSelect(chapter) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("player_chapter_item_$index"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tapeTime(chapter.seconds * 1000L),
                            color = when {
                                isFocused -> Color.Black
                                isActive -> BodhiCyan
                                else -> BodhiTextGrey
                            },
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(68.dp)
                        )
                        Text(
                            text = chapter.title,
                            color = if (isFocused) Color.Black else BodhiTextWhite,
                            fontSize = 15.sp,
                            fontWeight = if (isActive || isFocused) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (isActive) {
                            Text(
                                text = "Now",
                                color = if (isFocused) Color.Black else BodhiCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
