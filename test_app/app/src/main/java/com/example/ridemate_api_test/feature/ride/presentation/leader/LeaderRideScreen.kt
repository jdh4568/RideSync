package com.example.ridemate_api_test.feature.ride.presentation.leader

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridemate_api_test.R
import com.example.ridemate_api_test.core.designsystem.theme.HomeDesign
import com.example.ridemate_api_test.feature.ride.domain.model.RideSignal
import com.example.ridemate_api_test.feature.ride.presentation.RideUiState
import com.example.ridemate_api_test.feature.ride.presentation.RideStatusActions
import com.example.ridemate_api_test.feature.ride.presentation.RideStatusPanel
import java.util.Locale

private object RideDesign {
    val Background = Color(0xFFD5E7FA)
    val Panel = Color(0xFFF8FBFE)
    val Section = Color(0xFFF4F8FC)
    val Badge = Color(0xFF4782C5)
    val Secondary = Color(0xFF77848F)
    val SectionLabel = Color(0xFF4B709A)
    val Finish = Color(0xFFFA5555)
    val Feedback = Color(0xFFFFCE31)
}

@Composable
fun LeaderRideScreen(
    state: RideUiState,
    onSignal: (RideSignal) -> Unit,
    onRequestFinish: () -> Unit,
    onDismissFinish: () -> Unit,
    onConfirmFinish: () -> Unit,
    statusActions: RideStatusActions = RideStatusActions(),
) {
    Surface(color = RideDesign.Background, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 440.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp).padding(top = 24.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RideHeader(state)
                SignalRemote(state, onSignal)
                RideMetrics(state)
                FinishButton(state.finishEnabled, onRequestFinish)
                RideStatusPanel(state, statusActions)
            }
        }
    }
    if (state.finishConfirmationVisible) {
        AlertDialog(onDismissRequest = onDismissFinish,
            title = { Text(stringResource(R.string.ride_finish_question)) },
            text = { Text(stringResource(R.string.ride_finish_explanation)) },
            confirmButton = { TextButton(onClick = onConfirmFinish) { Text(stringResource(R.string.ride_finish)) } },
            dismissButton = { TextButton(onClick = onDismissFinish) { Text(stringResource(R.string.ride_continue)) } })
    }
}

@Composable
private fun RideHeader(state: RideUiState) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 11.dp).padding(bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Asset(R.drawable.ride_bike, Modifier.size(51.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(state.groupName ?: stringResource(R.string.ride_group_unavailable),
                fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold)
            Text(state.participantCount?.let { stringResource(R.string.ride_participant_count, it) }
                ?: stringResource(R.string.ride_participants_unavailable),
                fontSize = 13.sp, lineHeight = 18.sp, color = RideDesign.Secondary)
        }
        Row(Modifier.background(RideDesign.Badge, RoundedCornerShape(20.dp)).padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(25.dp), contentAlignment = Alignment.Center) {
                Asset(R.drawable.ride_crown, Modifier.size(20.dp, 16.75.dp))
            }
            Text(stringResource(R.string.ride_leader), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SignalRemote(state: RideUiState, onSignal: (RideSignal) -> Unit) {
    Column(Modifier.fillMaxWidth().background(RideDesign.Panel, RoundedCornerShape(20.dp)).padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SignalSection(R.string.ride_category_caution, RideDesign.Feedback) {
            SignalRow(RideSignal.ROAD_HAZARD, RideSignal.CURVE_CAUTION, state, onSignal)
        }
        SignalSection(R.string.ride_category_direction, Color(0xFF247AF6)) {
            SignalRow(RideSignal.LEFT, RideSignal.RIGHT, state, onSignal)
        }
        SignalSection(R.string.ride_category_formation, Color(0xFF6CB535)) {
            SignalRow(RideSignal.SINGLE_FILE, RideSignal.DOUBLE_FILE, state, onSignal)
            Spacer(Modifier.height(5.dp))
            SignalRow(RideSignal.SLOW, RideSignal.STOP, state, onSignal)
        }
    }
}

@Composable
private fun SignalSection(@StringRes title: Int, accent: Color, content: @Composable ColumnScope.() -> Unit) {
    Surface(color = RideDesign.Section, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, HomeDesign.Outline)) {
        Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.width(2.dp).height(15.dp).background(accent))
                Text(stringResource(title), color = RideDesign.SectionLabel, fontSize = 14.sp, lineHeight = 17.sp)
            }
            content()
        }
    }
}

