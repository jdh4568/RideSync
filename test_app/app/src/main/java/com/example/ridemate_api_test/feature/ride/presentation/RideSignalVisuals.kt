package com.example.ridemate_api_test.feature.ride.presentation

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridemate_api_test.R
import com.example.ridemate_api_test.feature.ride.domain.model.RideSignal

internal val RideSignalHighlight = Color(0xFFFFCE31)

@Composable
internal fun RideSignalIcon(signal: RideSignal) {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        when (signal) {
            RideSignal.ROAD_HAZARD -> {
                Asset(R.drawable.ride_warning_shape, Modifier.size(43.dp))
                // Original sibling layers: mark starts 11.55dp below the triangle top.
                Asset(R.drawable.ride_warning_mark, Modifier.align(Alignment.TopCenter).padding(top = 14.dp).size(7.dp, 26.dp))
            }
            RideSignal.SINGLE_FILE -> Asset(R.drawable.ride_arrow, Modifier.size(29.dp))
            RideSignal.DOUBLE_FILE -> Box(Modifier.size(48.dp, 29.dp)) {
                Asset(R.drawable.ride_arrow, Modifier.size(29.dp).align(Alignment.CenterStart))
                Asset(R.drawable.ride_arrow, Modifier.size(29.dp).align(Alignment.CenterEnd))
            }
            RideSignal.CURVE_CAUTION -> Box(Modifier.size(44.dp)) {
                Asset(R.drawable.ride_curve_base, Modifier.offset(x = 2.76.dp).size(43.84.dp))
                Asset(R.drawable.ride_curve_left, Modifier.offset(x = 2.76.dp).size(40.04.dp, 43.84.dp))
                Asset(R.drawable.ride_curve_right, Modifier.offset(x = 21.43.dp, y = 1.75.dp).size(25.24.dp, 41.98.dp))
            }
            RideSignal.LEFT -> Asset(R.drawable.ride_left, Modifier.size(48.dp))
            RideSignal.RIGHT -> Asset(R.drawable.ride_right, Modifier.size(48.dp))
            RideSignal.SLOW -> {
                Asset(R.drawable.ride_slow_ring, Modifier.size(47.44.dp))
                Text(stringResource(R.string.ride_slow_limit), fontSize = 19.2.sp, fontWeight = FontWeight.Bold)
            }
            RideSignal.STOP -> {
                // Original SVG layers, centred as a single octagon (with the back layer's 1dp offset).
                Asset(R.drawable.ride_stop_back, Modifier.offset(x = 1.dp, y = 1.dp).requiredSize(43.89.dp))
                Asset(R.drawable.ride_stop_color, Modifier.requiredSize(49.37.dp))
                Asset(R.drawable.ride_stop_line, Modifier.requiredSize(51.3.dp))
            }
        }
    }
}

@Composable
private fun Asset(id: Int, modifier: Modifier) {
    Image(painterResource(id), contentDescription = null, modifier = modifier, contentScale = ContentScale.Fit)
}

@StringRes
internal fun RideSignal.rideSignalLabel(): Int = when (this) {
    RideSignal.ROAD_HAZARD -> R.string.ride_signal_road_hazard
    RideSignal.CURVE_CAUTION -> R.string.ride_signal_curve
    RideSignal.LEFT -> R.string.ride_signal_left
    RideSignal.RIGHT -> R.string.ride_signal_right
    RideSignal.SINGLE_FILE -> R.string.ride_signal_single_file
    RideSignal.DOUBLE_FILE -> R.string.ride_signal_double_file
    RideSignal.SLOW -> R.string.ride_signal_slow
    RideSignal.STOP -> R.string.ride_signal_stop
}
