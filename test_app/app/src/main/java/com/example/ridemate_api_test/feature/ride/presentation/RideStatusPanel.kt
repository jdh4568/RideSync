package com.example.ridemate_api_test.feature.ride.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridemate_api_test.R
import com.example.ridemate_api_test.core.location.LocationAccess
import com.example.ridemate_api_test.feature.ride.domain.model.*

data class RideStatusActions(
    val retryInfo: () -> Unit = {}, val retryConnection: () -> Unit = {},
    val requestLocation: () -> Unit = {}, val locationSettings: () -> Unit = {}, val appSettings: () -> Unit = {},
)

@Composable
fun RideStatusPanel(state: RideUiState, actions: RideStatusActions = RideStatusActions()) {
    val runtime = state.runtime
    if (state.previewOnly || runtime == null) {
        Text(stringResource(if (state.previewOnly) R.string.ride_preview_only else R.string.ride_stage_one_notice),
            fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp))
        if (runtime == null) return
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (runtime.infoLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
        runtime.infoProblem?.let {
            Text(stringResource(problemLabel(it)), fontSize = 13.sp)
            if (runtime.connection != RideConnection.BLOCKED)
                TextButton(onClick = actions.retryInfo, enabled = !runtime.infoLoading && runtime.foreground) { Text(stringResource(R.string.ride_info_retry)) }
        }
        Text(stringResource(if (runtime.finished) R.string.ride_finished else when (runtime.connection) {
            RideConnection.CONNECTED -> if (runtime.owner?.destination?.role == RideRole.LEADER)
                R.string.ride_socket_connected else R.string.ride_socket_member_connected
            RideConnection.CONNECTING, RideConnection.RECONNECTING -> R.string.ride_socket_connecting
            RideConnection.BLOCKED -> R.string.ride_socket_blocked
            else -> R.string.ride_socket_disconnected
        }), fontSize = 13.sp)
        runtime.socketProblem?.let { Text(stringResource(problemLabel(it)), fontSize = 13.sp) }
        if (runtime.connection == RideConnection.DISCONNECTED && !runtime.finished)
            TextButton(onClick = actions.retryConnection, enabled = runtime.foreground) { Text(stringResource(R.string.ride_socket_retry)) }
        if (!runtime.finished && runtime.connection != RideConnection.BLOCKED) {
            Text(stringResource(when (runtime.locationAccess) {
                LocationAccess.DENIED -> R.string.ride_location_denied
                LocationAccess.APPROXIMATE -> R.string.ride_location_approximate
                LocationAccess.DISABLED -> R.string.ride_location_disabled
                LocationAccess.UNAVAILABLE -> R.string.ride_location_unavailable
                LocationAccess.PRECISE -> if (runtime.metrics.speedKmh == null) R.string.ride_location_waiting else R.string.ride_location_measuring
            }), fontSize = 13.sp)
            if (runtime.locationAccess in setOf(LocationAccess.DENIED, LocationAccess.APPROXIMATE)) {
                TextButton(onClick = actions.requestLocation) { Text(stringResource(R.string.ride_location_allow)) }
                TextButton(onClick = actions.appSettings) { Text(stringResource(R.string.ride_location_app_settings)) }
            }
            if (runtime.locationAccess == LocationAccess.DISABLED)
                TextButton(onClick = actions.locationSettings) { Text(stringResource(R.string.ride_location_settings)) }
        }
        if (runtime.measurementInterrupted) Text(stringResource(R.string.ride_measurement_interrupted), fontSize = 12.sp)
        if (runtime.finishBusy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.ride_finishing), fontSize = 13.sp)
        }
        runtime.finishProblem?.let { Text(stringResource(problemLabel(it)), fontSize = 13.sp) }
        if (runtime.finishUncertain) Text(stringResource(R.string.ride_finish_uncertain), fontSize = 13.sp)
    }
}

private fun problemLabel(problem: RideProblem): Int = when (problem) {
    RideProblem.FORBIDDEN -> R.string.ride_error_forbidden
    RideProblem.NOT_FOUND -> R.string.ride_error_not_found
    RideProblem.NOT_ACTIVE -> R.string.ride_error_not_active
    RideProblem.NOT_FINISHED -> R.string.ride_error_not_finished
    RideProblem.INVALID_RECORD -> R.string.ride_record_invalid
    RideProblem.INVALID_RESPONSE -> R.string.ride_error_response
    RideProblem.SEND_FAILED -> R.string.ride_error_send
    RideProblem.SERVER_MESSAGE -> R.string.ride_error_message
    RideProblem.NETWORK -> R.string.ride_error_network
    RideProblem.SERVER -> R.string.ride_error_server
}
