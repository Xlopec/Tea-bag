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

@file:Suppress("FunctionName")

package io.github.xlopec.tea.time.travel.gson

import com.google.gson.JsonArray
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import com.google.gson.JsonSerializationContext
import com.google.gson.JsonSerializer
import io.github.xlopec.tea.time.travel.protocol.ApplyMessage
import io.github.xlopec.tea.time.travel.protocol.ApplyState
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import io.github.xlopec.tea.time.travel.protocol.JumpTo
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentAttached
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSnapshot
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSynced
import io.github.xlopec.tea.time.travel.protocol.NotifyCursorMoved
import io.github.xlopec.tea.time.travel.protocol.NotifyRestarted
import io.github.xlopec.tea.time.travel.protocol.NotifyResumed
import io.github.xlopec.tea.time.travel.protocol.ReplayMessage
import io.github.xlopec.tea.time.travel.protocol.RestartFrom
import io.github.xlopec.tea.time.travel.protocol.Resume
import io.github.xlopec.tea.time.travel.protocol.SnapshotId
import io.github.xlopec.tea.time.travel.protocol.SyncedSnapshot
import java.lang.reflect.Type
import kotlin.uuid.Uuid

internal object UUIDAdapter : JsonSerializer<Uuid>, JsonDeserializer<Uuid> {

    override fun serialize(
        src: Uuid,
        typeOfSrc: Type?,
        context: JsonSerializationContext,
    ): JsonElement = JsonPrimitive(src.toString())

    override fun deserialize(
        json: JsonElement,
        typeOfT: Type?,
        context: JsonDeserializationContext,
    ): Uuid = Uuid.parse(json.asString)
}

internal object ComponentIdAdapter : JsonSerializer<ComponentId>, JsonDeserializer<ComponentId> {

    override fun serialize(
        src: ComponentId,
        typeOfSrc: Type?,
        context: JsonSerializationContext,
    ): JsonElement = JsonPrimitive(src.value)

    override fun deserialize(
        json: JsonElement,
        typeOfT: Type?,
        context: JsonDeserializationContext,
    ): ComponentId =
        ComponentId(json.asString)
}

internal object ServerMessageAdapter : JsonSerializer<GsonServerMessage>,
    JsonDeserializer<GsonServerMessage> {

    override fun serialize(
        src: GsonServerMessage,
        typeOfSrc: Type?,
        context: JsonSerializationContext,
    ): JsonElement {

        val tree: JsonObject = when (src) {
            is GsonNotifyComponentSnapshot -> src.toJsonElement()
            is GsonNotifyComponentAttached -> src.toJsonElement()
            is NotifyCursorMoved -> JsonObject { addProperty("id", src.id.value.toString()) }
            is NotifyResumed -> JsonObject { addProperty("id", src.id.value.toString()) }
            is NotifyRestarted -> JsonObject { addProperty("id", src.id.value.toString()) }
            is NotifyComponentSynced -> src.toJsonElement()
        }

        tree.addProperty("@type", src::class.java.name)

        return tree
    }

    override fun deserialize(
        json: JsonElement,
        typeOfT: Type?,
        context: JsonDeserializationContext,
    ): GsonServerMessage = json.asJsonObject.let { obj ->

        when (obj["@type"].asString) {
            NotifyComponentSnapshot::class.java.name -> json.asNotifyComponentSnapshot()
            NotifyComponentAttached::class.java.name -> json.asNotifyComponentAttached()
            NotifyCursorMoved::class.java.name -> NotifyCursorMoved(json.asSnapshotId())
            NotifyResumed::class.java.name -> NotifyResumed(json.asSnapshotId())
            NotifyRestarted::class.java.name -> NotifyRestarted(json.asSnapshotId())
            NotifyComponentSynced::class.java.name -> json.asNotifyComponentSynced()

            else -> error("unknown server message type, json\n\n$json\n")
        }
    }

    private fun GsonNotifyComponentSnapshot.toJsonElement() =
        JsonObject {
            addProperty("id", id.value.toString())
            add("message", message)
            add("oldState", oldState)
            add("newState", newState)
            add("commands", commands.toJsonArray())
        }

    private fun JsonElement.asNotifyComponentSnapshot() =
        NotifyComponentSnapshot(
            asSnapshotId(),
            asJsonObject["message"],
            asJsonObject["oldState"],
            asJsonObject["newState"],
            asJsonObject["commands"].asJsonArray.toJsonElementSet(),
        )

    private fun NotifyComponentSynced<JsonElement>.toJsonElement(): JsonObject = JsonObject {
        addProperty("protocolVersion", protocolVersion)
        add(
            "snapshots",
            JsonArray(snapshots.size).apply {
                snapshots.forEach { snapshot ->
                    add(
                        JsonObject {
                            addProperty("id", snapshot.id.value.toString())
                            snapshot.message?.let { message -> add("message", message) }
                            add("state", snapshot.state)
                            add("commands", snapshot.commands.toJsonArray())
                        },
                    )
                }
            },
        )
        previewing?.let { id -> addProperty("previewing", id.value.toString()) }
    }

    private fun JsonElement.asNotifyComponentSynced() =
        NotifyComponentSynced(
            asJsonObject["protocolVersion"].asInt,
            asJsonObject["snapshots"].asJsonArray.map { snapshot ->
                SyncedSnapshot(
                    snapshot.asSnapshotId(),
                    snapshot.asJsonObject["message"]?.takeUnless(JsonElement::isJsonNull),
                    snapshot.asJsonObject["state"],
                    snapshot.asJsonObject["commands"].asJsonArray.toJsonElementSet(),
                )
            },
            asJsonObject["previewing"]?.takeUnless(JsonElement::isJsonNull)?.let { id -> SnapshotId(Uuid.parse(id.asString)) },
        )

    private fun GsonNotifyComponentAttached.toJsonElement(): JsonObject = JsonObject {
        addProperty("id", id.value.toString())
        addProperty("protocolVersion", protocolVersion)
        add("state", state)
        add("commands", commands.toJsonArray())
    }

    private fun JsonElement.asNotifyComponentAttached() =
        NotifyComponentAttached(
            asSnapshotId(),
            asJsonObject["protocolVersion"].asInt,
            asJsonObject["state"],
            asJsonObject["commands"].asJsonArray.toJsonElementSet(),
        )
}

