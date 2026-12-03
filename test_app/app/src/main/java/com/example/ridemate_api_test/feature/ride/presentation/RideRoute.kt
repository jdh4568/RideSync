package com.example.ridemate_api_test.feature.ride.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import com.example.ridemate_api_test.core.designsystem.theme.HomeTheme
import com.example.ridemate_api_test.feature.ride.domain.model.RideDestination
import com.example.ridemate_api_test.feature.ride.domain.model.RideRole
import com.example.ridemate_api_test.feature.ride.presentation.leader.LeaderRideScreen
import com.example.ridemate_api_test.core.di.AppContainer
import com.example.ridemate_api_test.feature.ride.presentation.follower.FollowerRideScreen

@Composable
fun RideRoute(container: AppContainer, destination: RideDestination, model: RideViewModel, onBackHome: () -> Unit) {
    // Back only changes presentation; the session ID and role remain with the authenticated owner.
    BackHandler(onBack = onBackHome)
    val auth by container.authRepository.state.collectAsStateWithLifecycle()
    val userId = auth.user?.id
    val state by model.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = LocalView.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { model.refreshLocation() }
    val requestLocation = { launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
    var requested by rememberSaveable(userId, destination.rideSessionId) { mutableStateOf(false) }
    LaunchedEffect(userId, destination.rideSessionId) {
        if (!requested) {
            requested = true
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
                requestLocation()
        }
    }
    DisposableEffect(model, owner, view, userId, destination) {
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        model.setRideScreenActive(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                model.setRideScreenActive(true)
                model.refreshLocation()
            }
            if (event == Lifecycle.Event.ON_STOP) model.setRideScreenActive(false)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); view.keepScreenOn = previous; model.setRideScreenActive(false) }
    }
    val statusActions = RideStatusActions(model::retryInfo, model::retryConnection, requestLocation,
        { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
        { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())) })
    HomeTheme {
        when (destination.role) {
            RideRole.LEADER -> LeaderRideScreen(state, model::onSignalPressed, model::requestFinish,
                model::dismissFinish, model::confirmFinish, statusActions)
            RideRole.MEMBER -> FollowerRideScreen(state, statusActions,
                model::toggleFollowerVoice, model::toggleFollowerVibration)
        }
    }
}
