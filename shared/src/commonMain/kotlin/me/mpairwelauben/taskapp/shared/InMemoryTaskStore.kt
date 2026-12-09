package me.mpairwelauben.taskapp.shared

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The sync server's state. The Ktor server wraps it in HTTP; client tests use it directly as the backend,
 * so both sides are tested against the same rules.
 *
 * Every accepted write takes the next number from one counter. That number is the task's version and
 * the cursor clients pass to [changesSince].
 */
class InMemoryTaskStore : TaskRemote {
    private val mutex = Mutex()
    private val tasks = mutableMapOf<String, Task>()
    private var lastVersion = 0L
    private val changes = MutableSharedFlow<Task>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Every accepted write, for the live feed. A client that misses some catches up with [changesSince]. */
    val updates: SharedFlow<Task> = changes.asSharedFlow()
    val subscribers: StateFlow<Int> = changes.subscriptionCount

    override suspend fun push(task: Task, baseVersion: Long): PushResponse = mutex.withLock {
        Conflicts.blockingCopy(tasks[task.id], baseVersion)?.let { return@withLock PushResponse.Conflict(it) }
        val saved = task.copy(version = ++lastVersion)
        tasks[saved.id] = saved
        changes.tryEmit(saved)
        PushResponse.Accepted(saved)
    }

    override suspend fun changesSince(cursor: Long): ChangesResponse = mutex.withLock {
        // A cursor ahead of the store means the server restarted empty, so the client gets everything again.
        val from = if (cursor > lastVersion) 0 else cursor
        ChangesResponse(tasks.values.filter { it.version > from }.sortedBy { it.version }, lastVersion)
    }
}
