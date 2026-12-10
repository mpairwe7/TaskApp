package me.mpairwelauben.taskapp.data

import io.ktor.client.engine.okhttp.OkHttp
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import me.mpairwelauben.taskapp.shared.TaskEventsClient
import me.mpairwelauben.taskapp.shared.TaskTitle
import me.mpairwelauben.taskapp.shared.createTaskHttpClient
import org.junit.Test

class OfflineFirstTaskRepositoryTest {
    private val dao = FakeTaskDao()
    private var now = 10L
    private var syncRequests = 0

    // The live feed is never collected here, so the client never opens a connection.
    private val repository = OfflineFirstTaskRepository(
        dao = dao,
        events = TaskEventsClient(createTaskHttpClient(OkHttp.create()), "ws://unused"),
        requestSync = { syncRequests++ },
        syncFailing = flowOf(false),
        clock = { now },
        newId = { "a" },
    )

    @Test
    fun `renaming saves a pending edit and asks for a sync`() = runTest {
        repository.add(TaskTitle.parse("Buy airtme")!!)
        now = 20

        repository.rename("a", TaskTitle.parse("Buy airtime")!!)

        val row = dao.byId("a")!!
        assertEquals("Buy airtime", row.title)
        assertEquals(20, row.updatedAt, "the newer edit wins any conflict")
        assertTrue(row.pending)
        assertEquals(2, syncRequests)
    }

    @Test
    fun `restoring a deleted task brings it back as a new edit`() = runTest {
        repository.add(TaskTitle.parse("Buy airtime")!!)
        repository.delete("a")
        assertTrue(repository.tasks.first().isEmpty())

        now = 30
        repository.restore("a")

        assertEquals(listOf("Buy airtime"), repository.tasks.first().map { it.title })
        assertEquals(30, dao.byId("a")!!.updatedAt)
        assertTrue(dao.byId("a")!!.pending)
    }
}
