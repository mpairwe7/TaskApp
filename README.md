# TaskApp

An offline-first task list for Android, built for phones that are low on memory and often on slow or patchy networks.
You can add, tick and delete tasks with no connection. The app queues each change and syncs it once the phone is back online.
While the screen is open, changes made on other devices arrive live over a WebSocket.

The project has three modules:

| Module | What it is |
|---|---|
| `shared` | Kotlin Multiplatform core (JVM and iOS): the task model, the sync protocol, the conflict rules, and the REST and WebSocket clients built on Ktor |
| `app` | Android app: Jetpack Compose UI, MVVM, Room, WorkManager |
| `server` | Small Ktor server with REST and a WebSocket feed, so the sync can run end to end |

## How it works

```mermaid
flowchart LR
    UI[Compose screen] -->|actions| VM[TasksViewModel]
    VM -->|StateFlow| UI
    VM --> Repo[OfflineFirstTaskRepository]
    Repo -->|write first, pending = true| Room[(Room)]
    Repo -->|enqueue| WM[WorkManager SyncWorker]
    WM --> Syncer
    Syncer -->|PUT /tasks/id, GET /tasks?since=n| Server[Ktor server]
    Server -->|/events WebSocket| Repo
    Syncer --> Room
```

1. **Every edit goes to Room first.** The row is marked `pending`, so the list updates at once whether or not there is a network.
2. **WorkManager uploads it.** `SyncWorker` runs only when the phone has a connection. It retries with exponential backoff starting at 10 seconds, so a dead network doesn't drain the battery.
3. **Each push says which version it started from.** The server gives every accepted write the next number from one counter. If the task changed on the server in the meantime, the server answers `409` with its copy. The phone then keeps whichever edit is later (`Conflicts.resolve`). If both have the same time, the server's copy wins, which means a push retried after a lost response settles instead of creating a duplicate.
4. **Pulls use the same counter as a cursor.** `GET /tasks?since=n` returns only what changed after `n`. A server copy never overwrites a local edit that hasn't been sent yet.
5. **The live feed runs only while the screen is visible.** The ViewModel shares its state with `WhileSubscribed(5_000)`, so the WebSocket closes 5 seconds after the app goes to the background. Reconnects back off from 1 second to 60 seconds, with random jitter.

Room transactions apply the sync rules (`TaskDao.acknowledge`, `applyConflict`, `applyRemote`), so an edit made during a sync is never lost.

## Where each concept lives

| Concept | Where |
|---|---|
| Jetpack Compose and Material 3 | `app/.../ui/TasksScreen.kt` (stateless screen, preview, accessibility semantics) |
| MVVM with a unidirectional data flow | `app/.../ui/TasksViewModel.kt` (one `StateFlow<TasksUiState>`, plain action methods) |
| Clean Architecture boundaries | `shared/.../TaskRepository.kt` (domain interface), `app/.../data` (Room implementation) |
| Offline-first, retries, battery | `OfflineFirstTaskRepository`, `SyncWorker`, `Syncer` |
| REST API integration | `shared/.../TaskApi.kt` (Ktor client), `server/.../Application.kt` |
| WebSockets | `shared/.../TaskEvents.kt` (client with backoff), `/events` route on the server |
| Kotlin Multiplatform | `shared` builds for the JVM and for iOS (arm64 and simulator); CI runs its tests on both |
| Unit tests | `shared/src/commonTest`, `app/src/test`, `server/src/test` |
| APK size | R8 code shrinking and resource shrinking in release builds; no DI or networking framework beyond Ktor |

## Run it

You need JDK 17 and the Android SDK Platform 36. The app runs on Android 8.0 (API 26) and later.

```bash
./gradlew :server:run
```

The server listens on port 8080. Then install the app on an emulator:

```bash
./gradlew :app:installDebug
```

The emulator reaches your computer at `10.0.2.2`, which is the default address. To test on a physical phone, point the app at your computer's address on the same network:

```bash
./gradlew :app:installDebug -PtaskApiUrl=http://192.168.1.20:8080
```

The app only allows plain HTTP to `10.0.2.2` and `localhost`, so a physical phone also needs that address added to `app/src/main/res/xml/network_security_config.xml`, or a server behind HTTPS.

The demo server keeps tasks in memory, so restarting it clears them.

## Test it

```bash
./gradlew :shared:jvmTest :server:test :app:testDebugUnitTest
```

On macOS you can also run the shared tests on the iOS simulator:

```bash
./gradlew :shared:iosSimulatorArm64Test
```

The sync tests (`SyncerTest`) run the app's sync engine against `InMemoryTaskStore`, the same class the server uses, so phone and server are checked against one set of rules.
They cover lost responses, conflicts in both directions, edits made while a push is in flight, and failed syncs.

## Quality audit

The December 2026 audit of user flows, UX and robustness is in [docs/quality/ux-audit-2026-12.md](docs/quality/ux-audit-2026-12.md), and the reusable prompt behind it is [docs/quality/audit-prompt.md](docs/quality/audit-prompt.md). It added undo after delete, editing a task title, a warning when sync keeps failing, a loading state, and Android 16 targeting.

## Decisions

Architecture decisions are recorded in [docs/adr](docs/adr/README.md).

## License

[MIT](LICENSE)
