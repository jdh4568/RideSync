package com.example.ridemate_api_test

import com.example.ridemate_api_test.core.network.*
import com.example.ridemate_api_test.core.websocket.*
import com.example.ridemate_api_test.feature.ride.data.remote.HttpRideApi
import com.example.ridemate_api_test.feature.ride.domain.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class RideTransportContractTest {
    private fun client() = OkHttpClient.Builder().retryOnConnectionFailure(false).followRedirects(false)
        .readTimeout(2, TimeUnit.SECONDS).callTimeout(3, TimeUnit.SECONDS).build()
    private fun close(client: OkHttpClient) { client.dispatcher.executorService.shutdownNow(); client.connectionPool.evictAll() }
    private fun line(input: InputStream): String {
        val bytes = mutableListOf<Byte>()
        while (true) {
            val next = input.read()
            check(next >= 0)
            if (next == 10) break
            if (next != 13) bytes += next.toByte()
        }
        return bytes.toByteArray().toString(Charsets.UTF_8)
    }
    private fun headers(input: InputStream): List<String> = buildList {
        while (true) { val next = line(input); if (next.isEmpty()) break; add(next) }
    }
    private fun exchange(status: Int, body: String, action: suspend (HttpRideApi, () -> List<String>) -> Unit) {
        ServerSocket(0).use { server ->
            val executor = Executors.newSingleThreadExecutor()
            val client = client()
            val peer = executor.submit<List<String>> {
                server.soTimeout = 3000
                server.accept().use { socket ->
                    socket.soTimeout = 3000
                    val request = headers(socket.getInputStream())
                    val bytes = body.toByteArray(Charsets.UTF_8)
                    socket.getOutputStream().apply {
                        write("HTTP/1.1 $status Response\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(bytes); flush()
                    }
                    request
                }
            }
            try { runBlocking { withTimeout(5000) {
                action(HttpRideApi(client, ServerEndpoint("http://127.0.0.1:${server.localPort}", true)), { peer.get(4, TimeUnit.SECONDS) })
            } } } finally { executor.shutdownNow(); close(client) }
        }
    }

    @Test fun getUsesExactRidePathAndBearerAndDecodesActualGroupInfo() = exchange(200,
        """{"groupName":"한강 그룹","participantCount":3}""") { api, peer ->
        assertEquals(RideInfo("한강 그룹", 3), api.info("fixture-token", 10))
        val request = peer()
        assertEquals("GET /api/v1/rides/10 HTTP/1.1", request.first())
        assertTrue(request.contains("Authorization: Bearer fixture-token"))
    }

    @Test fun invalidResponseDoesNotBecomeSampleInfo() {
        for (body in listOf("{}", "[]", """{"groupName":" ","participantCount":3}""",
            """{"groupName":"group","participantCount":"3"}""", """{"groupName":"group","participantCount":0}""",
            """{"groupName":"group","participantCount":3} trailing""")) {
            exchange(200, body) { api, _ ->
                try { api.info("fixture-token", 10); fail("Expected invalid response") }
                catch (e: RideFailure) { assertEquals(RideProblem.INVALID_RESPONSE, e.problem) }
            }
        }
    }

    @Test fun unauthorizedForbiddenMissingAndServerErrorsRemainDistinct() {
        for ((status, expected) in listOf(403 to RideProblem.FORBIDDEN, 404 to RideProblem.NOT_FOUND, 500 to RideProblem.SERVER))
            exchange(status, "{}") { api, _ ->
                try { api.info("fixture-token", 10); fail("Expected failure") }
                catch (e: RideFailure) { assertEquals(expected, e.problem) }
            }
        exchange(401, "not JSON") { api, _ ->
            try { api.info("fixture-token", 10); fail("Expected 401") } catch (_: UnauthorizedRequest) { }
        }
    }

    private fun frame(input: InputStream): Pair<Int, ByteArray> {
        val op = input.read() and 15
        val flags = input.read()
        val size = flags and 127
        require(size < 126 && flags and 128 != 0) // Small client frames are masked, as required by RFC 6455.
        val mask = ByteArray(4) { input.read().also { check(it >= 0) }.toByte() }
        val data = ByteArray(size) { index -> (input.read().also { check(it >= 0) } xor mask[index % 4].toInt()).toByte() }
        return op to data
    }

    private fun mutation(status: Int, body: String, declaredLength: Int? = null,
        action: suspend (HttpRideApi, () -> Pair<List<String>, String>) -> Unit) {
        ServerSocket(0).use { server ->
            val executor = Executors.newSingleThreadExecutor()
            val client = client()
            val peer = executor.submit<Pair<List<String>, String>> {
                server.soTimeout = 3000
                server.accept().use { socket ->
                    socket.soTimeout = 3000
                    val input = socket.getInputStream()
                    val request = headers(input)
                    val size = request.first { it.startsWith("Content-Length:", true) }.substringAfter(':').trim().toInt()
                    val raw = input.readNBytes(size).toString(Charsets.UTF_8)
                    val bytes = body.toByteArray(Charsets.UTF_8)
                    socket.getOutputStream().apply {
                        write("HTTP/1.1 $status Response\r\nContent-Type: application/json\r\nContent-Length: ${declaredLength ?: bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(bytes); flush()
                    }
                    request to raw
                }
            }
            try { runBlocking { withTimeout(5000) {
                action(HttpRideApi(client, ServerEndpoint("http://127.0.0.1:${server.localPort}", true)), { peer.get(4, TimeUnit.SECONDS) })
            } } } finally { executor.shutdownNow(); close(client) }
        }
    }

    private val finishResponse = """{"rideSessionId":10,"status":"FINISHED","endedAt":"2026-11-24T22:00:00"}"""
    private val record = RideRecord.from(RideMetrics(distanceKm = 1.235, averageSpeedKmh = 12.345))

    @Test fun finishPostUsesBearerEmptyBodyAndRequiresValidFinishedIdentityAndTime() {
        mutation(200, finishResponse) { api, peer ->
            api.finish("fixture-token", 10)
            val (request, raw) = peer()
            assertEquals("POST /api/v1/rides/10/finish HTTP/1.1", request.first())
            assertTrue(request.contains("Authorization: Bearer fixture-token"))
            assertEquals("", raw)
        }
        for (body in listOf(finishResponse.replace("10", "11"), finishResponse.replace("FINISHED", "RIDING"),
            finishResponse.replace("2026-11-24T22:00:00", "invalid"), finishResponse + " trailing"))
            mutation(200, body) { api, _ ->
                try { api.finish("fixture-token", 10); fail("Expected invalid result") }
                catch (e: RideFailure) { assertEquals(RideProblem.INVALID_RESPONSE, e.problem); assertTrue(e.uncertain) }
            }
    }

    @Test fun recordPutUsesOnlyOwnFinalDistanceAndAverageAtTwoDecimals() = mutation(200,
        """{"rideSessionId":10,"distance":1.24,"averageSpeed":12.35}""") { api, peer ->
        api.saveRecord("fixture-token", 10, record)
        val (request, raw) = peer()
        assertEquals("PUT /api/v1/rides/10/record HTTP/1.1", request.first())
        assertTrue(request.contains("Authorization: Bearer fixture-token"))
        val json = org.json.JSONObject(raw)
        assertEquals(2, json.length())
        assertEquals(1.24, json.getDouble("distance"), 0.0)
        assertEquals(12.35, json.getDouble("averageSpeed"), 0.0)
    }

    @Test fun recordSuccessRequiresMatchingIdentityNumericFieldsAndFrozenValues() {
        for (body in listOf("{}", """{"rideSessionId":11,"distance":1.24,"averageSpeed":12.35}""",
            """{"rideSessionId":10,"distance":"1.24","averageSpeed":12.35}""",
            """{"rideSessionId":10,"distance":1.25,"averageSpeed":12.35}"""))
            mutation(200, body) { api, _ ->
                try { api.saveRecord("fixture-token", 10, record); fail("Expected invalid response") }
                catch (e: RideFailure) { assertEquals(RideProblem.INVALID_RESPONSE, e.problem) }
            }
    }

    @Test fun mutationErrorsAndDisconnectedResponsesNeverBecomeSuccess() {
        for ((status, problem) in listOf(403 to RideProblem.FORBIDDEN, 404 to RideProblem.NOT_FOUND,
            409 to RideProblem.NOT_ACTIVE, 500 to RideProblem.SERVER))
            mutation(status, "{}") { api, _ ->
                try { api.finish("fixture-token", 10); fail("Expected failure") }
                catch (e: RideFailure) { assertEquals(problem, e.problem); assertEquals(status >= 500, e.uncertain) }
            }
        mutation(409, "{}") { api, _ ->
            try { api.saveRecord("fixture-token", 10, record); fail("Expected 409") }
            catch (e: RideFailure) { assertEquals(RideProblem.NOT_FINISHED, e.problem) }
        }
        mutation(401, "invalid") { api, _ ->
            try { api.finish("fixture-token", 10); fail("Expected 401") } catch (_: UnauthorizedRequest) { }
        }
        mutation(200, "{}", 99) { api, _ ->
            try { api.finish("fixture-token", 10); fail("Expected dropped response") }
            catch (e: RideFailure) { assertTrue(e.uncertain) }
        }
    }

    @Test fun realWebSocketAuthenticatesSendsSignalReceivesTextAndAutomaticallyAnswersProtocolPing() = runBlocking {
        ServerSocket(0).use { server ->
            val client = client().newBuilder().callTimeout(0, TimeUnit.SECONDS).build()
            val executor = Executors.newSingleThreadExecutor()
            val opened = CompletableDeferred<Unit>()
            val received = Channel<String>(Channel.UNLIMITED)
            val peer = executor.submit<Pair<List<String>, String>> {
                server.soTimeout = 4000
                server.accept().use { socket ->
                    socket.soTimeout = 4000
                    val input = socket.getInputStream()
                    val request = headers(input)
                    val key = request.first { it.startsWith("Sec-WebSocket-Key:", true) }.substringAfter(':').trim()
                    val accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1")
                        .digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()))
                    val out = socket.getOutputStream()
                    out.write("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n".toByteArray())
                    out.write(byteArrayOf(0x89.toByte(), 1, 7)); out.flush()
                    var signal: String? = null
                    var pong = false
                    while (signal == null || !pong) {
                        val (op, data) = frame(input)
                        when (op) {
                            1 -> signal = data.toString(Charsets.UTF_8)
                            10 -> { assertArrayEquals(byteArrayOf(7), data); pong = true }
                            else -> error("Unexpected frame $op")
                        }
                    }
                    val message = """{"type":"RIDE_SIGNAL","senderId":1,"signal":"LEFT"}""".toByteArray()
                    out.write(byteArrayOf(0x81.toByte(), message.size.toByte())); out.write(message); out.flush()
                    request to signal
                }
            }
            val link = OkHttpRideSocket(client, ServerEndpoint("http://127.0.0.1:${server.localPort}", true))
                .connect("fixture-token", 10) { event ->
                    when (event) {
                        RideSocketEvent.Open -> opened.complete(Unit)
                        is RideSocketEvent.Text -> received.trySend(event.text)
                        else -> Unit
                    }
                }
            try {
                withTimeout(5000) {
                    opened.await()
                    assertTrue(link.send("""{"type":"RIDE_SIGNAL","signal":"LEFT"}"""))
                    assertTrue(received.receive().contains("\"senderId\":1"))
                }
                val (request, signal) = peer.get(5, TimeUnit.SECONDS)
                assertEquals("GET /ws/ride/10 HTTP/1.1", request.first())
                assertTrue(request.contains("Authorization: Bearer fixture-token"))
                assertEquals("""{"type":"RIDE_SIGNAL","signal":"LEFT"}""", signal)
            } finally { link.cancel(); received.close(); executor.shutdownNow(); close(client) }
        }
    }
}
