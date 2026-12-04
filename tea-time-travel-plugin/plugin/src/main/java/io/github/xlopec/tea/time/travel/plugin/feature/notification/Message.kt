package io.github.xlopec.tea.time.travel.plugin.feature.notification

import io.github.xlopec.tea.time.travel.plugin.integration.Command
import io.github.xlopec.tea.time.travel.plugin.integration.FileException
import io.github.xlopec.tea.time.travel.plugin.integration.NotificationMessage
import io.github.xlopec.tea.time.travel.plugin.integration.PluginException
import io.github.xlopec.tea.time.travel.plugin.model.CollectionWrapper
import io.github.xlopec.tea.time.travel.plugin.model.DebuggableComponent
import io.github.xlopec.tea.time.travel.plugin.model.OriginalSnapshot
import io.github.xlopec.tea.time.travel.plugin.model.Server
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotId
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotMeta
import io.github.xlopec.tea.time.travel.plugin.model.Value
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import java.io.File

data class OperationException(
    val exception: PluginException,
    val operation: Command? = null,
    val description: String? = null,
) : NotificationMessage

@JvmInline
value class ServerStarted(
    val server: Server
) : NotificationMessage

object ServerStopped : NotificationMessage

data class AppendSnapshot(
    val componentId: ComponentId,
    val meta: SnapshotMeta,
    val message: Value,
    val oldState: Value,
    val newState: Value,
    val commands: CollectionWrapper,
) : NotificationMessage

// the component previews the snapshot, its live timeline goes on
internal data class CursorMoved(
    val componentId: ComponentId,
    val snapshotId: SnapshotId,
) : NotificationMessage

// the component shows its live timeline again, snapshotId is its latest snapshot
internal data class Resumed(
    val componentId: ComponentId,
    val snapshotId: SnapshotId,
) : NotificationMessage

// the component continues from the snapshot, the ones after it are dropped
internal data class Restarted(
    val componentId: ComponentId,
    val snapshotId: SnapshotId,
) : NotificationMessage

// a component doesn't have the snapshot a request named anymore
internal data class SnapshotNotFound(
    val componentId: ComponentId,
    val snapshotId: SnapshotId,
) : NotificationMessage

// a component connected again and told its whole history
internal data class ComponentSynced(
    val componentId: ComponentId,
    val snapshots: List<OriginalSnapshot>,
    val previewing: SnapshotId?,
) : NotificationMessage

data class ComponentAttached(
    val id: ComponentId,
    val meta: SnapshotMeta,
    val state: Value,
    val commands: CollectionWrapper,
) : NotificationMessage

sealed interface ComponentImportResult : NotificationMessage

data class ComponentImportSuccess(
    val from: File,
    val sessionState: DebuggableComponent
) : ComponentImportResult

data class ComponentImportFailure(
    val exception: FileException,
) : ComponentImportResult

sealed interface ComponentExportResult : NotificationMessage

data class ComponentExportSuccess(
    val id: ComponentId,
    val file: File,
) : ComponentExportResult

data class ComponentExportFailure(
    val id: ComponentId,
    val exception: FileException,
) : ComponentExportResult
