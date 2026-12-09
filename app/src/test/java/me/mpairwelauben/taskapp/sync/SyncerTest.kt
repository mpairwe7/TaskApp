package me.mpairwelauben.taskapp.sync

import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import me.mpairwelauben.taskapp.data.FakeTaskDao
import me.mpairwelauben.taskapp.data.TaskEntity
import me.mpairwelauben.taskapp.data.toEntity
import me.mpairwelauben.taskapp.data.toTask
import me.mpairwelauben.taskapp.shared.ChangesResponse
import me.mpairwelauben.taskapp.shared.InMemoryTaskStore
import me.mpairwelauben.taskapp.shared.PushResponse
import me.mpairwelauben.taskapp.shared.Task
import me.mpairwelauben.taskapp.shared.TaskRemote
import org.junit.Test

class SyncerTest {
    private val dao = FakeTaskDao()
    private val server = InMemoryTaskStore()
    private val syncer = Syncer(dao, server)

    private fun localEdit(title: String, updatedAt: Long, version: Long = 0): TaskEntity =
        Task(id = "a", title = title, updatedAt = updatedAt, version = version).toEntity(pending = true)

    private suspend fun serverTitles() = server.changesSince(0).tasks.map { it.title }

    @Test
    fun `pushes a new local task and marks it synced`() = runTest {
        dao.upsert(localEdit("Buy airtime", updatedAt = 10))

        assertTrue(syncer.sync())

        val row = dao.byId("a")!!
        assertFalse(row.pending)
        assertEquals(1, row.version)
        assertEquals(listOf("Buy airtime"), serverTitles())
    }

    @Test
    fun `server copy wins when it holds the newer edit`() = runTest {
        server.push(Task(id = "a", title = "From web", updatedAt = 50), baseVersion = 0)
        dao.upsert(localEdit("From phone", updatedAt = 20))

        assertTrue(syncer.sync())

        assertEquals("From web", dao.byId("a")!!.title)
        assertFalse(dao.byId("a")!!.pending)
    }

    @Test
    fun `newer local edit wins and goes out on the next pass`() = runTest {
        server.push(Task(id = "a", title = "From web", updatedAt = 50), baseVersion = 0)
        dao.upsert(localEdit("From phone", updatedAt = 90))

        assertFalse(syncer.sync(), "the first pass rebases the edit and leaves it pending")
        assertTrue(syncer.sync())

        assertEquals(listOf("From phone"), serverTitles())
        assertFalse(dao.byId("a")!!.pending)
    }

    @Test
    fun `retry after a lost response neither duplicates nor loses the edit`() = runTest {
        val edit = localEdit("Buy airtime", updatedAt = 10)
        server.push(edit.toTask(), baseVersion = 0) // reached the server, but the phone never saw the reply
        dao.upsert(edit)

        assertTrue(syncer.sync())

        assertEquals(listOf("Buy airtime"), serverTitles())
        assertEquals(1, dao.byId("a")!!.version)
    }

    @Test
    fun `pulled changes never overwrite an unsent local edit`() = runTest {
        server.push(Task(id = "a", title = "From web", updatedAt = 50), baseVersion = 0)
        dao.upsert(localEdit("From phone", updatedAt = 90, version = 0))

        dao.applyRemote(server.changesSince(0).tasks.single())

        assertEquals("From phone", dao.byId("a")!!.title)
    }

    @Test
    fun `an edit made while a push is in flight stays pending`() = runTest {
        val sent = localEdit("Buy airtime", updatedAt = 10)
        dao.upsert(sent)
        dao.upsert(sent.copy(title = "Buy airtime and data", updatedAt = 11))

        dao.acknowledge(sent.toTask(), serverVersion = 1)

        val row = dao.byId("a")!!
        assertTrue(row.pending)
        assertEquals(1, row.version)
        assertEquals("Buy airtime and data", row.title)
    }

    @Test
    fun `a failed sync keeps edits pending for the next attempt`() = runTest {
        val unreachable = object : TaskRemote {
            override suspend fun changesSince(cursor: Long): ChangesResponse = throw IOException("no network")
            override suspend fun push(task: Task, baseVersion: Long): PushResponse = throw IOException("no network")
        }
        dao.upsert(localEdit("Buy airtime", updatedAt = 10))

        assertFailsWith<IOException> { Syncer(dao, unreachable).sync() }

        assertTrue(dao.byId("a")!!.pending)
    }

    @Test
    fun `pulls tasks created on another device`() = runTest {
        server.push(Task(id = "b", title = "From web", updatedAt = 5), baseVersion = 0)

        assertTrue(syncer.sync())

        assertEquals("From web", dao.byId("b")!!.title)
        assertEquals(1L, dao.cursor())
    }
}
