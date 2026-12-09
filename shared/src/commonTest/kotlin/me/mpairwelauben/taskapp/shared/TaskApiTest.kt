package me.mpairwelauben.taskapp.shared

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest

class TaskApiTest {
    private val task = Task(id = "a", title = "Buy airtime", updatedAt = 10)
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    private fun apiAnswering(status: HttpStatusCode, body: String) = TaskApi(
        createTaskHttpClient(MockEngine { respond(body, status, jsonHeaders) }),
        baseUrl = "https://tasks.example",
    )

    @Test
    fun acceptedPushReturnsTheServerCopy() = runTest {
        val accepted: PushResponse = PushResponse.Accepted(task.copy(version = 3))
        val api = apiAnswering(HttpStatusCode.OK, TaskJson.encodeToString(PushResponse.serializer(), accepted))
        assertEquals(accepted, api.push(task, baseVersion = 0))
    }

    @Test
    fun conflictIsAResultNotAnError() = runTest {
        val conflict: PushResponse = PushResponse.Conflict(task.copy(title = "From web", version = 7))
        val api = apiAnswering(HttpStatusCode.Conflict, TaskJson.encodeToString(PushResponse.serializer(), conflict))
        assertEquals(conflict, api.push(task, baseVersion = 2))
    }

    @Test
    fun serverErrorThrows() = runTest {
        val error = assertFailsWith<ApiException> { apiAnswering(HttpStatusCode.ServiceUnavailable, "").push(task, 0) }
        assertEquals(503, error.status)
    }

    @Test
    fun changesSendTheCursor() = runTest {
        var sentCursor: String? = null
        val engine = MockEngine { request ->
            sentCursor = request.url.parameters["since"]
            respond("""{"tasks":[],"cursor":5}""", HttpStatusCode.OK, jsonHeaders)
        }
        val changes = TaskApi(createTaskHttpClient(engine), "https://tasks.example").changesSince(5)
        assertEquals("5", sentCursor)
        assertEquals(ChangesResponse(emptyList(), 5), changes)
    }
}
