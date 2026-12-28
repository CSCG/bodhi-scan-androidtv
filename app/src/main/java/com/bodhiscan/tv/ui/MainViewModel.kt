package com.bodhiscan.tv.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bodhiscan.tv.ads.RumorConfig
import com.bodhiscan.tv.data.WatchHistory
import com.bodhiscan.tv.data.model.TapeSession
import com.bodhiscan.tv.data.model.VideoChapter
import com.bodhiscan.tv.data.model.VideoItem
import com.bodhiscan.tv.data.network.BodhiScanApiService
import com.bodhiscan.tv.data.network.StreamingApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

enum class AppScreen { AUTH, SELECTION, PLAYER }

data class UiState(
    val currentScreen: AppScreen = AppScreen.AUTH,
    val announcementHeadline: String = "WELCOME TO BODHISCAN",
    val announcementMessage: String = "Stream your high-definition digitized family memories.",
    val pin: String = "",
    val isLoading: Boolean = false,
    val statusError: String? = null,
    val collectionTitle: String = "",
    val videos: List<VideoItem> = emptyList(),
    val positions: Map<Int, Long> = emptyMap(),
    val focusedIndex: Int = 0,
    val lastCheck: Pair<Int, String>? = null,
    val playback: TapeSession? = null,
    val ads: RumorConfig? = null,
    val playbackAds: RumorConfig? = null,
    val loadingPlayback: Boolean = false,
    val adSession: String = UUID.randomUUID().toString()
)

internal fun formatCollectionTitle(title: String?, expiresInDays: Int?): String {
    val base = title?.takeIf { it.isNotBlank() } ?: "Digitized Memories"
    return if (expiresInDays != null && expiresInDays <= 14) {
        "$base (Archive active: $expiresInDays days remaining)"
    } else {
        base
    }
}

class MainViewModel(
    private val apiService: StreamingApi = BodhiScanApiService(),
    private val history: WatchHistory? = null
) : ViewModel() {
    private var eventToken: String? = null
    private var loginJob: Job? = null
    private var policyJob: Job? = null
    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val config = apiService.fetchConfig()
            _uiState.update { state ->
                state.copy(
                    announcementHeadline = config.headline ?: state.announcementHeadline,
                    announcementMessage = config.message ?: config.announcement ?: state.announcementMessage
                )
            }
        }
    }

    fun onDigitEntered(digit: Char) {
        val state = _uiState.value
        if (state.currentScreen != AppScreen.AUTH || state.isLoading ||
            state.pin.length >= 6 || digit !in '0'..'9') return
        val pin = state.pin + digit
        _uiState.update { it.copy(pin = pin, statusError = null, isLoading = pin.length == 6) }
        if (pin.length == 6) submitPin(pin)
    }

    fun onDeleteDigit() = editPin { it.dropLast(1) }
    fun onClearDigits() = editPin { "" }

    private fun editPin(edit: (String) -> String) {
        _uiState.update {
            if (it.currentScreen != AppScreen.AUTH || it.isLoading) it
            else it.copy(pin = edit(it.pin), statusError = null)
        }
    }

    private fun submitPin(pin: String) {
        loginJob = viewModelScope.launch {
            val response = apiService.authenticate(pin)
            if (!isActive) return@launch
            val videos = response.videos.orEmpty()
            if (!response.success || videos.isEmpty()) {
                _uiState.update { it.copy(
                    isLoading = false, pin = "",
                    statusError = response.message ?: "No digitized memories found for this code."
                ) }
                return@launch
            }
            val positions = history?.load(videos.map { it.id }).orEmpty()
            if (!isActive) return@launch
            eventToken = response.eventToken
            _uiState.update { it.copy(
                currentScreen = AppScreen.SELECTION, isLoading = false, pin = "",
                collectionTitle = formatCollectionTitle(response.title, response.expiresInDays),
                videos = videos, positions = positions, ads = response.ads,
                adSession = UUID.randomUUID().toString()
            ) }
        }
    }

    fun loadDemoCollection() {
        if (_uiState.value.currentScreen != AppScreen.AUTH) return
        loginJob?.cancel()
        eventToken = null
        val testTape = VideoItem(
            id = -1, title = "Tape 1 · Picture and sound",
            description = "Offline playback check. Listen for a soft tick each second. Press Back after 10 seconds to test Resume.",
            videoUrl = "asset:///tv-check.mp4"
        )
        val chapterTape = testTape.copy(
            id = -2, title = "Tape 2 · Chapter navigation",
            description = "The same offline test with chapter markers. Choose a starting point with your remote.",
            chapters = listOf(VideoChapter(0, "Start"), VideoChapter(20, "Midpoint check"), VideoChapter(40, "Final section"))
        )
        val motionTape = VideoItem(
            id = -3, title = "Tape 3 · Motion check at 59.94 fps",
            description = "Watch the moving marker for one minute. Compare the drop count with Tape 1, the 30 fps check.",
            videoUrl = "asset:///tv-motion.mp4"
        )
        _uiState.update { it.copy(
            currentScreen = AppScreen.SELECTION, isLoading = false, pin = "", statusError = null,
            collectionTitle = "Demo Archive · Offline test", videos = listOf(testTape, chapterTape, motionTape)
        ) }
    }

    fun onVideoFocused(index: Int) {
        if (index in _uiState.value.videos.indices) _uiState.update { it.copy(focusedIndex = index) }
    }

    fun onVideoSelected(video: VideoItem, startMs: Long) {
        val state = _uiState.value
        if (state.currentScreen != AppScreen.SELECTION) return
        val index = state.videos.indexOf(video)
        if (index < 0) return
        val token = eventToken?.takeIf { it.isNotBlank() && video.id > 0 }
        val session = TapeSession(video, startMs,
            save = { value ->
                // A closing player may flush a checkpoint after Back. Never update a new login.
                if (video.id != 0 && _uiState.value.adSession == state.adSession &&
                    _uiState.value.positions[video.id] != value) {
                    history?.save(video.id, value)
                    _uiState.update { it.copy(positions = it.positions + (video.id to value)) }
                }
            },
            send = { event, position, detail ->
                if (token != null) apiService.sendEvent(token, video.id, event, position, detail)
            },
            onSummary = { message ->
                _uiState.update {
                    if (it.adSession == state.adSession) it.copy(lastCheck = index to message) else it
                }
            }
        )
        _uiState.update { it.copy(
            playback = session, focusedIndex = index, currentScreen = AppScreen.PLAYER,
            loadingPlayback = token != null, playbackAds = null, lastCheck = null
        ) }
        if (token != null) {
            policyJob = viewModelScope.launch {
                val decision = apiService.playbackAds(token, video.id)
                if (!isActive || _uiState.value.playback !== session) return@launch
                _uiState.update { it.copy(
                    ads = decision ?: it.ads, playbackAds = decision, loadingPlayback = false
                ) }
            }
        }
    }

    fun onPlayerDismissed() {
        if (_uiState.value.currentScreen != AppScreen.PLAYER) return
        policyJob?.cancel()
        _uiState.update { it.copy(
            playback = null, playbackAds = null, loadingPlayback = false, currentScreen = AppScreen.SELECTION
        ) }
    }

    fun onBackToAuth() {
        loginJob?.cancel()
        policyJob?.cancel()
        eventToken = null
        _uiState.update { UiState(
            announcementHeadline = it.announcementHeadline, announcementMessage = it.announcementMessage
        ) }
    }
}
