package me.mpairwelauben.taskapp.ui

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.mpairwelauben.taskapp.shared.ConnectionState
import me.mpairwelauben.taskapp.shared.Task
import me.mpairwelauben.taskapp.shared.TaskRepository
import me.mpairwelauben.taskapp.shared.TaskTitle
import org.junit.After
import org.junit.Before
import org.junit.Test

private class FakeTaskRepository : TaskRepository {
    private val store = MutableStateFlow<List<Task>>(emptyList())
    val connection = MutableStateFlow<ConnectionState>(ConnectionState.Connecting)
    override val syncFailing = MutableStateFlow(false)
    var syncRequests = 0

    override val tasks: Flow<List<Task>> = store.map { list -> list.filterNot { it.deleted } }
    override val pendingCount: Flow<Int> = store.map { it.size }
    override fun liveConnection(): Flow<ConnectionState> = connection

    override suspend fun add(title: TaskTitle) =
        store.update { it + Task(id = "${it.size}", title = title.value, updatedAt = 0) }

    override suspend fun setDone(id: String, done: Boolean) =
        store.update { list -> list.map { if (it.id == id) it.copy(done = done) else it } }

    override suspend fun rename(id: String, title: TaskTitle) =
        store.update { list -> list.map { if (it.id == id) it.copy(title = title.value) else it } }

    override suspend fun delete(id: String) =
        store.update { list -> list.map { if (it.id == id) it.copy(deleted = true) else it } }

    override suspend fun restore(id: String) =
        store.update { list -> list.map { if (it.id == id) it.copy(deleted = false) else it } }

    override fun syncNow() {
        syncRequests++
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TasksViewModelTest {
    private val repository = FakeTaskRepository()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun runWithViewModel(block: suspend (TasksViewModel) -> Unit) = runTest {
        val viewModel = TasksViewModel(repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        block(viewModel)
    }

    @Test
    fun `adds a trimmed task`() = runWithViewModel { viewModel ->
        assertTrue(viewModel.add("  Buy airtime  "))

        assertEquals(listOf("Buy airtime"), viewModel.state.value.tasks.map { it.title })
    }

    @Test
    fun `rejects a blank title and leaves the list alone`() = runWithViewModel { viewModel ->
        assertFalse(viewModel.add("   "))

        assertTrue(viewModel.state.value.tasks.isEmpty())
    }

    @Test
    fun `toggling marks the task done and deleting hides it`() = runWithViewModel { viewModel ->
        viewModel.add("Buy airtime")
        val task = viewModel.state.value.tasks.single()

        viewModel.toggle(task)
        assertTrue(viewModel.state.value.tasks.single().done)

        viewModel.delete(task)
        assertTrue(viewModel.state.value.tasks.isEmpty())
    }

    @Test
    fun `shows the live connection state`() = runWithViewModel { viewModel ->
        repository.connection.value = ConnectionState.Offline(retryInMillis = 4_000)

        assertEquals(ConnectionState.Offline(4_000), viewModel.state.value.connection)
    }

    @Test
    fun `sync button asks the repository to sync`() = runWithViewModel { viewModel ->
        viewModel.syncNow()

        assertEquals(1, repository.syncRequests)
    }

    @Test
    fun `stops loading once the saved tasks have been read`() = runTest {
        val viewModel = TasksViewModel(repository)
        assertTrue(viewModel.state.value.loading, "before anything is collected")

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }

        assertFalse(viewModel.state.value.loading)
    }

    @Test
    fun `a deleted task can be brought back with undo`() = runWithViewModel { viewModel ->
        viewModel.add("Buy airtime")
        val task = viewModel.state.value.tasks.single()

        viewModel.delete(task)
        assertEquals(task, viewModel.state.value.lastDeleted, "the screen offers undo")
        assertTrue(viewModel.state.value.tasks.isEmpty())

        viewModel.undoDelete(task)
        assertEquals(listOf("Buy airtime"), viewModel.state.value.tasks.map { it.title })
        assertEquals(null, viewModel.state.value.lastDeleted)
    }

    @Test
    fun `renaming accepts a valid title and refuses a blank one`() = runWithViewModel { viewModel ->
        viewModel.add("Buy airtme")
        val task = viewModel.state.value.tasks.single()

        assertFalse(viewModel.rename(task, "   "))
        assertTrue(viewModel.rename(task, " Buy airtime "))

        assertEquals("Buy airtime", viewModel.state.value.tasks.single().title)
    }

    @Test
    fun `shows when sync keeps failing`() = runWithViewModel { viewModel ->
        repository.syncFailing.value = true

        assertTrue(viewModel.state.value.syncFailing)
    }
}
