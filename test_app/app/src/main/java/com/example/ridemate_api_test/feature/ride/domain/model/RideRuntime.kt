package com.example.ridemate_api_test.feature.ride.domain.model

import com.example.ridemate_api_test.core.location.LocationAccess
import java.time.Instant

data class RideOwner(val userId: Long, val sessionVersion: Long, val destination: RideDestination)
data class RideInfo(val groupName: String, val participantCount: Int)
enum class RideConnection { IDLE, CONNECTING, CONNECTED, RECONNECTING, DISCONNECTED, BLOCKED }
enum class RideProblem { NETWORK, FORBIDDEN, NOT_FOUND, NOT_ACTIVE, NOT_FINISHED, INVALID_RECORD, INVALID_RESPONSE, SERVER, SEND_FAILED, SERVER_MESSAGE }
class RideFailure(val problem: RideProblem, val uncertain: Boolean = false) : Exception(problem.name)
data class RideMetrics(val distanceKm: Double = 0.0, val speedKmh: Double? = null,
    val averageSpeedKmh: Double = 0.0, val measuredMillis: Long = 0, val hasFix: Boolean = false)
data class ReceivedRideSignal(val senderId: Long, val signal: String)

/** Device receipt order and clocks; these are not server event IDs or send times. */
data class RideSignalReceipt(val sequence: Long, val signal: RideSignal, val receivedAt: Instant,
    val elapsedMillis: Long)
data class RideRuntime(
    val owner: RideOwner? = null,
    val info: RideInfo? = null,
    val infoLoading: Boolean = false,
    val infoProblem: RideProblem? = null,
    val connection: RideConnection = RideConnection.IDLE,
    val socketProblem: RideProblem? = null,
    val locationAccess: LocationAccess = LocationAccess.DENIED,
    val metrics: RideMetrics = RideMetrics(),
    val foreground: Boolean = false,
    val measurementInterrupted: Boolean = false,
    val finished: Boolean = false,
    val finishBusy: Boolean = false,
    val finishUncertain: Boolean = false,
    val finishProblem: RideProblem? = null,
    val lastSignal: ReceivedRideSignal? = null,
    val recentSignals: List<RideSignalReceipt> = emptyList(),
) {
    val canSend: Boolean get() = owner?.destination?.role == RideRole.LEADER && foreground && !finished && !finishBusy && !finishUncertain &&
        connection == RideConnection.CONNECTED
    val canFinish: Boolean get() = owner?.destination?.role == RideRole.LEADER && foreground && !finished && !finishBusy &&
        finishProblem !in setOf(RideProblem.FORBIDDEN, RideProblem.NOT_FOUND, RideProblem.NOT_ACTIVE) &&
        socketProblem !in setOf(RideProblem.FORBIDDEN, RideProblem.NOT_FOUND, RideProblem.NOT_ACTIVE)
}
