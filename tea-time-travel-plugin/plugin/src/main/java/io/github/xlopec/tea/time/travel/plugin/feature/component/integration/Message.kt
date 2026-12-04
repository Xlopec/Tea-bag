package io.github.xlopec.tea.time.travel.plugin.feature.component.integration

import io.github.xlopec.tea.time.travel.plugin.integration.ComponentMessage
import io.github.xlopec.tea.time.travel.plugin.model.FilterOption
import io.github.xlopec.tea.time.travel.plugin.model.PInt
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotId
import io.github.xlopec.tea.time.travel.protocol.ComponentId

// todo UpdateDebugSettings and UpdateServerSettings should be merged into a single message
data class UpdateDebugSettings(
    val isDetailedToStringEnabled: Boolean,
    val clearSnapshotsOnComponentAttach: Boolean,
    val maxSnapshots: PInt,
) : ComponentMessage

data class UpdateServerSettings(
    val host: String,
    val port: String
) : ComponentMessage

data class UpdateFilter(
    val id: ComponentId,
    val input: String,
    val ignoreCase: Boolean,
    val option: FilterOption
) : ComponentMessage

data class RemoveSnapshots(
    val componentId: ComponentId,
    val ids: Set<SnapshotId>
) : ComponentMessage {

    constructor(
        componentId: ComponentId,
        id: SnapshotId
    ) : this(componentId, setOf(id))
}

@JvmInline
value class RemoveAllSnapshots(
    val componentId: ComponentId
) : ComponentMessage

internal data class ReplaySnapshotMessage(
    val componentId: ComponentId,
    val snapshotId: SnapshotId,
) : ComponentMessage

@JvmInline
value class RemoveComponent(
    val id: ComponentId
) : ComponentMessage

@JvmInline
value class SelectComponent(
    val id: ComponentId
) : ComponentMessage

// time travel requests to a debugged component
internal sealed interface TimeTravelMessage : ComponentMessage

// asks the component to show the snapshot while its live timeline goes on
internal data class PreviewSnapshot(
    val componentId: ComponentId,
    val snapshotId: SnapshotId,
) : TimeTravelMessage

// asks the component to show its live timeline again
internal data class ResumeLive(
    val componentId: ComponentId,
) : TimeTravelMessage

// asks the component to continue from the snapshot, optionally running its commands again
internal data class RestartFromSnapshot(
    val componentId: ComponentId,
    val snapshotId: SnapshotId,
    val rerunCommands: Boolean,
) : TimeTravelMessage
