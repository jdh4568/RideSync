package com.example.ridemate_api_test.feature.ride.presentation.follower

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridemate_api_test.R
import com.example.ridemate_api_test.core.designsystem.theme.HomeTheme
import com.example.ridemate_api_test.feature.ride.domain.model.RideRole
import com.example.ridemate_api_test.feature.ride.domain.model.RideSignal
import com.example.ridemate_api_test.feature.ride.presentation.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private object FollowerDesign {
    val Background = Color(0xFFD5E7FA)
    val Outline = Color(0xFFDEDEDE)
    val Secondary = Color(0xFF808080)
    val Badge = Color(0xFFBED6F8)
    val BadgeText = Color(0xFF2A5089)
    val On = Color(0xFF0683EA)
}

@Composable
fun FollowerRideScreen(
    state: RideUiState = RideUiState(),
    actions: RideStatusActions = RideStatusActions(),
    onToggleVoice: () -> Unit = {},
    onToggleVibration: () -> Unit = {},
) {
    val settingsEnabled = state.previewOnly || state.runtime?.let {
        it.owner?.destination?.role == RideRole.MEMBER && it.foreground && !it.finished
    } == true
    Surface(color = FollowerDesign.Background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 30.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)) {
            FollowerHeader(state)
            LatestSignal(state.follower.recentSignals.firstOrNull(), state.follower.signalHighlighted)
            RecentSignals(state.follower.recentSignals)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    SettingTile(R.drawable.follower_voice, R.string.ride_voice_guidance,
                        state.follower.voiceEnabled, settingsEnabled, onToggleVoice, Modifier.weight(1f))
                    SettingTile(R.drawable.follower_vibration, R.string.ride_vibration,
                        state.follower.vibrationEnabled, settingsEnabled, onToggleVibration, Modifier.weight(1f))
                }
                Text(stringResource(R.string.ride_feedback_demo_notice), fontSize = 11.sp, lineHeight = 15.sp,
                    color = FollowerDesign.Secondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            Metrics(state)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.previewOnly) Text(stringResource(R.string.ride_follower_preview), fontSize = 12.sp, lineHeight = 17.sp)
                // Retain live status actions without the leader-specific Preview notice.
                if (state.runtime != null) RideStatusPanel(state.copy(previewOnly = false), actions)
            }
        }
    }
}

@Composable
private fun FollowerHeader(state: RideUiState) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Asset(R.drawable.ride_bike, Modifier.size(51.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(state.groupName ?: stringResource(R.string.ride_group_unavailable),
                fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold)
            Text(state.participantCount?.let { stringResource(R.string.ride_participant_count, it) }
                ?: stringResource(R.string.ride_participants_unavailable),
                fontSize = 13.sp, lineHeight = 17.sp, color = Color(0xFF77848F))
        }
        Row(Modifier.background(FollowerDesign.Badge, RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Asset(R.drawable.follower_member, Modifier.size(24.dp))
            Text(stringResource(R.string.ride_follower), fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold, color = FollowerDesign.BadgeText)
        }
    }
}

