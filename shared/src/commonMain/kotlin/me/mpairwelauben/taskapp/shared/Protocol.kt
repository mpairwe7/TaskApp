package me.mpairwelauben.taskapp.shared

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val TaskJson = Json { ignoreUnknownKeys = true }

/** Body of `PUT /tasks/{id}`: the edited task and the server version the edit started from. */
@Serializable
data class PushRequest(val task: Task, val baseVersion: Long)

/** The server answers a push with HTTP 200 and [Accepted], or HTTP 409 and [Conflict]. */
@Serializable
sealed interface PushResponse {
    @Serializable
    @SerialName("accepted")
    data class Accepted(val task: Task) : PushResponse

    @Serializable
    @SerialName("conflict")
    data class Conflict(val current: Task) : PushResponse
}

/** Body of `GET /tasks?since={cursor}`: every task written after the cursor, and the new cursor. */
@Serializable
data class ChangesResponse(val tasks: List<Task>, val cursor: Long)

/** Messages the server sends on the `/events` WebSocket. */
@Serializable
sealed interface ServerEvent {
    @Serializable
    @SerialName("task_changed")
    data class TaskChanged(val task: Task) : ServerEvent
}
