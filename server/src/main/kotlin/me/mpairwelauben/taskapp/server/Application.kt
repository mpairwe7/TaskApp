package me.mpairwelauben.taskapp.server

import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.put
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.Frame
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.launch
import me.mpairwelauben.taskapp.shared.InMemoryTaskStore
import me.mpairwelauben.taskapp.shared.PushRequest
import me.mpairwelauben.taskapp.shared.PushResponse
import me.mpairwelauben.taskapp.shared.ServerEvent
import me.mpairwelauben.taskapp.shared.TaskJson
import me.mpairwelauben.taskapp.shared.TaskTitle

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    embeddedServer(Netty, port = port, host = "0.0.0.0") { module() }.start(wait = true)
}

fun Application.module(store: InMemoryTaskStore = InMemoryTaskStore()) {
    install(ContentNegotiation) { json(TaskJson) }
    install(WebSockets)

    routing {
        get("/health") { call.respondText("ok") }

        get("/tasks") {
            val cursor = call.request.queryParameters["since"]?.toLongOrNull() ?: 0
            call.respond(store.changesSince(cursor))
        }

        put("/tasks/{id}") {
            val request = call.receive<PushRequest>()
            when {
                request.task.id != call.parameters["id"] ->
                    call.respondText("Task id does not match the URL", status = HttpStatusCode.BadRequest)

                TaskTitle.parse(request.task.title) == null ->
                    call.respondText("Title must be 1 to ${TaskTitle.MAX_LENGTH} characters", status = HttpStatusCode.BadRequest)

                else -> {
                    val response: PushResponse = store.push(request.task, request.baseVersion)
                    val status = if (response is PushResponse.Conflict) HttpStatusCode.Conflict else HttpStatusCode.OK
                    call.respond(status, response)
                }
            }
        }

        webSocket("/events") {
            val forwarding = launch {
                store.updates.collect { task ->
                    send(Frame.Text(TaskJson.encodeToString(ServerEvent.serializer(), ServerEvent.TaskChanged(task))))
                }
            }
            incoming.consumeEach { } // clients never send; this returns when the socket closes
            forwarding.cancel()
        }
    }
}
