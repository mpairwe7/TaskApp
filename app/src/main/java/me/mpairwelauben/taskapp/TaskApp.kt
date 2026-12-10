package me.mpairwelauben.taskapp

import android.app.Application
import android.content.Context
import androidx.work.WorkManager
import io.ktor.client.engine.okhttp.OkHttp
import me.mpairwelauben.taskapp.data.OfflineFirstTaskRepository
import me.mpairwelauben.taskapp.data.TaskDatabase
import me.mpairwelauben.taskapp.shared.TaskApi
import me.mpairwelauben.taskapp.shared.TaskEventsClient
import me.mpairwelauben.taskapp.shared.TaskRepository
import me.mpairwelauben.taskapp.shared.createTaskHttpClient
import me.mpairwelauben.taskapp.sync.SyncWorker
import me.mpairwelauben.taskapp.sync.Syncer

class TaskApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Builds the object graph by hand. Small enough that a DI framework would add more than it saves. */
class AppContainer(context: Context) {
    private val dao = TaskDatabase.create(context).tasks()
    private val http = createTaskHttpClient(OkHttp.create())
    private val workManager = WorkManager.getInstance(context)

    val syncer = Syncer(dao, TaskApi(http, BuildConfig.API_BASE_URL))

    val repository: TaskRepository = OfflineFirstTaskRepository(
        dao = dao,
        events = TaskEventsClient(http, BuildConfig.API_BASE_URL.replaceFirst("http", "ws") + "/events"),
        requestSync = { SyncWorker.enqueue(workManager) },
        syncFailing = SyncWorker.failing(workManager),
    )
}
