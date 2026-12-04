package io.github.xlopec.tea.time.travel.plugin.feature.server

import io.github.xlopec.tea.time.travel.plugin.feature.settings.ServerAddress
import io.github.xlopec.tea.time.travel.plugin.integration.ServerCommand
import io.github.xlopec.tea.time.travel.plugin.model.Server
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotId
import io.github.xlopec.tea.time.travel.protocol.ComponentId

@JvmInline
value class DoStartServer(
    val address: ServerAddress
) : ServerCommand

@JvmInline
value class DoStopServer(
    val server: Server
) : ServerCommand

internal data class DoReplayMessage(
    val id: ComponentId,
    val snapshotId: SnapshotId,
    val server: Server,
) : ServerCommand

internal data class DoPreview(
    val id: ComponentId,
    val snapshotId: SnapshotId,
    val server: Server,
) : ServerCommand

internal data class DoResume(
    val id: ComponentId,
    val server: Server,
) : ServerCommand

internal data class DoRestart(
    val id: ComponentId,
    val snapshotId: SnapshotId,
    val rerunCommands: Boolean,
    val server: Server,
) : ServerCommand
