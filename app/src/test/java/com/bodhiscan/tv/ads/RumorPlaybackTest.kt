package com.bodhiscan.tv.ads

import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@LooperMode(LooperMode.Mode.PAUSED)
@androidx.annotation.OptIn(UnstableApi::class)
class RumorPlaybackTest {
    private fun failAds(playback: RumorPlayback) {
        RumorPlayback::class.java.getDeclaredMethod("resumeWithoutAds").apply {
            isAccessible = true
        }.invoke(playback)
    }

    @Test fun adFailureAfterBackgroundingPreservesPauseAndLatestSeek() {
        val context = RuntimeEnvironment.getApplication()
        val view = PlayerView(context)
        val playback = RumorPlayback(context, view, "asset:///test-content.mp4", null, "opaque", {}, {})
        try {
            playback.player.seekTo(42000)
            playback.player.pause() // Same action as the screen's ON_STOP observer.
            failAds(playback)
            assertFalse("Late ad errors must not start background playback", playback.player.playWhenReady)
            assertEquals(42000L, playback.player.currentPosition)
            assertNull(playback.player.currentMediaItem?.localConfiguration?.adsConfiguration)
        } finally { playback.release(view) }
    }

    @Test fun foregroundAdFailurePreservesPlaybackIntentAndReleaseIsFinal() {
        val context = RuntimeEnvironment.getApplication()
        val view = PlayerView(context)
        val playback = RumorPlayback(context, view, "asset:///test-content.mp4", null, "opaque", {}, {})
        try {
            playback.player.seekTo(12000)
            failAds(playback)
            assertTrue(playback.player.playWhenReady)
            assertEquals(12000L, playback.player.currentPosition)
        } finally { playback.release(view) }
        failAds(playback)
        assertNull(view.player)
    }

    @Test fun homeOnlyResumesAnActiveTapeAndNeverStartsAHiddenPlayer() {
        val context = RuntimeEnvironment.getApplication()
        val view = PlayerView(context)
        val playback = RumorPlayback(context, view, "asset:///tv-check.mp4", null, "test",
            {}, {}, initiallyStarted = false)
        try {
            val player = playback.player
            assertFalse(player.playWhenReady)
            playback.start()
            assertTrue(player.playWhenReady)
            assertEquals(10000L, player.seekForwardIncrement)
            assertEquals(10000L, player.seekBackIncrement)
            playback.stop()
            playback.stop()
            failAds(playback)
            assertFalse(player.playWhenReady)
            playback.start()
            assertTrue(player.playWhenReady)
            player.pause()
            playback.stop()
            playback.start()
            assertFalse(player.playWhenReady)
        } finally { playback.release(view) }
        playback.start()
        assertFalse(view.keepScreenOn)
        assertNull(view.player)
    }
}
