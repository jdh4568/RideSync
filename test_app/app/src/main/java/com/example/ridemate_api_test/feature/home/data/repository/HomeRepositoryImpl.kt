package com.example.ridemate_api_test.feature.home.data.repository

import com.example.ridemate_api_test.core.network.AuthenticatedSession
import com.example.ridemate_api_test.core.network.UnauthorizedRequest
import com.example.ridemate_api_test.feature.home.data.remote.HomeApi
import com.example.ridemate_api_test.feature.home.domain.model.*
import com.example.ridemate_api_test.feature.home.domain.repository.HomeRepository

class HomeRepositoryImpl(private val api: HomeApi, private val session: AuthenticatedSession) : HomeRepository {
    override suspend fun home(): HomeData = try { session.authenticated { api.home(it) } }
    catch (_: UnauthorizedRequest) { throw HomeFailure(HomeProblem.UNAUTHORIZED) }
}
