package com.example.ridemate_api_test.core.websocket

import com.example.ridemate_api_test.core.network.ServerEndpoint
import okhttp3.*

sealed interface RideSocketEvent {
    data object Open : RideSocketEvent
    data class Text(val text: String) : RideSocketEvent
    data class Closed(val code: Int) : RideSocketEvent
    data class Failed(val httpStatus: Int? = null) : RideSocketEvent
}
interface RideSocket { fun connect(token: String, rideId: Long, onEvent: (RideSocketEvent) -> Unit): SocketConnection }

class OkHttpRideSocket(private val client: OkHttpClient, private val endpoint: ServerEndpoint) : RideSocket {
    override fun connect(token: String, rideId: Long, onEvent: (RideSocketEvent) -> Unit): SocketConnection {
        require(rideId > 0)
        val request = Request.Builder().url(endpoint.url("/ws/ride/$rideId"))
            .header("Authorization", "Bearer $token").build()
        val socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { onEvent(RideSocketEvent.Open) }
            override fun onMessage(webSocket: WebSocket, text: String) { onEvent(RideSocketEvent.Text(text)) }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                onEvent(RideSocketEvent.Failed(response?.code))
                response?.close()
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, null)
                onEvent(RideSocketEvent.Closed(code))
            }
        })
        // OkHttp answers protocol Ping with Pong. A separate ride socket never owns /ws/login.
        return object : SocketConnection {
            override fun cancel() = socket.cancel()
            override fun send(text: String): Boolean = socket.send(text)
        }
    }
}
