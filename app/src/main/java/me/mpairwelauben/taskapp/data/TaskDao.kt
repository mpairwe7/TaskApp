package me.mpairwelauben.taskapp.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import me.mpairwelauben.taskapp.shared.Conflicts
import me.mpairwelauben.taskapp.shared.Resolution
import me.mpairwelauben.taskapp.shared.Task

/**
 * The phone's copy of every task. The sync rules below run inside a transaction, so a user edit
 * landing at the same moment can never be overwritten by a server copy.
 */
@Dao
abstract class TaskDao {

    @Query("SELECT * FROM tasks WHERE deleted = 0 ORDER BY done ASC, updatedAt DESC")
    abstract fun observeVisible(): Flow<List<TaskEntity>>

    @Query("SELECT COUNT(*) FROM tasks WHERE pending = 1")
    abstract fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM tasks WHERE pending = 1")
    abstract suspend fun pending(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id")
    abstract suspend fun byId(id: String): TaskEntity?

    @Upsert
    abstract suspend fun upsert(task: TaskEntity)

    @Query("SELECT cursor FROM sync_cursor WHERE id = 0")
    abstract suspend fun cursor(): Long?

    @Upsert
    abstract suspend fun saveCursor(cursor: SyncCursorEntity)

    /**
     * Applies a user edit to the row as it stands and marks it pending, in one transaction. Two edits made at
     * once (a rename and a tick) then both land, instead of the later one writing back the field the earlier
     * one changed. Returns false when there is no such task.
     */
    @Transaction
    open suspend fun edit(id: String, updatedAt: Long, change: (TaskEntity) -> TaskEntity): Boolean {
        val current = byId(id) ?: return false
        upsert(change(current).copy(updatedAt = updatedAt, pending = true))
        return true
    }

    /** The server accepted [sent]. Clear the pending flag, unless the user edited the task again meanwhile. */
    @Transaction
    open suspend fun acknowledge(sent: Task, serverVersion: Long) {
        val local = byId(sent.id) ?: return
        val stillTheSentEdit = local.updatedAt == sent.updatedAt
        upsert(local.copy(version = serverVersion, pending = local.pending && !stillTheSentEdit))
    }

    /** The server rejected [sent] because it holds [server]. Settle it with the shared conflict rule. */
    @Transaction
    open suspend fun applyConflict(sent: Task, server: Task) {
        val local = byId(sent.id) ?: return
        if (local.updatedAt != sent.updatedAt) {
            // A newer edit arrived while the push was in flight: keep it pending, based on the server's version.
            upsert(local.copy(version = server.version))
            return
        }
        when (val resolution = Conflicts.resolve(sent, server)) {
            is Resolution.KeepLocal -> upsert(resolution.rebased.toEntity(pending = true))
            is Resolution.TakeServer -> upsert(resolution.task.toEntity(pending = false))
        }
    }

    /** A server copy arrived from a pull or the live feed. Skip it if the row has unsent edits or is as new. */
    @Transaction
    open suspend fun applyRemote(task: Task) {
        val local = byId(task.id)
        if (local != null && (local.pending || local.version >= task.version)) return
        upsert(task.toEntity(pending = false))
    }
}
