package me.mpairwelauben.taskapp.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.test.runTest

class InMemoryTaskStoreTest {
    private val store = InMemoryTaskStore()
    private val task = Task(id = "a", title = "Buy airtime", updatedAt = 10)

    @Test
    fun acceptedWritesGetIncreasingVersions() = runTest {
        val first = assertIs<PushResponse.Accepted>(store.push(task, baseVersion = 0))
        val second = assertIs<PushResponse.Accepted>(store.push(task.copy(done = true), baseVersion = 1))
        assertEquals(1, first.task.version)
        assertEquals(2, second.task.version)
    }

    @Test
    fun staleWriteIsRejectedWithTheStoredCopy() = runTest {
        store.push(task, baseVersion = 0)
        val conflict = assertIs<PushResponse.Conflict>(store.push(task.copy(title = "Old edit"), baseVersion = 0))
        assertEquals("Buy airtime", conflict.current.title)
    }

    @Test
    fun changesSinceReturnsOnlyNewerWritesAndTheLatestCursor() = runTest {
        store.push(task, baseVersion = 0)
        store.push(task.copy(id = "b"), baseVersion = 0)
        val changes = store.changesSince(1)
        assertEquals(listOf("b"), changes.tasks.map { it.id })
        assertEquals(2, changes.cursor)
    }

    @Test
    fun cursorAheadOfTheStoreResendsEverything() = runTest {
        store.push(task, baseVersion = 0)
        assertEquals(listOf("a"), store.changesSince(cursor = 99).tasks.map { it.id })
    }
}
