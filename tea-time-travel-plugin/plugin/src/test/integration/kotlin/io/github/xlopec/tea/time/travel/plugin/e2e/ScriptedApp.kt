package io.github.xlopec.tea.time.travel.plugin.e2e

import io.github.xlopec.tea.time.travel.plugin.model.SnapshotId
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlin.uuid.Uuid
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject

// Plays a debuggable app inside the test: it sends packets made from the protocol fixtures, the wire format apps
// speak, and keeps the requests the plugin sends. What the app does in between is up to the test
internal class ScriptedApp private constructor(
    private val client: HttpClient,
    private val session: DefaultClientWebSocketSession,
    private val componentId: ComponentId,
) {

    private val requests = Channel<JsonObject>(Channel.UNLIMITED)

    init {
        session.launch {
            for (frame in session.incoming) {
                if (frame is Frame.Text) {
                    requests.send(Json.parseToJsonElement(frame.readText()).jsonObject.getValue("message").jsonObject)
                }
            }
        }
    }

    suspend fun attach(
        state: JsonElement,
    ): SnapshotId = newSnapshotId().also { id ->
        send("attached.json", "id" to id.json, "state" to state, "commands" to EmptyCommands)
    }

    suspend fun snapshot(
        message: JsonElement,
        oldState: JsonElement,
        newState: JsonElement,
    ): SnapshotId = newSnapshotId().also { id ->
        send("snapshot.json", "id" to id.json, "message" to message, "oldState" to oldState, "newState" to newState, "commands" to EmptyCommands)
    }

    // the history an app tells a plugin it connects to again
    suspend fun sync(
        snapshots: List<SyncedSnapshot>,
        previewing: SnapshotId? = null,
    ) = send(
        "synced.json",
        "snapshots" to JsonArray(snapshots.map(SyncedSnapshot::json)),
        "previewing" to (previewing?.json ?: JsonNull),
    )

    suspend fun cursorMoved(
        id: SnapshotId,
    ) = send("cursor-moved.json", "id" to id.json)

    suspend fun resumed(
        head: SnapshotId,
    ) = send("resumed.json", "id" to head.json)

    suspend fun restarted(
        id: SnapshotId,
    ) = send("restarted.json", "id" to id.json)

    suspend fun snapshotNotFound(
        id: SnapshotId,
    ) = send("snapshot-not-found.json", "id" to id.json)

    // the message of the next request the plugin sends
    suspend fun awaitRequest(): JsonObject = requests.receive()

    suspend fun close() {
        session.close()
        client.close()
    }

    private suspend fun send(
        fixture: String,
        vararg payload: Pair<String, JsonElement>,
    ) {
        val packet = fixture(fixture)

        session.send(
            Frame.Text(
                JsonObject(
                    packet + mapOf(
                        "componentId" to JsonPrimitive(componentId.value),
                        "payload" to JsonObject(packet.getValue("payload").jsonObject + payload),
                    ),
                ).toString(),
            ),
        )
    }

    companion object {
        suspend fun connect(
            port: Int,
            componentId: ComponentId,
        ): ScriptedApp {
            val client = HttpClient(CIO) { install(WebSockets) }

            return ScriptedApp(client, client.webSocketSession(host = "localhost", port = port, path = "/"), componentId)
        }
    }
}

internal data class SyncedSnapshot(
    val id: SnapshotId,
    val message: JsonElement?,
    val state: JsonElement,
) {
    val json: JsonObject
        get() = buildJsonObject {
            put("id", id.json)
            message?.let { message -> put("message", message) }
            put("state", state)
            put("commands", EmptyCommands)
        }
}

// the message of a request the plugin sends, in the format apps read
internal fun request(
    fixture: String,
    id: SnapshotId? = null,
): JsonObject {
    val message = fixture(fixture).getValue("message").jsonObject

    return if (id == null) message else JsonObject(message + ("id" to id.json))
}

private val EmptyCommands = JsonArray(listOf())

private val SnapshotId.json: JsonPrimitive
    get() = JsonPrimitive(value.toString())

private fun newSnapshotId() = SnapshotId(Uuid.random())

private fun fixture(
    name: String,
): JsonObject = Json.parseToJsonElement(
    requireNotNull(ScriptedApp::class.java.getResource("/protocol/$name")) { "no fixture $name" }.readText(),
).jsonObject
