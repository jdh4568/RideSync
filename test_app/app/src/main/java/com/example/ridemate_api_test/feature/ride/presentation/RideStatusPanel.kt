package com.example.ridemate_api_test.feature.ride.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.ridemate_api_test.R
import com.example.ridemate_api_test.core.location.LocationAccess
import com.example.ridemate_api_test.feature.ride.domain.model.*

data class RideStatusActions(
    val retryInfo: () -> Unit = {}, val retryConnection: () -> Unit = {},
    val requestLocation: () -> Unit = {}, val locationSettings: () -> Unit = {}, val appSettings: () -> Unit = {},
)

@Composable
fun RideStatusPanel(state: RideUiState, actions: RideStatusActions = RideStatusActions()) {
    val runtime = state.runtime ?: return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (runtime.infoLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
        runtime.infoProblem?.let {
            if (runtime.connection != RideConnection.BLOCKED)
                TextButton(onClick = actions.retryInfo, enabled = !runtime.infoLoading && runtime.foreground) { Text(stringResource(R.string.ride_info_retry)) }
        }
        if (runtime.connection == RideConnection.DISCONNECTED && !runtime.finished)
            TextButton(onClick = actions.retryConnection, enabled = runtime.foreground) { Text(stringResource(R.string.ride_socket_retry)) }
        if (!runtime.finished && runtime.connection != RideConnection.BLOCKED) {
            if (runtime.locationAccess in setOf(LocationAccess.DENIED, LocationAccess.APPROXIMATE)) {
                TextButton(onClick = actions.requestLocation) { Text(stringResource(R.string.ride_location_allow)) }
                TextButton(onClick = actions.appSettings) { Text(stringResource(R.string.ride_location_app_settings)) }
            }
            if (runtime.locationAccess == LocationAccess.DISABLED)
                TextButton(onClick = actions.locationSettings) { Text(stringResource(R.string.ride_location_settings)) }
        }
        if (runtime.finishBusy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}
