package com.bodhiscan.tv

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.bodhiscan.tv.data.WatchHistory
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.bodhiscan.tv.ui.AppScreen
import com.bodhiscan.tv.ui.MainViewModel
import com.bodhiscan.tv.ui.screens.AuthScreen
import com.bodhiscan.tv.ui.screens.TapeSelectionScreen
import com.bodhiscan.tv.ui.screens.VideoPlayerScreen
import com.bodhiscan.tv.ui.theme.BodhiBackground
import com.bodhiscan.tv.ui.theme.BodhiScanTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        viewModelFactory { initializer { MainViewModel(history = WatchHistory(application)) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BodhiScanTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = BodhiBackground
                ) {
                    BodhiScanApp(viewModel = viewModel)
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (viewModel.uiState.value.currentScreen == AppScreen.AUTH) {
            val digit = when (keyCode) {
                in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> keyCode - KeyEvent.KEYCODE_0
                in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> keyCode - KeyEvent.KEYCODE_NUMPAD_0
                KeyEvent.KEYCODE_DEL -> { viewModel.onDeleteDigit(); return true }
                KeyEvent.KEYCODE_CLEAR -> { viewModel.onClearDigits(); return true }
                else -> return super.onKeyDown(keyCode, event)
            }
            if (event?.repeatCount == 0) viewModel.onDigitEntered('0' + digit)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

@Composable
fun BodhiScanApp(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(enabled = state.currentScreen == AppScreen.SELECTION || state.isLoading) {
        viewModel.onBackToAuth()
    }
    when (state.currentScreen) {
        AppScreen.AUTH -> {
            AuthScreen(
                state = state,
                onDigitEntered = viewModel::onDigitEntered,
                onDeleteDigit = viewModel::onDeleteDigit,
                onClearDigits = viewModel::onClearDigits,
                onLoadDemo = viewModel::loadDemoCollection
            )
        }
        AppScreen.SELECTION -> {
            TapeSelectionScreen(
                state = state,
                onVideoFocused = viewModel::onVideoFocused,
                onVideoSelected = viewModel::onVideoSelected,
                onBackToAuth = viewModel::onBackToAuth
            )
        }
        AppScreen.PLAYER -> {
            if (state.loadingPlayback) {
                BackHandler { viewModel.onPlayerDismissed() }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else state.playback?.let { session ->
                VideoPlayerScreen(
                    session = session,
                    ads = state.playbackAds,
                    adSession = state.adSession,
                    onDismiss = viewModel::onPlayerDismissed
                )
            }
        }
    }
}
