package com.bodhiscan.tv.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.bodhiscan.tv.data.model.VideoChapter
import com.bodhiscan.tv.data.model.VideoItem
import com.bodhiscan.tv.ui.screens.AuthScreen
import com.bodhiscan.tv.ui.screens.TapeSelectionScreen
import com.bodhiscan.tv.ui.theme.BodhiScanTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land")
@LooperMode(LooperMode.Mode.PAUSED)
class RemoteNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aRemoteCanMoveAndPressTheFocusedDigitOnce() {
        val digits = mutableListOf<Char>()
        compose.setContent {
            BodhiScanTheme { AuthScreen(UiState(), { digits.add(it) }, {}, {}, {}) }
        }
        compose.onNodeWithTag("pin_key_1").assertIsFocused().performKeyInput { pressKey(Key.DirectionRight) }
        compose.onNodeWithTag("pin_key_2").assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.runOnIdle { assertEquals(listOf('2'), digits) }
    }

    @Test fun returningToALongCollectionRestoresFocusAndChaptersUseContentTime() {
        val tapes = (1..40).map { VideoItem(id = it, title = "Tape $it",
            chapters = listOf(VideoChapter(0, "Opening"), VideoChapter(65, "Birthday"))) }
        val state = UiState(videos = tapes, focusedIndex = 34, positions = mapOf(35 to 23_000L))
        val plays = mutableListOf<Pair<Int, Long>>()
        compose.setContent {
            BodhiScanTheme {
                TapeSelectionScreen(state, {}, { video, start -> plays.add(video.id to start) }, {})
            }
        }
        compose.onNodeWithTag("tape_card_35").assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.onNodeWithText("Resume at 0:23").assertIsFocused().performKeyInput {
            repeat(3) { pressKey(Key.DirectionDown) }
        }
        compose.onNodeWithText("1:05    Birthday").assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.runOnIdle { assertEquals(listOf(35 to 65_000L), plays) }
    }
}
