package me.mpairwelauben.taskapp.server

import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import me.mpairwelauben.taskapp.shared.Conflicts
import me.mpairwelauben.taskapp.shared.InMemoryTaskStore
import me.mpairwelauben.taskapp.shared.LiveUpdate
import me.mpairwelauben.taskapp.shared.PushRequest
import me.mpairwelauben.taskapp.shared.PushResponse
import me.mpairwelauben.taskapp.shared.Resolution
import me.mpairwelauben.taskapp.shared.Task
import me.mpairwelauben.taskapp.shared.TaskApi
import me.mpairwelauben.taskapp.shared.TaskEventsClient
import me.mpairwelauben.taskapp.shared.createTaskHttpClient

class ServerTest {
    private val task = Task(id = "t1", title = "Buy airtime", updatedAt = 1_000)

    private fun ApplicationTestBuilder.sharedClient() = createTaskHttpClient(client.engine)

    @Test
    fun `accepts a new task and lists it in changes`() = testApplication {
        application { module() }
        val api = TaskApi(sharedClient(), baseUrl = "")

        val accepted = assertIs<PushResponse.Accepted>(api.push(task, baseVersion = 0))
        val changes = api.changesSince(0)

        assertEquals(1, accepted.task.version)
        assertEquals(listOf(accepted.task), changes.tasks)
        assertEquals(1, changes.cursor)
    }

    @Test
    fun `answers a stale push with 409 and the current copy`() = testApplication {
        application { module() }
        val api = TaskApi(sharedClient(), baseUrl = "")
        api.push(task, baseVersion = 0)

        val conflict = assertIs<PushResponse.Conflict>(api.push(task.copy(title = "Old edit"), baseVersion = 0))

        assertEquals("Buy airtime", conflict.current.title)
    }

    @Test
    fun `a push retried after a lost response settles without a duplicate`() = testApplication {
        application { module() }
        val api = TaskApi(sharedClient(), baseUrl = "")
        api.push(task, baseVersion = 0)

        val retry = assertIs<PushResponse.Conflict>(api.push(task, baseVersion = 0))

        assertIs<Resolution.TakeServer>(Conflicts.resolve(task, retry.current))
        assertEquals(1, api.changesSince(0).tasks.size)
    }

    @Test
    fun `rejects a blank title and a mismatched id`() = testApplication {
        application { module() }
        val http = sharedClient()

        suspend fun statusOf(path: String, body: Task) = http.put(path) {
            contentType(ContentType.Application.Json)
            setBody(PushRequest(body, baseVersion = 0))
        }.status

        assertEquals(HttpStatusCode.BadRequest, statusOf("/tasks/t1", task.copy(title = "   ")))
        assertEquals(HttpStatusCode.BadRequest, statusOf("/tasks/other", task))
    }

    @Test
    fun `live feed delivers a change pushed by another client`() = testApplication {
        val store = InMemoryTaskStore()
        application { module(store) }
        val http = sharedClient()

        coroutineScope {
            val received = async {
                TaskEventsClient(http, "/events").connect().filterIsInstance<LiveUpdate.Changed>().first()
            }
            store.subscribers.first { it > 0 }
            TaskApi(http, baseUrl = "").push(task, baseVersion = 0)

            assertEquals("Buy airtime", received.await().task.title)
        }
    }
}
