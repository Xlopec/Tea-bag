package io.github.xlopec.tea.time.travel.plugin.feature.storage

import io.github.xlopec.tea.time.travel.plugin.feature.server.toCollectionWrapper
import io.github.xlopec.tea.time.travel.plugin.feature.server.toJsonArray
import io.github.xlopec.tea.time.travel.plugin.feature.server.toJsonElement
import io.github.xlopec.tea.time.travel.plugin.feature.server.toValue
import io.github.xlopec.tea.time.travel.plugin.model.DebuggableComponent
import io.github.xlopec.tea.time.travel.plugin.model.OriginalSnapshot
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotId
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotMeta
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.uuid.Uuid
import kotlinx.collections.immutable.toPersistentList
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

internal fun JsonObject.toComponentDebugState(): DebuggableComponent =
    DebuggableComponent(
        ComponentId(getValue("id").jsonPrimitive.content),
        getValue("state").toValue(),
        getValue("snapshots").jsonArray.map { snapshot -> snapshot.jsonObject.toOriginalSnapshot() }.toPersistentList(),
    )

internal fun JsonObject.toSnapshotMeta() =
    SnapshotMeta(
        SnapshotId(Uuid.parse(getValue("uuid").jsonPrimitive.content)),
        LocalDateTime.from(DateTimeFormatter.ISO_LOCAL_DATE_TIME.parse(getValue("timestamp").jsonPrimitive.content)),
    )

// a missing message and a null one differ, the latter is the Null value
internal fun JsonObject.toOriginalSnapshot(): OriginalSnapshot =
    OriginalSnapshot(
        meta = getValue("meta").jsonObject.toSnapshotMeta(),
        message = this["message"]?.toValue(),
        state = getValue("state").toValue(),
        commands = getValue("commands").jsonArray.toCollectionWrapper(),
    )

internal fun DebuggableComponent.toJsonObject(): JsonObject = buildJsonObject {
    put("id", id.value)
    put("state", state.toJsonElement())
    put("snapshots", JsonArray(snapshots.map(OriginalSnapshot::toJsonObject)))
}

internal fun OriginalSnapshot.toJsonObject(): JsonObject = buildJsonObject {
    put("meta", meta.toJsonObject())
    put("state", state.toJsonElement())
    put("commands", commands.toJsonArray())
    message?.let { message -> put("message", message.toJsonElement()) }
}

internal fun SnapshotMeta.toJsonObject(): JsonObject = buildJsonObject {
    put("uuid", id.value.toString())
    put("timestamp", DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(timestamp))
}
