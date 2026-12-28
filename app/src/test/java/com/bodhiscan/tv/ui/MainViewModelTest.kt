package com.bodhiscan.tv.ui

import android.os.Looper
import com.bodhiscan.tv.ads.RumorConfig
import com.bodhiscan.tv.data.WatchHistory
import com.bodhiscan.tv.data.model.AuthResponse
import com.bodhiscan.tv.data.model.ConfigResponse
import com.bodhiscan.tv.data.model.VideoItem
import com.bodhiscan.tv.data.network.StreamingApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

private class TestApi : StreamingApi {
    val login = CompletableDeferred<AuthResponse>()
    var decision = CompletableDeferred<RumorConfig?>()
    var logins = 0
    var requests = 0
    val events = mutableListOf<String>()

    override suspend fun authenticate(code: String): AuthResponse {
        logins++
        return login.await()
    }
    override suspend fun fetchConfig() = ConfigResponse()
    override suspend fun playbackAds(token: String, videoId: Int): RumorConfig? {
        requests++
        return decision.await()
    }
    override fun sendEvent(token: String, videoId: Int, event: String, positionSeconds: Long, detail: String?) {
        events.add(event)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@LooperMode(LooperMode.Mode.PAUSED)
class MainViewModelTest {
    private val api = TestApi()
    private val video = VideoItem(37, "Customer", videoUrl = "https://example.org/private")
    private val gallery = RumorConfig(true, "https://ads.example", displayPlacement = "banner")
    private val response = AuthResponse(gallery, "token", true, "Collection", videos = listOf(video))
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun login(vm: MainViewModel) {
        "012345".forEach(vm::onDigitEntered)
        idle()
    }

    @Test fun demoCancelsInFlightLoginAndRepeatedRemoteKeysCannotSignInTwice() {
        val vm = MainViewModel(api)
        login(vm)
        vm.onDeleteDigit()
        vm.onDigitEntered('6')
        assertEquals(1, api.logins)
        vm.loadDemoCollection()
        api.login.complete(response)
        idle()
        val state = vm.uiState.value
        assertEquals("", state.pin)
        assertFalse(state.isLoading)
        assertNull(state.ads)
        assertTrue(state.videos.all { it.videoUrl.startsWith("asset:///") })
        assertEquals("asset:///tv-motion.mp4", state.videos[2].videoUrl)
        vm.onVideoSelected(state.videos.first(), 0)
        vm.uiState.value.playback!!.playing(0, 60_000, 0)
        assertTrue(api.events.isEmpty())
        assertEquals(0, api.requests)
    }

    @Test fun offlineMotionCheckHasLocalResultsAndNoAccountActivity() {
        val vm = MainViewModel(api)
        vm.loadDemoCollection()
        val state = vm.uiState
        vm.onVideoSelected(state.value.videos[2], 0)
        val tape = requireNotNull(state.value.playback)
        tape.playing(0, 60_000, 0)
        tape.complete(60_000)
        vm.onPlayerDismissed()
        tape.onSummary("0 frames dropped")
        assertEquals(2 to "0 frames dropped", state.value.lastCheck)
        vm.onBackToAuth()
        tape.onSummary("old results")
        assertNull(state.value.lastCheck)
        assertEquals(0, api.requests)
        assertTrue(api.events.isEmpty())
    }

    @Test fun backAndLatePolicyCannotStartOrOverrideAnotherPlay() {
        val vm = MainViewModel(api)
        api.login.complete(response)
        login(vm)
        val state = vm.uiState
        assertEquals("", state.value.pin)
        vm.onVideoSelected(video, 0)
        vm.onVideoSelected(video, 0)
        idle()
        assertEquals(1, api.requests)
        assertTrue(state.value.loadingPlayback)
        vm.onPlayerDismissed()
        assertFalse(state.value.loadingPlayback)
        val old = api.decision
        api.decision = CompletableDeferred()
        vm.onVideoSelected(video, 30_000)
        old.complete(gallery)
        idle()
        assertTrue(state.value.loadingPlayback)
        api.decision.complete(null)
        idle()
        assertFalse(state.value.loadingPlayback)
        assertNull(state.value.playbackAds)
        assertEquals(gallery, state.value.ads)
        val tape = requireNotNull(state.value.playback)
        tape.playing(30_000, 60_000, 0)
        tape.checkpoint(32_000, 60_000)
        assertEquals(32_000L, state.value.positions[37])
        assertEquals(listOf("play"), api.events)
        vm.onPlayerDismissed()
        vm.onBackToAuth()
        tape.checkpoint(33_000, 60_000)
        assertTrue(state.value.positions.isEmpty())
        assertTrue(state.value.videos.isEmpty())
        assertTrue(state.value.collectionTitle.isEmpty())
        assertNull(state.value.ads)
        assertNull(state.value.playback)
    }

    @Test fun savedPositionsAreFilteredToTheAuthenticatedCollection() = runBlocking {
        val history = WatchHistory(RuntimeEnvironment.getApplication())
        history.save(1, 12345)
        history.save(2, 34567)
        history.save(-1, 10000)
        assertEquals(mapOf(1 to 12345L), history.load(listOf(1, -1, 3)))
        history.save(1, 0)
        assertTrue(history.load(listOf(1)).isEmpty())
    }

    @Test fun accessDenialAlwaysKeepsTheMessageEvenForAllZeroes() {
        api.login.complete(AuthResponse(message = "Expired"))
        val vm = MainViewModel(api)
        "000000".forEach(vm::onDigitEntered)
        idle()
        assertEquals(AppScreen.AUTH, vm.uiState.value.currentScreen)
        assertEquals("Expired", vm.uiState.value.statusError)
        assertEquals("", vm.uiState.value.pin)
    }

    @Test fun archiveExpiryBannerAppearsWithinFourteenDays() {
        assertEquals("Smith Family", formatCollectionTitle("Smith Family", null))
        assertEquals("Smith Family", formatCollectionTitle("Smith Family", 15))
        assertEquals("Smith Family (Archive active: 14 days remaining)", formatCollectionTitle("Smith Family", 14))
        assertEquals("Smith Family (Archive active: 3 days remaining)", formatCollectionTitle("Smith Family", 3))
        assertEquals("Digitized Memories (Archive active: 0 days remaining)", formatCollectionTitle("", 0))
    }
}
