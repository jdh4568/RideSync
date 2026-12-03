package com.example.ridemate_api_test.feature.home.data.remote

import com.example.ridemate_api_test.core.network.ServerEndpoint
import com.example.ridemate_api_test.core.network.UnauthorizedRequest
import com.example.ridemate_api_test.feature.home.domain.model.*
import java.io.IOException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

fun interface HomeApi {
    suspend fun home(token: String): HomeData
}

class HttpHomeApi(private val client: OkHttpClient, private val endpoint: ServerEndpoint) : HomeApi {
    override suspend fun home(token: String): HomeData {
        val request = Request.Builder().url(endpoint.url("/api/v1/users/me/home"))
            .header("Authorization", "Bearer $token").header("Accept", "application/json").get().build()
        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!continuation.isCancelled) continuation.resumeWithException(HomeFailure(HomeProblem.NETWORK))
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = response.use {
                        runCatching {
                            when {
                                response.code == 401 -> throw UnauthorizedRequest()
                                response.code == 403 -> throw HomeFailure(HomeProblem.FORBIDDEN)
                                response.code in 500..599 -> throw HomeFailure(HomeProblem.SERVER)
                                response.code != 200 -> throw HomeFailure(HomeProblem.INVALID_RESPONSE)
                            }
                            val raw = try { response.body?.string().orEmpty() }
                            catch (_: IOException) { throw HomeFailure(HomeProblem.NETWORK) }
                            try { HomeResponse.decode(raw).toDomain() }
                            catch (_: Exception) { throw HomeFailure(HomeProblem.INVALID_RESPONSE) }
                        }
                    }
                    if (!continuation.isCancelled) result.fold(
                        onSuccess = { continuation.resume(it) }, onFailure = { continuation.resumeWithException(it) })
                }
            })
        }
    }
}
