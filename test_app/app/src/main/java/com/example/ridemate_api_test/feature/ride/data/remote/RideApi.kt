package com.example.ridemate_api_test.feature.ride.data.remote

import com.example.ridemate_api_test.core.network.ServerEndpoint
import com.example.ridemate_api_test.core.network.UnauthorizedRequest
import com.example.ridemate_api_test.feature.ride.domain.model.*
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.math.BigDecimal
import java.time.LocalDateTime
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

interface RideApi {
    suspend fun info(token: String, rideId: Long): RideInfo
    suspend fun finish(token: String, rideId: Long)
    suspend fun saveRecord(token: String, rideId: Long, record: RideRecord)
}

class HttpRideApi(private val client: OkHttpClient, private val endpoint: ServerEndpoint) : RideApi {
    override suspend fun info(token: String, rideId: Long): RideInfo = execute(token, rideId, "", "GET") { json ->
        val name = json.get("groupName") as? String ?: error("Invalid name")
        val count = json.rideInteger("participantCount")
        require(name.isNotBlank() && count in 1..50)
        RideInfo(name, count.toInt())
    }

    override suspend fun finish(token: String, rideId: Long) {
        execute(token, rideId, "/finish", "POST") { json ->
            require(json.rideInteger("rideSessionId") == rideId && json.get("status") == "FINISHED")
            LocalDateTime.parse(json.get("endedAt") as? String ?: error("Invalid end time"))
        }
    }

    override suspend fun saveRecord(token: String, rideId: Long, record: RideRecord) {
        val body = JSONObject().put("distance", record.distance).put("averageSpeed", record.averageSpeed).toString()
        execute(token, rideId, "/record", "PUT", body) { json ->
            require(json.rideInteger("rideSessionId") == rideId)
            fun decimal(key: String): BigDecimal {
                val number = json.get(key)
                require(number is Number)
                return BigDecimal(number.toString())
            }
            require(decimal("distance").compareTo(record.distance) == 0 &&
                decimal("averageSpeed").compareTo(record.averageSpeed) == 0)
        }
    }

    private suspend fun <T> execute(token: String, rideId: Long, suffix: String, method: String,
        body: String = "", decode: (JSONObject) -> T): T {
        require(rideId > 0)
        val mutation = method != "GET"
        val request = Request.Builder().url(endpoint.url("/api/v1/rides/$rideId$suffix"))
            .header("Authorization", "Bearer $token").header("Accept", "application/json")
            .apply { if (mutation) method(method, body.toRequestBody("application/json; charset=utf-8".toMediaType())) else get() }.build()
        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!continuation.isCancelled) continuation.resumeWithException(RideFailure(RideProblem.NETWORK, mutation))
                }
                override fun onResponse(call: Call, response: Response) {
                    val result = response.use {
                        runCatching {
                            if (it.code == 401) throw UnauthorizedRequest()
                            if (it.code != 200) throw RideFailure(when (it.code) {
                                400 -> RideProblem.INVALID_RECORD
                                403 -> RideProblem.FORBIDDEN
                                404 -> RideProblem.NOT_FOUND
                                409 -> if (suffix == "/record") RideProblem.NOT_FINISHED else RideProblem.NOT_ACTIVE
                                else -> RideProblem.SERVER
                            }, mutation && it.code >= 500)
                            decode(strictRideObject(it.body?.string().orEmpty()))
                        }.recoverCatching { failure ->
                            when (failure) {
                                is UnauthorizedRequest, is RideFailure -> throw failure
                                is IOException -> throw RideFailure(RideProblem.NETWORK, mutation)
                                else -> throw RideFailure(RideProblem.INVALID_RESPONSE, mutation)
                            }
                        }
                    }
                    if (!continuation.isCancelled) result.fold(continuation::resume, continuation::resumeWithException)
                }
            })
        }
    }
}

internal fun strictRideObject(text: String): JSONObject {
    val tokener = JSONTokener(text)
    val value = tokener.nextValue() as? JSONObject ?: error("Expected object")
    require(tokener.nextClean() == '\u0000')
    return value
}
internal fun JSONObject.rideInteger(key: String): Long {
    val value = get(key)
    require(value is Int || value is Long)
    return (value as Number).toLong()
}

sealed interface RideMessage {
    data class Signal(val value: ReceivedRideSignal) : RideMessage
    data class Finished(val rideId: Long) : RideMessage
    data class Error(val code: String) : RideMessage
}

fun parseRideMessage(text: String): RideMessage? = try {
    val json = strictRideObject(text)
    when (json.get("type") as? String) {
        "RIDE_SIGNAL" -> {
            val signal = json.get("signal") as? String ?: error("Invalid signal")
            require(signal in RideSignal.entries.map { it.name } + "LEADER_CHANGE")
            val sender = json.rideInteger("senderId").also { require(it > 0) }
            RideMessage.Signal(ReceivedRideSignal(sender, signal))
        }
        "RIDE_FINISHED" -> RideMessage.Finished(json.rideInteger("rideSessionId").also { require(it > 0) })
        "ERROR" -> RideMessage.Error((json.get("code") as? String)?.takeIf { it.isNotBlank() } ?: error("Invalid error"))
        else -> null
    }
} catch (_: Exception) { null }
