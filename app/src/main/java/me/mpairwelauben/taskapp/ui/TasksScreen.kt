package me.mpairwelauben.taskapp.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import me.mpairwelauben.taskapp.R
import me.mpairwelauben.taskapp.shared.ConnectionState
import me.mpairwelauben.taskapp.shared.Task
import me.mpairwelauben.taskapp.shared.TaskTitle
import me.mpairwelauben.taskapp.ui.theme.TaskAppTheme

@Composable
fun TasksRoute(viewModel: TasksViewModel = viewModel(factory = TasksViewModel.Factory)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }

    val deletedMessage = stringResource(R.string.task_deleted)
    val undoLabel = stringResource(R.string.undo)
    LaunchedEffect(state.lastDeleted) {
        val deleted = state.lastDeleted ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(deletedMessage, actionLabel = undoLabel, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(deleted) else viewModel.onDeletionShown()
    }

    TasksScreen(
        state = state,
        snackbar = snackbar,
        onAdd = viewModel::add,
        onToggle = viewModel::toggle,
        onEdit = { editingId = it.id },
        onDelete = viewModel::delete,
        onSync = viewModel::syncNow,
    )

    state.tasks.find { it.id == editingId }?.let { task ->
        EditTaskDialog(
            task = task,
            onDismiss = { editingId = null },
            onSave = { raw -> viewModel.rename(task, raw).also { saved -> if (saved) editingId = null } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(
    state: TasksUiState,
    onAdd: (String) -> Boolean,
    onToggle: (Task) -> Unit,
    onEdit: (Task) -> Unit,
    onDelete: (Task) -> Unit,
    onSync: () -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.tasks_title))
                        SyncStatus(state)
                    }
                },
                actions = {
                    IconButton(onClick = onSync) {
                        Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.sync_now))
                    }
                },
            )
        },
        bottomBar = { AddTaskBar(onAdd) },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (state.tasks.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.empty_state), textAlign = TextAlign.Center)
            }
        } else {
            LazyColumn(contentPadding = padding) {
                items(state.tasks, key = { it.id }) { task -> TaskRow(task, onToggle, onEdit, onDelete) }
            }
        }
    }
}

@Composable
private fun SyncStatus(state: TasksUiState) {
    val connection = when (val c = state.connection) {
        ConnectionState.Online -> stringResource(R.string.status_online)
        ConnectionState.Connecting -> stringResource(R.string.status_connecting)
        is ConnectionState.Offline ->
            stringResource(R.string.status_offline, (c.retryInMillis / 1_000).toInt().coerceAtLeast(1))
    }
    val pending = if (state.pendingCount > 0) {
        " · " + pluralStringResource(R.plurals.pending_changes, state.pendingCount, state.pendingCount)
    } else {
        ""
    }
    Text(
        text = connection + pending,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    if (state.syncFailing && state.pendingCount > 0) {
        Text(
            text = stringResource(R.string.sync_failing),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun TaskRow(task: Task, onToggle: (Task) -> Unit, onEdit: (Task) -> Unit, onDelete: (Task) -> Unit) {
    ListItem(
        modifier = Modifier.toggleable(value = task.done, role = Role.Checkbox, onValueChange = { onToggle(task) }),
        leadingContent = { Checkbox(checked = task.done, onCheckedChange = null) },
        headlineContent = {
            Text(task.title, textDecoration = if (task.done) TextDecoration.LineThrough else null)
        },
        trailingContent = {
            Row {
                IconButton(onClick = { onEdit(task) }) {
                    Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit_task_named, task.title))
                }
                DeleteButton(task, onDelete)
            }
        },
    )
}

@Composable
private fun DeleteButton(task: Task, onDelete: (Task) -> Unit) {
    IconButton(onClick = { onDelete(task) }) {
        Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete_task, task.title))
    }
}

@Composable
private fun EditTaskDialog(task: Task, onDismiss: () -> Unit, onSave: (String) -> Boolean) {
    var text by rememberSaveable(task.id) { mutableStateOf(task.title) }
    var invalid by rememberSaveable(task.id) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_task)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    invalid = false
                },
                label = { Text(stringResource(R.string.task_title_label)) },
                isError = invalid,
                supportingText = if (invalid) {
                    { Text(stringResource(R.string.title_rule, TaskTitle.MAX_LENGTH)) }
                } else {
                    null
                },
                singleLine = true,
            )
        },
        confirmButton = { TextButton(onClick = { invalid = !onSave(text) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun AddTaskBar(onAdd: (String) -> Boolean) {
    var text by rememberSaveable { mutableStateOf("") }
    var invalid by rememberSaveable { mutableStateOf(false) }

    fun submit() {
        if (onAdd(text)) {
            text = ""
            invalid = false
        } else {
            invalid = true
        }
    }

    Surface(tonalElevation = 3.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    invalid = false
                },
                modifier = Modifier.weight(1f),
                label = { Text(stringResource(R.string.new_task)) },
                isError = invalid,
                supportingText = if (invalid) {
                    { Text(stringResource(R.string.title_rule, TaskTitle.MAX_LENGTH)) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = ::submit) { Text(stringResource(R.string.add)) }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TasksScreenPreview() {
    TaskAppTheme {
        TasksScreen(
            state = TasksUiState(
                loading = false,
                tasks = listOf(
                    Task(id = "1", title = "Top up rider float", updatedAt = 0),
                    Task(id = "2", title = "Call the dispatcher", done = true, updatedAt = 0),
                ),
                pendingCount = 2,
                connection = ConnectionState.Offline(retryInMillis = 8_000),
            ),
            onAdd = { true },
            onToggle = {},
            onEdit = {},
            onDelete = {},
            onSync = {},
        )
    }
}
