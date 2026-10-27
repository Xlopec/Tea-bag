/*
 * MIT License
 *
 * Copyright (c) 2026. Maksym Oliinyk.
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package io.github.xlopec.tea.time.travel.session

import io.github.xlopec.tea.time.travel.protocol.ClientMessage
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import io.github.xlopec.tea.time.travel.protocol.JsonSerializer
import io.github.xlopec.tea.time.travel.protocol.JumpTo
import io.github.xlopec.tea.time.travel.protocol.NotifyClient
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentAttached
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSnapshot
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSynced
import io.github.xlopec.tea.time.travel.protocol.NotifyCursorMoved
import io.github.xlopec.tea.time.travel.protocol.NotifyRestarted
import io.github.xlopec.tea.time.travel.protocol.NotifyResumed
import io.github.xlopec.tea.time.travel.protocol.NotifyServer
import io.github.xlopec.tea.time.travel.protocol.NotifySnapshotNotFound
import io.github.xlopec.tea.time.travel.protocol.ReplayMessage
import io.github.xlopec.tea.time.travel.protocol.RestartFrom
import io.github.xlopec.tea.time.travel.protocol.Resume
import io.github.xlopec.tea.time.travel.protocol.ServerMessage
import io.github.xlopec.tea.time.travel.protocol.SnapshotId
import kotlin.reflect.KClass
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.uuid.Uuid

// Encodes packets in the wire format the debugger expects, see the protocol fixtures. Type names are spelled out,
// as not every platform can tell the qualified name of a class
internal object PacketCodec {

    fun encode(
        packet: NotifyServer<JsonElement>,
    ): String = buildJsonObject {
        put("messageId", packet.messageId.toString())
        put("componentId", packet.componentId.value)
        put("payload", packet.payload.toJson())
        put(TypeKey, "$Protocol.NotifyServer")
    }.toString()

    fun decode(
        json: String,
    ): NotifyClient<Nothing> {
        val packet = Json.parseToJsonElement(json).jsonObject

        return NotifyClient(
            Uuid.parse(packet.string("id")),
            ComponentId(packet.string("component")),
            packet.getValue("message").jsonObject.toClientMessage(),
        )
    }
}

private const val Protocol = "io.github.xlopec.tea.time.travel.protocol"
private const val TypeKey = "@type"

private fun ServerMessage<JsonElement>.toJson(): JsonObject = when (this) {
    is NotifyComponentAttached -> buildJsonObject {
        put("id", id.value.toString())
        put("protocolVersion", protocolVersion)
        put("state", state)
        put("commands", JsonArray(commands.toList()))
        put(TypeKey, "$Protocol.NotifyComponentAttached")
    }
    is NotifyComponentSnapshot -> buildJsonObject {
        put("id", id.value.toString())
        put("message", message)
        put("oldState", oldState)
        put("newState", newState)
        put("commands", JsonArray(commands.toList()))
        put(TypeKey, "$Protocol.NotifyComponentSnapshot")
    }
    is NotifyComponentSynced -> buildJsonObject {
        put("protocolVersion", protocolVersion)
        put(
            "snapshots",
            JsonArray(
                snapshots.map { snapshot ->
                    buildJsonObject {
                        put("id", snapshot.id.value.toString())
                        snapshot.message?.let { message -> put("message", message) }
                        put("state", snapshot.state)
                        put("commands", JsonArray(snapshot.commands.toList()))
                    }
                },
            ),
        )
        previewing?.let { id -> put("previewing", id.value.toString()) }
        put(TypeKey, "$Protocol.NotifyComponentSynced")
    }
    is NotifyCursorMoved -> id.toJson("NotifyCursorMoved")
    is NotifyResumed -> id.toJson("NotifyResumed")
    is NotifyRestarted -> id.toJson("NotifyRestarted")
    is NotifySnapshotNotFound -> id.toJson("NotifySnapshotNotFound")
}

private fun SnapshotId.toJson(
    type: String,
) = buildJsonObject {
    put("id", value.toString())
    put(TypeKey, "$Protocol.$type")
}

private fun JsonObject.toClientMessage(): ClientMessage<Nothing> = when (val type = string(TypeKey)) {
    "$Protocol.JumpTo" -> JumpTo(snapshotId())
    "$Protocol.Resume" -> Resume
    "$Protocol.RestartFrom" -> RestartFrom(snapshotId(), getValue("rerunCommands").jsonPrimitive.boolean)
    "$Protocol.ReplayMessage" -> ReplayMessage(snapshotId())
    else -> error("Unknown request of the debugger $type")
}

private fun JsonObject.snapshotId() = SnapshotId(Uuid.parse(string("id")))

private fun JsonObject.string(
    key: String,
) = getValue(key).jsonPrimitive.content

// sessions take the packet format from Settings.serializer, so kotlinx.serialization based components pass this one
// ponytail: a bridge until JsonSerializer and the Gson adapter go away
internal object KotlinxPackets : JsonSerializer<JsonElement> {

    override fun <T> toJsonTree(
        any: T,
    ): JsonElement = error("Values are encoded with Serializers")

    @Suppress("UNCHECKED_CAST")
    override fun <T> toJson(
        any: T,
    ): String = PacketCodec.encode(any as NotifyServer<JsonElement>)

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> fromJson(
        json: String,
        cl: KClass<T>,
    ): T = PacketCodec.decode(json) as T
}
