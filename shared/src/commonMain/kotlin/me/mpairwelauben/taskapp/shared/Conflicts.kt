package me.mpairwelauben.taskapp.shared

/** How the phone settles a push the server rejected because the task changed underneath it. */
sealed interface Resolution {
    /** The phone's edit wins. Send it again on top of the server's version. */
    data class KeepLocal(val rebased: Task) : Resolution

    /** The server's copy wins. Overwrite the phone's row with it. */
    data class TakeServer(val task: Task) : Resolution
}

object Conflicts {
    /**
     * Server rule: returns the stored copy that blocks a push, or null when the push applies.
     * A push applies when it was based on the version the server holds, or the server has no copy yet.
     */
    fun blockingCopy(current: Task?, baseVersion: Long): Task? = current?.takeIf { it.version != baseVersion }

    /**
     * Phone rule: the later edit wins. A tie goes to the server, so a push retried after a lost
     * response (same edit, same timestamp) settles on the copy the server already stored.
     */
    fun resolve(local: Task, server: Task): Resolution =
        if (local.updatedAt > server.updatedAt) {
            Resolution.KeepLocal(local.copy(version = server.version))
        } else {
            Resolution.TakeServer(server)
        }
}
