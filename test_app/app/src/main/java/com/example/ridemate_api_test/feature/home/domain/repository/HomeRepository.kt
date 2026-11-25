package com.example.ridemate_api_test.feature.home.domain.repository

import com.example.ridemate_api_test.feature.home.domain.model.HomeData

fun interface HomeRepository {
    suspend fun home(): HomeData
}
