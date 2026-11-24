package com.example.ridemate_api_test.feature.ride.domain.repository

import com.example.ridemate_api_test.feature.ride.domain.model.*
import kotlinx.coroutines.flow.StateFlow

interface RideRepository {
    val state: StateFlow<RideRuntime>
    val records: StateFlow<List<RideRecordEntry>>
    val completion: StateFlow<RideOwner?>
    fun bind(owner: RideOwner?)
    fun setForeground(value: Boolean)
    fun refreshLocation()
    fun retryInfo()
    fun retryConnection()
    fun sendSignal(signal: RideSignal): Boolean
    fun finish()
    fun retryRecord(rideId: Long)
    fun consumeCompletion(owner: RideOwner)
}
