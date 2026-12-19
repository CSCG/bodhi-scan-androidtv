package com.bodhiscan.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.bodhiscan.tv.data.model.VideoItem
import com.bodhiscan.tv.ui.theme.*
import java.util.Locale

internal fun tapeTime(ms: Long): String {
    val seconds = ms / 1000
    return if (seconds >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    else String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
}

@Composable
internal fun TapeOptions(
    video: VideoItem,
    resumeMs: Long,
    onDismiss: () -> Unit,
    onSelect: (Long) -> Unit
) {
    val options = remember(video, resumeMs) {
        buildList {
            if (resumeMs > 0) add("Resume at " + tapeTime(resumeMs) to resumeMs)
            add("Play from beginning" to 0L)
            for (chapter in video.chapters) {
                val ms = chapter.seconds * 1000L
                add("${tapeTime(ms)}    ${chapter.title}" to ms)
            }
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.width(420.dp).background(BodhiCardBg, RoundedCornerShape(12.dp)).padding(20.dp)) {
            Text(video.title.ifBlank { "Choose a starting point" }, fontSize = 19.sp,
                color = BodhiTextWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            var initial by remember { mutableStateOf(true) }
            LazyColumn(Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(options.size) { index ->
                    val (label, position) = options[index]
                    val request = remember { FocusRequester() }
                    var focused by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                        if (index == 0 && initial) {
                            request.requestFocus()
                            initial = false
                        }
                    }
                    Text(label, color = if (focused) Color.Black else BodhiTextWhite,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp,
                        modifier = Modifier.fillMaxWidth()
                            .background(if (focused) BodhiCyan else BodhiCardInner, RoundedCornerShape(6.dp))
                            .focusRequester(request)
                            .onFocusChanged { focused = it.isFocused }
                            .clickable { onSelect(position) }
                            .padding(12.dp))
                }
            }
        }
    }
}
