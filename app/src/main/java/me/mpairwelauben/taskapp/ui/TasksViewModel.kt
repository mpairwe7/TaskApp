package me.mpairwelauben.taskapp.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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
    val tasks: List<Task> = emptyList(),
    val pendingCount: Int = 0,
    val connection: ConnectionState = ConnectionState.Connecting,
)

class TasksViewModel(private val repository: TaskRepository) : ViewModel() {

    /**
     * Upstream work, including the WebSocket, stops 5 s after the screen goes away (long enough to
     * survive a rotation), so a backgrounded app holds no open connection.
     */
    val state: StateFlow<TasksUiState> = combine(
        repository.tasks,
        repository.pendingCount,
        repository.liveConnection(),
    ) { tasks, pending, connection -> TasksUiState(tasks, pending, connection) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TasksUiState())

    /** Returns false when [raw] is not a valid title, so the screen keeps the text and shows the rule. */
    fun add(raw: String): Boolean {
        val title = TaskTitle.parse(raw) ?: return false
        viewModelScope.launch { repository.add(title) }
        return true
    }

    fun toggle(task: Task) {
        viewModelScope.launch { repository.setDone(task.id, !task.done) }
    }

    fun delete(task: Task) {
        viewModelScope.launch { repository.delete(task.id) }
    }

    fun syncNow() = repository.syncNow()

    companion object {
        val Factory = viewModelFactory {
            initializer { TasksViewModel((this[APPLICATION_KEY] as TaskApp).container.repository) }
        }
    }
}
