package me.mpairwelauben.taskapp.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** In-memory stand-in for Room. It inherits the real sync rules (acknowledge, applyConflict, applyRemote). */
class FakeTaskDao : TaskDao() {
    private val rows = MutableStateFlow<Map<String, TaskEntity>>(emptyMap())
    private var savedCursor: Long? = null

    override fun observeVisible(): Flow<List<TaskEntity>> = rows.map { all ->
        all.values.filter { !it.deleted }.sortedWith(compareBy<TaskEntity> { it.done }.thenByDescending { it.updatedAt })
    }

    override fun observePendingCount(): Flow<Int> = rows.map { all -> all.values.count { it.pending } }

    override suspend fun pending(): List<TaskEntity> = rows.value.values.filter { it.pending }

    override suspend fun byId(id: String): TaskEntity? = rows.value[id]

    override suspend fun upsert(task: TaskEntity) = rows.update { it + (task.id to task) }

    override suspend fun cursor(): Long? = savedCursor

    override suspend fun saveCursor(cursor: SyncCursorEntity) {
        savedCursor = cursor.cursor
    }
}
