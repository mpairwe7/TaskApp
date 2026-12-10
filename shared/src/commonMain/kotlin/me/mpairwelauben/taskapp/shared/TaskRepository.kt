package me.mpairwelauben.taskapp.shared

import kotlinx.coroutines.flow.Flow

/** What the UI layer may do with tasks. Android implements it with Room and WorkManager; tests use a fake. */
interface TaskRepository {
    val tasks: Flow<List<Task>>
    val pendingCount: Flow<Int>

    /** True while uploads keep failing (several retries in a row), so the screen can say so instead of staying silent. */
    val syncFailing: Flow<Boolean>

    /** Opens the live feed for as long as it is collected and reports the connection state. */
    fun liveConnection(): Flow<ConnectionState>

    suspend fun add(title: TaskTitle)
    suspend fun setDone(id: String, done: Boolean)
    suspend fun rename(id: String, title: TaskTitle)
    suspend fun delete(id: String)

    /** Undoes [delete]. The restore is an ordinary edit, so it syncs like any other. */
    suspend fun restore(id: String)
    fun syncNow()
}
