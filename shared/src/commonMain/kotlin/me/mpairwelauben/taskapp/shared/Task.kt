package me.mpairwelauben.taskapp.shared

import kotlin.jvm.JvmInline
import kotlinx.serialization.Serializable

/**
 * One task as both the phone and the server store it.
 *
 * [updatedAt] is the edit time on the device that made the change, used to settle conflicts.
 * [version] is assigned by the server on every accepted write; 0 means the server has never seen it.
 * Deletes are kept as tombstones ([deleted] = true) so they sync like any other edit.
 */
@Serializable
data class Task(
    val id: String,
    val title: String,
    val done: Boolean = false,
    val updatedAt: Long,
    val version: Long = 0,
    val deleted: Boolean = false,
)

/** A title that passed validation. The only way to get one is [parse]. */
@JvmInline
value class TaskTitle private constructor(val value: String) {
    companion object {
        const val MAX_LENGTH = 120
        private val whitespace = Regex("\\s+")

        fun parse(raw: String): TaskTitle? {
            val normalized = raw.trim().replace(whitespace, " ")
            return if (normalized.isEmpty() || normalized.length > MAX_LENGTH) null else TaskTitle(normalized)
        }
    }
}
