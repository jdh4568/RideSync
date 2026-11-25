package com.example.ridemate_api_test

import com.example.ridemate_api_test.core.network.*
import com.example.ridemate_api_test.feature.home.data.remote.HttpHomeApi
import com.example.ridemate_api_test.feature.home.data.repository.HomeRepositoryImpl
import com.example.ridemate_api_test.feature.home.domain.model.*
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test

class HomeHttpTest {
    private val empty = """{"totalDistance":0,"averageSpeed":0,"totalRides":0,"lastRideDate":null,"recentRides":[]}"""
    private val content = """{"totalDistance":12.34,"averageSpeed":23.45,"totalRides":2,"lastRideDate":"2026-11-25","recentRides":[{"rideSessionId":10,"groupName":"한강","startedAt":"2026-11-25T01:00:00","distance":null,"averageSpeed":null}]}"""

    @Test fun sessionBearerGetAndNulls() = exchange(200, content) { api, headers ->
        var calls = 0
        val session = object : AuthenticatedSession {
            override suspend fun <T> authenticated(request: suspend (String) -> T): T {
                calls++
                return request("contract-token")
            }
        }
        val result = HomeRepositoryImpl(api, session).home()
        assertEquals(1, calls)
        assertEquals("12.34", result.totalDistance.toPlainString())
        assertEquals(2L, result.totalRides)
        assertEquals("2026-11-25", result.lastRideDate.toString())
        assertEquals(10L, result.recentRides.single().id)
        assertNull(result.recentRides.single().distance)
        assertNull(result.recentRides.single().averageSpeed)
        assertEquals("GET /api/v1/users/me/home HTTP/1.1", headers().first())
        assertTrue(headers().contains("Authorization: Bearer contract-token"))
    }

    @Test fun emptyAndRecordedZero() {
        exchange(200, empty) { api, _ ->
            val result = api.home("token")
            assertEquals(0L, result.totalRides)
            assertNull(result.lastRideDate)
            assertTrue(result.recentRides.isEmpty())
        }
        exchange(200, content.replace("\"distance\":null", "\"distance\":0")
            .replace("\"averageSpeed\":null", "\"averageSpeed\":0")) { api, _ ->
            assertEquals(0, api.home("token").recentRides.single().distance!!.signum())
        }
    }

    @Test fun malformedMissingAndWrongTypesAreNotEmptySuccess() {
        for (body in listOf("{", "{}", "", empty.replace("\"totalDistance\":0", "\"totalDistance\":\"0\""),
            empty.replace("\"totalRides\":0", "\"totalRides\":0.5"),
            empty.replace("\"totalDistance\":0", "\"totalDistance\":-1"),
            empty.replace("\"lastRideDate\":null,", ""),
            content.replace("2026-11-25T01:00:00", "invalid"),
            content.replace("\"distance\":null,", ""))) {
            exchange(200, body) { api, _ -> failure(HomeProblem.INVALID_RESPONSE) { api.home("token") } }
        }
    }

    @Test fun unauthorizedReachesSessionEvenWithBrokenBody() = exchange(401, "{") { api, _ ->
        var rejected = false
        val session = object : AuthenticatedSession {
            override suspend fun <T> authenticated(request: suspend (String) -> T): T = try { request("token") }
            catch (failure: UnauthorizedRequest) { rejected = true; throw failure }
        }
        failure(HomeProblem.UNAUTHORIZED) { HomeRepositoryImpl(api, session).home() }
        assertTrue(rejected)
    }

    @Test fun errorsAreSeparatedFromSuccessfulEmpty() {
        for ((code, problem) in listOf(403 to HomeProblem.FORBIDDEN, 500 to HomeProblem.SERVER,
            404 to HomeProblem.INVALID_RESPONSE, 204 to HomeProblem.INVALID_RESPONSE)) {
            exchange(code, "") { api, _ -> failure(problem) { api.home("token") } }
        }
    }

    @Test fun interruptedBodyIsNetworkFailure() = exchange(200, "{", 100) { api, _ ->
        failure(HomeProblem.NETWORK) { api.home("token") }
    }

    private suspend fun failure(expected: HomeProblem, action: suspend () -> Any) {
        try { action(); fail("Expected $expected") }
        catch (failure: HomeFailure) { assertEquals(expected, failure.problem) }
    }

    private fun exchange(status: Int, body: String, declaredLength: Int? = null,
        block: suspend (HttpHomeApi, () -> List<String>) -> Unit) {
        ServerSocket(0).use { server ->
            val executor = Executors.newSingleThreadExecutor()
            val client = OkHttpClient.Builder().retryOnConnectionFailure(false).followRedirects(false)
                .readTimeout(2, TimeUnit.SECONDS).callTimeout(3, TimeUnit.SECONDS).build()
            val peer = executor.submit<List<String>> {
                server.soTimeout = 3000
                server.accept().use { socket ->
                    socket.soTimeout = 3000
                    val reader = socket.getInputStream().bufferedReader()
                    val lines = mutableListOf<String>()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        lines += line
                    }
                    val bytes = body.toByteArray(Charsets.UTF_8)
                    socket.getOutputStream().apply {
                        write("HTTP/1.1 $status Response\r\nContent-Type: application/json\r\nContent-Length: ${declaredLength ?: bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(bytes); flush()
                    }
                    lines
                }
            }
            try {
                runBlocking { withTimeout(5000) {
                    block(HttpHomeApi(client, ServerEndpoint("http://127.0.0.1:${server.localPort}", true)),
                        { peer.get(4, TimeUnit.SECONDS) })
                } }
            } finally {
                executor.shutdownNow(); client.dispatcher.executorService.shutdownNow(); client.connectionPool.evictAll()
            }
        }
    }
}
