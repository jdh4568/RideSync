package com.example.ridemate_api_test.feature.home.data.remote

import com.example.ridemate_api_test.feature.home.domain.model.HomeData
import com.example.ridemate_api_test.feature.home.domain.model.RecentRide
import org.json.JSONObject
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

internal data class HomeResponse(
    val totalDistance: BigDecimal, val averageSpeed: BigDecimal, val totalRides: Long,
    val lastRideDate: LocalDate?, val recentRides: List<RecentRide>,
) {
    fun toDomain() = HomeData(totalDistance, averageSpeed, totalRides, lastRideDate, recentRides)

    companion object {
        fun decode(body: String): HomeResponse {
            val json = JSONObject(body)
            val rides = json.getJSONArray("recentRides")
            require(rides.length() <= 3)
            val recent = (0 until rides.length()).map { index ->
                val ride = rides.getJSONObject(index)
                RecentRide(ride.integer("rideSessionId").also { require(it > 0) },
                    ride.text("groupName").also { require(it.isNotBlank()) },
                    ride.nullableText("startedAt")?.let(LocalDateTime::parse),
                    ride.nullableDecimal("distance"), ride.nullableDecimal("averageSpeed"))
            }
            require(recent.map { it.id }.distinct().size == recent.size)
            return HomeResponse(json.decimal("totalDistance"), json.decimal("averageSpeed"),
                json.integer("totalRides").also { require(it >= 0) },
                json.nullableText("lastRideDate")?.let(LocalDate::parse), recent)
        }
    }
}

private fun JSONObject.text(key: String) = get(key) as? String ?: error("Invalid text")
private fun JSONObject.nullableText(key: String): String? {
    require(has(key))
    return if (isNull(key)) null else text(key)
}
private fun JSONObject.integer(key: String): Long {
    val value = get(key)
    require(value is Int || value is Long)
    return (value as Number).toLong()
}
private fun JSONObject.decimal(key: String): BigDecimal {
    val value = get(key)
    require(value is Number)
    return value.toString().toBigDecimal().also { require(it.signum() >= 0) }
}
private fun JSONObject.nullableDecimal(key: String): BigDecimal? {
    require(has(key))
    return if (isNull(key)) null else decimal(key)
}
