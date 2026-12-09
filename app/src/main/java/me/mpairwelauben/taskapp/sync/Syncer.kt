package me.mpairwelauben.taskapp.sync

import me.mpairwelauben.taskapp.data.SyncCursorEntity
import me.mpairwelauben.taskapp.data.TaskDao
import me.mpairwelauben.taskapp.data.toTask
import me.mpairwelauben.taskapp.shared.PushResponse
import me.mpairwelauben.taskapp.shared.TaskRemote

class Syncer(private val dao: TaskDao, private val remote: TaskRemote) {

    /**
     * Pushes local edits, then pulls server changes. Safe to re-run after a crash or a dropped response:
     * every step either repeats harmlessly or is settled by the conflict rule.
     *
     * Returns true when nothing is left to send. Throws on network errors; the caller retries.
     */
    suspend fun sync(): Boolean {
        for (row in dao.pending()) {
            val sent = row.toTask()
            when (val response = remote.push(sent, baseVersion = sent.version)) {
                is PushResponse.Accepted -> dao.acknowledge(sent, response.task.version)
                is PushResponse.Conflict -> dao.applyConflict(sent, response.current)
            }
        }
        val changes = remote.changesSince(dao.cursor() ?: 0)
        changes.tasks.forEach { dao.applyRemote(it) }
        dao.saveCursor(SyncCursorEntity(cursor = changes.cursor))
        return dao.pending().isEmpty()
    }
}