internal object ClientMessageAdapter : JsonSerializer<GsonClientMessage>,
    JsonDeserializer<GsonClientMessage> {

    override fun serialize(
        src: GsonClientMessage,
        typeOfSrc: Type?,
        context: JsonSerializationContext,
    ): JsonElement {

        val tree: JsonObject = when (src) {
            is GsonApplyMessage -> src.toJsonElement()
            is GsonApplyState -> src.toJsonElement()
            is JumpTo -> JsonObject { addProperty("id", src.id.value.toString()) }
            Resume -> JsonObject {}
            is RestartFrom -> JsonObject {
                addProperty("id", src.id.value.toString())
                addProperty("rerunCommands", src.rerunCommands)
            }
            is ReplayMessage -> JsonObject { addProperty("id", src.id.value.toString()) }
        }

        tree.addProperty("@type", src::class.java.name)

        return tree
    }

    override fun deserialize(
        json: JsonElement,
        typeOfT: Type?,
        context: JsonDeserializationContext,
    ): GsonClientMessage = json.asJsonObject.let { obj ->

        when (obj["@type"].asString) {
            ApplyMessage::class.java.name -> json.asApplyMessage()
            ApplyState::class.java.name -> json.asApplyState()
            JumpTo::class.java.name -> JumpTo(json.asSnapshotId())
            Resume::class.java.name -> Resume
            RestartFrom::class.java.name -> RestartFrom(json.asSnapshotId(), json.asJsonObject["rerunCommands"].asBoolean)
            ReplayMessage::class.java.name -> ReplayMessage(json.asSnapshotId())
            else -> error("unknown server message type, json\n\n$json\n")
        }
    }

    private fun GsonApplyMessage.toJsonElement() = JsonObject {
        add("message", message)
    }

    private fun GsonApplyState.toJsonElement() = JsonObject {
        add("state", state)
    }

    private fun JsonElement.asApplyMessage() =
        ApplyMessage(asJsonObject["message"])

    private fun JsonElement.asApplyState() = ApplyState(asJsonObject["state"])
}

private fun JsonElement.asSnapshotId() = SnapshotId(Uuid.parse(asJsonObject["id"].asString))

private inline fun JsonObject(
    builder: JsonObject.() -> Unit,
): JsonObject = JsonObject().apply(builder)

private fun Set<JsonElement>.toJsonArray() = JsonArray(size).apply { this@toJsonArray.forEach(::add) }

private fun JsonArray.toJsonElementSet(): Set<JsonElement> = mapTo(HashSet(size())) { it }
