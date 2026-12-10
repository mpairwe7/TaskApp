package me.mpairwelauben.taskapp.data

import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import me.mpairwelauben.taskapp.shared.ConnectionState
import me.mpairwelauben.taskapp.shared.LiveUpdate
import me.mpairwelauben.taskapp.shared.Task
import me.mpairwelauben.taskapp.shared.TaskEventsClient
import me.mpairwelauben.taskapp.shared.TaskRepository
import me.mpairwelauben.taskapp.shared.TaskTitle

/**
 * Every edit is written to Room first and marked pending, so the app works the same with or without
 * a network. [requestSync] hands the upload to WorkManager, which waits for connectivity and retries.
 */
class OfflineFirstTaskRepository(
    private val dao: TaskDao,
    private val events: TaskEventsClient,
    private val requestSync: () -> Unit,
    override val syncFailing: Flow<Boolean>,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : TaskRepository {

    override val tasks: Flow<List<Task>> = dao.observeVisible().map { rows -> rows.map(TaskEntity::toTask) }

    override val pendingCount: Flow<Int> = dao.observePendingCount()

    override fun liveConnection(): Flow<ConnectionState> = events.connect()
        .onEach { update ->
            when (update) {
                is LiveUpdate.Changed -> dao.applyRemote(update.task)
                // Reconnected: pull anything missed while the socket was down and push what queued up.
                is LiveUpdate.State -> if (update.state == ConnectionState.Online) requestSync()
            }
        }
        .filterIsInstance<LiveUpdate.State>()
        .map { it.state }

    override suspend fun add(title: TaskTitle) = save(Task(id = newId(), title = title.value, updatedAt = clock()))

    override suspend fun setDone(id: String, done: Boolean) = edit(id) { it.copy(done = done) }

    override suspend fun rename(id: String, title: TaskTitle) = edit(id) { it.copy(title = title.value) }

    override suspend fun delete(id: String) = edit(id) { it.copy(deleted = true) }

    override suspend fun restore(id: String) = edit(id) { it.copy(deleted = false) }

    override fun syncNow() = requestSync()

    /** [change] sets only the field the edit owns, on the row as it stands. */
    private suspend fun edit(id: String, change: (TaskEntity) -> TaskEntity) {
        if (dao.edit(id, clock(), change)) requestSync()
    }

    private suspend fun save(task: Task) {
        dao.upsert(task.toEntity(pending = true))
        requestSync()
    }
}
