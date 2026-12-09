package me.mpairwelauben.taskapp.shared

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.serialization.SerializationException

sealed interface ConnectionState {
    data object Connecting : ConnectionState
    data object Online : ConnectionState
    data class Offline(val retryInMillis: Long) : ConnectionState
}

sealed interface LiveUpdate {
    data class State(val state: ConnectionState) : LiveUpdate
    data class Changed(val task: Task) : LiveUpdate
}

class TaskEventsClient(
    private val client: HttpClient,
    private val url: String,
    private val delayFor: (attempt: Int) -> Long = { backoffDelayMillis(it) },
) {
    /**
     * Opens the `/events` WebSocket and keeps it open, reconnecting with backoff, until the collector stops.
     * Collect it only while a screen is visible: an idle socket still costs battery and data.
     */
    fun connect(): Flow<LiveUpdate> = channelFlow {
        var attempt = 0
        while (true) {
            send(LiveUpdate.State(ConnectionState.Connecting))
            try {
                client.webSocket(url) {
                    attempt = 0
                    this@channelFlow.send(LiveUpdate.State(ConnectionState.Online))
                    for (frame in incoming) {
                        if (frame !is Frame.Text) continue
                        val event = try {
                            TaskJson.decodeFromString(ServerEvent.serializer(), frame.readText())
                        } catch (e: SerializationException) {
                            continue // a newer server may send events this build doesn't know yet
                        }
                        when (event) {
                            is ServerEvent.TaskChanged -> this@channelFlow.send(LiveUpdate.Changed(event.task))
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Dropped or refused connection: fall through to the backoff below.
            }
            val wait = delayFor(attempt++)
            send(LiveUpdate.State(ConnectionState.Offline(wait)))
            delay(wait)
        }
    }
}
