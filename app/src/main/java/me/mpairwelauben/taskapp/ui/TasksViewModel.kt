package me.mpairwelauben.taskapp.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.mpairwelauben.taskapp.TaskApp
import me.mpairwelauben.taskapp.shared.ConnectionState
import me.mpairwelauben.taskapp.shared.Task
import me.mpairwelauben.taskapp.shared.TaskRepository
import me.mpairwelauben.taskapp.shared.TaskTitle

data class TasksUiState(
    /** True until the saved tasks have been read once, so a first launch doesn't flash the empty state. */
    val loading: Boolean = true,
    val tasks: List<Task> = emptyList(),
    val pendingCount: Int = 0,
    val connection: ConnectionState = ConnectionState.Connecting,
    val syncFailing: Boolean = false,
    /** The task just deleted, offered for undo once. */
    val lastDeleted: Task? = null,
)

class TasksViewModel(private val repository: TaskRepository) : ViewModel() {

    /**
     * Upstream work, including the WebSocket, stops 5 s after the screen goes away (long enough to
     * survive a rotation), so a backgrounded app holds no open connection.
     */
    private val lastDeleted = MutableStateFlow<Task?>(null)

    val state: StateFlow<TasksUiState> = combine(
        repository.tasks,
        repository.pendingCount,
        repository.liveConnection(),
        repository.syncFailing,
        lastDeleted,
    ) { tasks, pending, connection, failing, deleted ->
        TasksUiState(loading = false, tasks = tasks, pendingCount = pending, connection = connection, syncFailing = failing, lastDeleted = deleted)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TasksUiState())

    /** Returns false when [raw] is not a valid title, so the screen keeps the text and shows the rule. */
    fun add(raw: String): Boolean {
        val title = TaskTitle.parse(raw) ?: return false
        viewModelScope.launch { repository.add(title) }
        return true
    }

    fun toggle(task: Task) {
        viewModelScope.launch { repository.setDone(task.id, !task.done) }
    }

    /** Returns false when [raw] is not a valid title, so the dialog stays open and shows the rule. */
    fun rename(task: Task, raw: String): Boolean {
        val title = TaskTitle.parse(raw) ?: return false
        if (title.value != task.title) viewModelScope.launch { repository.rename(task.id, title) }
        return true
    }

    fun delete(task: Task) {
        lastDeleted.value = task
        viewModelScope.launch { repository.delete(task.id) }
    }

    fun undoDelete(task: Task) {
        lastDeleted.value = null
        viewModelScope.launch { repository.restore(task.id) }
    }

    /** The screen calls this once the undo offer has been shown or dismissed. */
    fun onDeletionShown() {
        lastDeleted.value = null
    }

    fun syncNow() = repository.syncNow()

    companion object {
        val Factory = viewModelFactory {
            initializer { TasksViewModel((this[APPLICATION_KEY] as TaskApp).container.repository) }
        }
    }
}
