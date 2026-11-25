package com.example.ridemate_api_test.core.di

import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import android.content.Context
import com.example.ridemate_api_test.BuildConfig
import com.example.ridemate_api_test.app.session.LoginSession
import com.example.ridemate_api_test.core.datastore.KeystoreTokenStore
import com.example.ridemate_api_test.core.network.ServerEndpoint
import com.example.ridemate_api_test.core.websocket.OkHttpLoginSocket
import com.example.ridemate_api_test.feature.auth.data.remote.HttpAuthApi
import com.example.ridemate_api_test.feature.auth.data.repository.AuthRepositoryImpl
import com.example.ridemate_api_test.feature.auth.domain.repository.AuthRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import com.example.ridemate_api_test.feature.auth.presentation.login.LoginViewModel
import com.example.ridemate_api_test.feature.auth.presentation.signup.SignupViewModel
import com.example.ridemate_api_test.feature.auth.data.remote.HttpSignupApi
import com.example.ridemate_api_test.feature.auth.data.repository.SignupRepositoryImpl
import com.example.ridemate_api_test.feature.connection.data.repository.ConnectionRepositoryImpl
import com.example.ridemate_api_test.feature.connection.domain.repository.ConnectionRepository
import com.example.ridemate_api_test.feature.home.presentation.HomeViewModel
import com.example.ridemate_api_test.feature.ride.presentation.RideViewModel
import com.example.ridemate_api_test.core.location.AndroidRideLocationSource
import com.example.ridemate_api_test.core.websocket.OkHttpRideSocket
import com.example.ridemate_api_test.feature.ride.data.remote.HttpRideApi
import com.example.ridemate_api_test.feature.ride.data.repository.RideRepositoryImpl
import com.example.ridemate_api_test.feature.ride.domain.model.RideOwner
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import com.example.ridemate_api_test.feature.invitation.presentation.InvitationViewModel
import com.example.ridemate_api_test.feature.invitation.data.remote.HttpInvitationApi
import com.example.ridemate_api_test.feature.invitation.data.repository.InvitationRepositoryImpl
import com.example.ridemate_api_test.feature.group.presentation.GroupManagementViewModel
import com.example.ridemate_api_test.feature.group.presentation.selection.GroupSelectionViewModel
import com.example.ridemate_api_test.feature.group.presentation.members.MemberSelectionViewModel
import com.example.ridemate_api_test.feature.group.presentation.requests.GroupJoinRequestsViewModel
import com.example.ridemate_api_test.feature.group.data.remote.HttpGroupApi
import com.example.ridemate_api_test.feature.group.data.repository.GroupRepositoryImpl

class AppContainer(context: Context) {
    private val endpoint = ServerEndpoint(BuildConfig.SERVER_BASE_URL, BuildConfig.DEBUG)
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false).followRedirects(false).followSslRedirects(false).build()
    private val socketClient = client.newBuilder().callTimeout(0, TimeUnit.SECONDS)
        .pingInterval(30, TimeUnit.SECONDS).build()
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val session = LoginSession(HttpAuthApi(client, endpoint), KeystoreTokenStore(context.applicationContext),
        OkHttpLoginSocket(socketClient, endpoint), appScope)
    val authRepository: AuthRepository = AuthRepositoryImpl(session)
    private val invitationRepository = InvitationRepositoryImpl(HttpInvitationApi(client, endpoint), session,
        authRepository, session, appScope)
    val rideRepository = RideRepositoryImpl(HttpRideApi(client, endpoint), session,
        OkHttpRideSocket(socketClient, endpoint), AndroidRideLocationSource(context), appScope,
        now = android.os.SystemClock::elapsedRealtime,
        ownerIsCurrent = { owner -> session.sessionVersion == owner.sessionVersion &&
            authRepository.state.value.enteredSession && authRepository.state.value.user?.id == owner.userId },
        onFinished = { invitationRepository.clearFinishedRide(it.destination.rideSessionId) })
    init {
        appScope.launch {
            combine(authRepository.state, invitationRepository.state) { auth, invites ->
                val user = auth.user
                val ride = invites.ride
                if (auth.enteredSession && user != null && invites.userId == user.id && ride != null)
                    RideOwner(user.id, session.sessionVersion, ride) else null
            }.collect { rideRepository.bind(it) }
        }
    }
    val loginViewModelFactory = viewModelFactory { initializer { LoginViewModel(authRepository) } }
    private val homeRepository = com.example.ridemate_api_test.feature.home.data.repository.HomeRepositoryImpl(
        com.example.ridemate_api_test.feature.home.data.remote.HttpHomeApi(client, endpoint), session)
    val homeViewModelFactory = viewModelFactory { initializer { HomeViewModel(authRepository, homeRepository) } }
    val rideViewModelFactory = viewModelFactory { initializer { RideViewModel(repository = rideRepository) } }
    val invitationViewModelFactory = viewModelFactory {
        initializer { InvitationViewModel(authRepository, repository = invitationRepository) }
    }
    private val groupRepository = GroupRepositoryImpl(HttpGroupApi(client, endpoint), session)
    val groupSelectionViewModelFactory = viewModelFactory {
        initializer { GroupSelectionViewModel(groupRepository, authRepository) }
    }
    val memberSelectionViewModelFactory = viewModelFactory {
        initializer { MemberSelectionViewModel(groupRepository, authRepository) }
    }
    val groupJoinRequestsViewModelFactory = viewModelFactory {
        initializer { GroupJoinRequestsViewModel(groupRepository, authRepository) }
    }
    val groupManagementViewModelFactory = viewModelFactory {
        initializer { GroupManagementViewModel(groupRepository, authRepository) }
    }
    private val signupRepository = SignupRepositoryImpl(HttpSignupApi(client, endpoint))
    val signupViewModelFactory = viewModelFactory { initializer { SignupViewModel(signupRepository) } }
    val connectionRepository: ConnectionRepository = ConnectionRepositoryImpl()
}