@Composable
private fun LatestSignal(latest: FollowerSignalUi?, highlighted: Boolean) {
    Panel(color = if (latest != null && highlighted) RideSignalHighlight else Color.White) {
        Column(Modifier.fillMaxWidth().heightIn(min = 205.dp).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (latest != null) Text(signalTime(latest.receivedAt), fontSize = 15.sp,
                color = FollowerDesign.Secondary, modifier = Modifier.align(Alignment.End))
            Box(Modifier.weight(1f).heightIn(min = 100.dp), contentAlignment = Alignment.Center) {
                if (latest != null) {
                    if (latest.signal == RideSignal.ROAD_HAZARD) Asset(R.drawable.follower_warning, Modifier.size(100.dp))
                    else Box(Modifier.size(100.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.graphicsLayer(scaleX = 2f, scaleY = 2f)) { RideSignalIcon(latest.signal) }
                    }
                }
            }
            Text(stringResource(latest?.signal?.rideSignalLabel() ?: R.string.ride_signal_waiting),
                fontSize = if (latest == null) 24.sp else 30.sp, lineHeight = 36.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun RecentSignals(signals: List<FollowerSignalUi>) {
    Panel {
        Column(Modifier.fillMaxWidth().heightIn(min = 265.dp).padding(horizontal = 28.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.ride_recent_signals), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            if (signals.isEmpty()) {
                Box(Modifier.fillMaxWidth().heightIn(min = 170.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.ride_recent_signals_empty), color = FollowerDesign.Secondary,
                        textAlign = TextAlign.Center, fontSize = 15.sp)
                }
            } else signals.take(5).forEach { item ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(item.signal.rideSignalLabel()), modifier = Modifier.weight(1f),
                            fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
                        Text(signalTime(item.receivedAt), fontSize = 15.sp, color = FollowerDesign.Secondary)
                    }
                    HorizontalDivider(color = Color(0xFFCCCCCC))
                }
            }
        }
    }
}

@Composable
private fun SettingTile(@DrawableRes icon: Int, @StringRes label: Int, checked: Boolean,
    enabled: Boolean, onToggle: () -> Unit, modifier: Modifier) {
    Panel(modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = { onToggle() })) {
        Row(Modifier.fillMaxWidth().heightIn(min = 61.dp).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Asset(icon, if (icon == R.drawable.follower_vibration) Modifier.size(24.dp, 18.dp) else Modifier.size(24.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(label), fontSize = 18.sp, lineHeight = 23.sp,
                    fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                Text(stringResource(if (checked) R.string.ride_setting_on else R.string.ride_setting_off),
                    fontSize = 20.sp, lineHeight = 24.sp, color = if (checked) FollowerDesign.On else FollowerDesign.Secondary)
            }
        }
    }
}

@Composable
private fun Metrics(state: RideUiState) {
    Panel {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Metric(R.string.ride_current_speed, state.speedKmh, R.string.ride_speed_unit, Modifier.weight(1f))
            VerticalDivider(Modifier.heightIn(min = 53.dp).fillMaxHeight(), color = Color(0xFFCCCCCC))
            Metric(R.string.ride_distance, state.distanceKm, R.string.ride_distance_unit, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Metric(@StringRes label: Int, value: Double?, @StringRes unit: Int, modifier: Modifier) {
    Column(modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(label), fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
        val number = value?.let { String.format(Locale.getDefault(), "%.1f", it) }
            ?: stringResource(R.string.ride_metric_unknown)
        val unitLabel = stringResource(unit)
        Text(buildAnnotatedString {
            append(number)
            withStyle(SpanStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium)) { append(" $unitLabel") }
        }, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Panel(modifier: Modifier = Modifier, color: Color = Color.White, content: @Composable () -> Unit) {
    Surface(modifier, color = color, shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, FollowerDesign.Outline), shadowElevation = 4.dp, content = content)
}

@Composable
private fun Asset(@DrawableRes id: Int, modifier: Modifier) {
    Image(painterResource(id), contentDescription = null, modifier = modifier, contentScale = ContentScale.Fit)
}

private fun signalTime(instant: Instant): String = DateTimeFormatter.ofPattern("a hh:mm", Locale.KOREAN)
    .withZone(ZoneId.systemDefault()).format(instant)

@Preview(name = "Follower ride", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun FollowerRidePreview() {
    val signals = listOf(RideSignal.ROAD_HAZARD, RideSignal.STOP, RideSignal.SLOW,
        RideSignal.CURVE_CAUTION, RideSignal.ROAD_HAZARD)
    HomeTheme {
        FollowerRideScreen(RideUiState(groupName = "테스트 그룹1", participantCount = 5,
            speedKmh = 15.0, distanceKm = 6.3, previewOnly = true,
            follower = FollowerRideUiState(recentSignals = signals.mapIndexed { index, signal ->
                FollowerSignalUi(signal, Instant.parse("2026-11-25T00:32:00Z").minusSeconds(index * 180L))
            }, signalHighlighted = true)))
    }
}
