package me.mpairwelauben.taskapp.shared

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json

/** What the sync engine needs from a backend. [TaskApi] talks HTTP; [InMemoryTaskStore] is the server's own state. */
interface TaskRemote {
    suspend fun changesSince(cursor: Long): ChangesResponse
    suspend fun push(task: Task, baseVersion: Long): PushResponse
}

class ApiException(val status: Int) : Exception("Server answered HTTP $status")

class TaskApi(private val client: HttpClient, private val baseUrl: String) : TaskRemote {

    override suspend fun changesSince(cursor: Long): ChangesResponse {
        val response = client.get("$baseUrl/tasks") { parameter("since", cursor) }
        if (response.status != HttpStatusCode.OK) throw ApiException(response.status.value)
        return response.body()
    }

    override suspend fun push(task: Task, baseVersion: Long): PushResponse {
        val response = client.put("$baseUrl/tasks/${task.id}") {
            contentType(ContentType.Application.Json)
            setBody(PushRequest(task, baseVersion))
        }
        return when (response.status) {
            HttpStatusCode.OK, HttpStatusCode.Conflict -> response.body()
            else -> throw ApiException(response.status.value)
        }
    }
}

/** One client for REST and the live feed. The platform picks the engine (OkHttp on Android, Darwin on iOS). */
fun createTaskHttpClient(engine: HttpClientEngine): HttpClient = HttpClient(engine) {
    install(ContentNegotiation) { json(TaskJson) }
    install(WebSockets)
}
