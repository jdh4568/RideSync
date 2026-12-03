package com.example.ridemate_api_test.feature.ride.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.ridemate_api_test.R
import com.example.ridemate_api_test.feature.ride.domain.model.*
import androidx.compose.ui.tooling.preview.Preview
import com.example.ridemate_api_test.core.designsystem.theme.HomeTheme

/** Session-only status. Each device reports only its own PUT result. */
@Composable
fun RideRecordStatus(entries: List<RideRecordEntry>, onRetry: (Long) -> Unit) {
    entries.filter { it.phase != RideRecordPhase.SAVED }.forEach { entry -> key(entry.owner) {
        Surface(shape = RoundedCornerShape(10.dp), tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(when (entry.phase) {
                    RideRecordPhase.SAVING -> R.string.ride_record_saving
                    RideRecordPhase.SAVED -> R.string.ride_record_saved
                    RideRecordPhase.FAILED -> R.string.ride_record_failed
                }))
                entry.record?.let { Text(stringResource(R.string.ride_record_values,
                    it.distance.toPlainString(), it.averageSpeed.toPlainString())) }
                if (!entry.measured) Text(stringResource(R.string.ride_record_unmeasured))
                else if (entry.interrupted) Text(stringResource(R.string.ride_measurement_interrupted))
                if (entry.phase == RideRecordPhase.SAVING) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (entry.phase == RideRecordPhase.FAILED) {
                    Text(stringResource(when (entry.problem) {
                        RideProblem.INVALID_RECORD -> R.string.ride_record_invalid
                        RideProblem.FORBIDDEN -> R.string.ride_error_forbidden
                        RideProblem.NOT_FOUND -> R.string.ride_error_not_found
                        else -> R.string.ride_record_retry_notice
                    }))
                    if (entry.record != null && entry.problem !in setOf(RideProblem.INVALID_RECORD, RideProblem.FORBIDDEN, RideProblem.NOT_FOUND))
                        TextButton(onClick = { onRetry(entry.owner.destination.rideSessionId) }) { Text(stringResource(R.string.ride_record_retry)) }
                }
            }
        }
    } }
}

@Preview(name = "My ride record", showBackground = true, widthDp = 390, heightDp = 240)
@Composable
private fun RideRecordStatusPreview() {
    HomeTheme {
        Box(Modifier.padding(16.dp)) {
            RideRecordStatus(listOf(RideRecordEntry(RideOwner(1, 1, RideDestination(10, 1, RideRole.LEADER)),
                RideRecord.from(RideMetrics(distanceKm = 1.235, averageSpeedKmh = 12.345)),
                RideRecordPhase.FAILED, measured = true, interrupted = false, problem = RideProblem.NETWORK)), {})
        }
    }
}