@Composable
private fun SignalRow(first: RideSignal, second: RideSignal, state: RideUiState, onSignal: (RideSignal) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(first, second).forEach { signal ->
            SignalButton(signal, signal in state.highlightedSignals, state.signalControlsEnabled,
                { onSignal(signal) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SignalButton(signal: RideSignal, highlighted: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val description = stringResource(if (highlighted) R.string.ride_signal_feedback else R.string.ride_signal_idle)
    Surface(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(10.dp),
        color = if (highlighted) RideDesign.Feedback else Color.White,
        border = BorderStroke(if (highlighted) 2.dp else 1.dp, if (highlighted) RideDesign.SectionLabel else HomeDesign.Outline),
        shadowElevation = 1.dp,
        modifier = modifier.heightIn(min = 86.dp).semantics { stateDescription = description }) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            SignalIcon(signal)
            Text(stringResource(signal.label()), fontSize = 16.sp, lineHeight = 21.sp,
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun SignalIcon(signal: RideSignal) {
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
private fun RideMetrics(state: RideUiState) {
    Surface(color = Color.White, shape = RoundedCornerShape(10.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Metric(R.drawable.ride_speed, R.string.ride_current_speed, state.speedKmh, R.string.ride_speed_unit, Modifier.weight(1f))
            VerticalDivider(Modifier.heightIn(min = 53.dp).fillMaxHeight(), color = Color(0xFFCCCCCC))
            Metric(R.drawable.ride_road, R.string.ride_distance, state.distanceKm, R.string.ride_distance_unit, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Metric(@DrawableRes icon: Int, @StringRes label: Int, value: Double?, @StringRes unit: Int, modifier: Modifier) {
    Column(modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Asset(icon, Modifier.size(22.dp))
            Text(stringResource(label), fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
        }
        val number = value?.let { String.format(Locale.getDefault(), "%.1f", it) }
            ?: stringResource(R.string.ride_metric_unknown)
        val unitLabel = stringResource(unit)
        Text(buildAnnotatedString {
            append(number)
            withStyle(SpanStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium)) { append(" $unitLabel") }
        }, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun FinishButton(enabled: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = RideDesign.Finish,
            disabledContainerColor = RideDesign.Finish.copy(alpha = 0.4f), disabledContentColor = Color.White),
        border = BorderStroke(1.dp, Color.White), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 55.dp)) {
        Box(Modifier.size(19.dp).background(Color.White, RoundedCornerShape(2.dp)))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.ride_finish), fontSize = 20.sp, lineHeight = 25.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Asset(@DrawableRes id: Int, modifier: Modifier) {
    Image(painterResource(id), contentDescription = null, modifier = modifier, contentScale = ContentScale.Fit)
}

@StringRes
private fun RideSignal.label(): Int = when (this) {
    RideSignal.ROAD_HAZARD -> R.string.ride_signal_road_hazard
    RideSignal.CURVE_CAUTION -> R.string.ride_signal_curve
    RideSignal.LEFT -> R.string.ride_signal_left
    RideSignal.RIGHT -> R.string.ride_signal_right
    RideSignal.SINGLE_FILE -> R.string.ride_signal_single_file
    RideSignal.DOUBLE_FILE -> R.string.ride_signal_double_file
    RideSignal.SLOW -> R.string.ride_signal_slow
    RideSignal.STOP -> R.string.ride_signal_stop
}
