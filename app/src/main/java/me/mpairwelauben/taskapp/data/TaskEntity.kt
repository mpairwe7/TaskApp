package me.mpairwelauben.taskapp.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import me.mpairwelauben.taskapp.shared.Task

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val done: Boolean,
    val updatedAt: Long,
    val version: Long,
    val deleted: Boolean,
    /** True while this row holds an edit the server has not acknowledged yet. */
    val pending: Boolean,
)

/** Where the last pull stopped. A single row with id 0. */
@Entity(tableName = "sync_cursor")
data class SyncCursorEntity(@PrimaryKey val id: Int = 0, val cursor: Long)

fun TaskEntity.toTask() = Task(id, title, done, updatedAt, version, deleted)

fun Task.toEntity(pending: Boolean) = TaskEntity(id, title, done, updatedAt, version, deleted, pending)
