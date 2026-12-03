package com.example.ridemate_api_test.feature.ride.presentation.leader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.tooling.preview.Preview
import com.example.ridemate_api_test.core.designsystem.theme.HomeTheme
import com.example.ridemate_api_test.feature.ride.presentation.RideUiState
import com.example.ridemate_api_test.feature.ride.presentation.RideViewModel

/** Interactive fixture only; never used by the application route or AppContainer. */
@Preview(name = "Leader ride", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun LeaderRidePreview() {
    PreviewRide(RideUiState(groupName = "테스트 그룹1", participantCount = 5, speedKmh = 15.0, distanceKm = 6.3,
        signalControlsEnabled = true, finishEnabled = true, previewOnly = true))
}

@Composable
private fun PreviewRide(initialState: RideUiState) {
    val scope = rememberCoroutineScope()
    val model = remember { RideViewModel(testScope = scope, initialState = initialState) }
    val state by model.uiState.collectAsState()
    DisposableEffect(model) { onDispose { model.clearTransientFeedback() } }
    HomeTheme {
        LeaderRideScreen(state, model::onSignalPressed, model::requestFinish,
            model::dismissFinish, model::dismissFinish)
    }
}
