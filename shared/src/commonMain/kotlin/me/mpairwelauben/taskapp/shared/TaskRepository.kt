package me.mpairwelauben.taskapp.shared

import kotlinx.coroutines.flow.Flow

/** What the UI layer may do with tasks. Android implements it with Room and WorkManager; tests use a fake. */
interface TaskRepository {
    val tasks: Flow<List<Task>>
    val pendingCount: Flow<Int>

    /** Opens the live feed for as long as it is collected and reports the connection state. */
    fun liveConnection(): Flow<ConnectionState>

    suspend fun add(title: TaskTitle)
    suspend fun setDone(id: String, done: Boolean)
    suspend fun delete(id: String)
    fun syncNow()
}
