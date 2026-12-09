package io.github.xlopec.tea.time.travel.plugin.feature.server

import io.github.xlopec.tea.time.travel.protocol.ClientMessage
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import io.github.xlopec.tea.time.travel.protocol.JumpTo
import io.github.xlopec.tea.time.travel.protocol.NotifyClient
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentAttached
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSnapshot
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSynced
import io.github.xlopec.tea.time.travel.protocol.NotifyCursorMoved
import io.github.xlopec.tea.time.travel.protocol.NotifyRestarted
import io.github.xlopec.tea.time.travel.protocol.NotifyResumed
import io.github.xlopec.tea.time.travel.protocol.NotifySnapshotNotFound
import io.github.xlopec.tea.time.travel.protocol.ReplayMessage
import io.github.xlopec.tea.time.travel.protocol.RestartFrom
import io.github.xlopec.tea.time.travel.protocol.Resume
import io.github.xlopec.tea.time.travel.protocol.ServerMessage
import io.github.xlopec.tea.time.travel.protocol.SnapshotId
import io.github.xlopec.tea.time.travel.protocol.SyncedSnapshot
import kotlin.uuid.Uuid
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

// reads the packets apps send and writes the ones the plugin sends, in the wire format the protocol fixtures pin

internal data class ServerPacket(
    val componentId: ComponentId,
    val payload: ServerMessage<JsonElement>,
)

internal fun ServerPacket(
    json: String,
): ServerPacket {
    val packet = Json.parseToJsonElement(json).jsonObject

    return ServerPacket(ComponentId(packet.string("componentId")), packet.getValue("payload").jsonObject.toServerMessage())
}

internal fun NotifyClient<JsonElement>.toJson(): String = buildJsonObject {
    put("id", id.toString())
    put("component", component.value)
    put("message", message.toJsonObject())
    put(TypeKey, NotifyClient::class.java.name)
}.toString()

private fun JsonObject.toServerMessage(): ServerMessage<JsonElement> = when (val type = string(TypeKey)) {
    NotifyComponentSnapshot::class.java.name ->
        NotifyComponentSnapshot(snapshotId(), getValue("message"), getValue("oldState"), getValue("newState"), elements("commands"))

    NotifyComponentAttached::class.java.name ->
        NotifyComponentAttached(snapshotId(), getValue("protocolVersion").jsonPrimitive.int, getValue("state"), elements("commands"))

    NotifyComponentSynced::class.java.name -> NotifyComponentSynced(
        getValue("protocolVersion").jsonPrimitive.int,
        getValue("snapshots").jsonArray.map { snapshot -> snapshot.jsonObject.toSyncedSnapshot() },
        optional("previewing")?.let { id -> SnapshotId(Uuid.parse(id.jsonPrimitive.content)) },
    )

    NotifyCursorMoved::class.java.name -> NotifyCursorMoved(snapshotId())
    NotifyResumed::class.java.name -> NotifyResumed(snapshotId())
    NotifyRestarted::class.java.name -> NotifyRestarted(snapshotId())
    NotifySnapshotNotFound::class.java.name -> NotifySnapshotNotFound(snapshotId())
    else -> error("Unknown packet type $type")
}

private fun JsonObject.toSyncedSnapshot() =
    // only the initial snapshot has no message, JsonNull is the value of a nullable message
    SyncedSnapshot(snapshotId(), this["message"], getValue("state"), elements("commands"))

private fun ClientMessage<JsonElement>.toJsonObject(): JsonObject {
    val message = this

    return buildJsonObject {
        when (message) {
            is JumpTo -> put("id", message.id.value.toString())
            Resume -> Unit
            is RestartFrom -> {
                put("id", message.id.value.toString())
                put("rerunCommands", message.rerunCommands)
            }

            is ReplayMessage -> put("id", message.id.value.toString())
        }
        put(TypeKey, message::class.java.name)
    }
}

private const val TypeKey = "@type"

private fun JsonObject.string(
    key: String,
): String = getValue(key).jsonPrimitive.content

private fun JsonObject.snapshotId(): SnapshotId = SnapshotId(Uuid.parse(string("id")))

private fun JsonObject.elements(
    key: String,
): Set<JsonElement> = getValue(key).jsonArray.toSet()

// a missing value and null mean the same
private fun JsonObject.optional(
    key: String,
): JsonElement? = this[key]?.takeUnless { value -> value is JsonNull }
