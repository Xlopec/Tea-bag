/*
 * Copyright (C) 2021. Maksym Oliinyk.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.github.xlopec.tea.time.travel.plugin.feature.component.integration

import io.github.xlopec.tea.core.Update
import io.github.xlopec.tea.core.command
import io.github.xlopec.tea.core.noCommand
import io.github.xlopec.tea.time.travel.plugin.feature.server.DoPreview
import io.github.xlopec.tea.time.travel.plugin.feature.server.DoReplayMessage
import io.github.xlopec.tea.time.travel.plugin.feature.server.DoRestart
import io.github.xlopec.tea.time.travel.plugin.feature.server.DoResume
import io.github.xlopec.tea.time.travel.plugin.feature.storage.DoStoreSettings
import io.github.xlopec.tea.time.travel.plugin.integration.Command
import io.github.xlopec.tea.time.travel.plugin.integration.ComponentMessage
import io.github.xlopec.tea.time.travel.plugin.integration.onUnhandledMessage
import io.github.xlopec.tea.time.travel.plugin.model.PInt
import io.github.xlopec.tea.time.travel.plugin.model.Server
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotId
import io.github.xlopec.tea.time.travel.plugin.model.State
import io.github.xlopec.tea.time.travel.plugin.model.debugger
import io.github.xlopec.tea.time.travel.plugin.model.isStarted
import io.github.xlopec.tea.time.travel.plugin.model.removeComponent
import io.github.xlopec.tea.time.travel.plugin.model.removeSnapshots
import io.github.xlopec.tea.time.travel.plugin.model.selectComponent
import io.github.xlopec.tea.time.travel.plugin.model.settings
import io.github.xlopec.tea.time.travel.plugin.model.snapshot
import io.github.xlopec.tea.time.travel.plugin.model.updateFilter
import io.github.xlopec.tea.time.travel.protocol.ComponentId

fun State.onUpdateForComponentMessage(
    message: ComponentMessage,
): Update<State, Command> {
    return when {
        message is UpdateDebugSettings -> onUpdateDebugSettings(
            message.isDetailedToStringEnabled,
            message.clearSnapshotsOnComponentAttach,
            message.maxSnapshots,
        )

        message is UpdateServerSettings && !isStarted -> onUpdateServerSettings(message)
        message is RemoveSnapshots -> onRemoveSnapshots(message.componentId, message.ids)
        message is RemoveAllSnapshots -> onRemoveSnapshots(message.componentId)
        message is RemoveComponent -> onRemoveComponent(message)
        message is SelectComponent -> onSelectComponent(message.id)
        message is ReplaySnapshotMessage && server is Server -> onReplaySnapshotMessage(message, server)
        message is UpdateFilter -> onUpdateFilter(message)
        message is TimeTravelMessage -> onTimeTravel(message)
        else -> onUnhandledMessage(message)
    }
}

private fun State.onUpdateDebugSettings(
    isDetailedToStringEnabled: Boolean,
    clearSnapshotsOnComponentAttach: Boolean,
    maxSnapshots: PInt,
): Update<State, DoStoreSettings> =
    debugger(debugger.settings(isDetailedToStringEnabled, clearSnapshotsOnComponentAttach, maxSnapshots)) command {
        DoStoreSettings(debugger.settings)
    }

private fun State.onUpdateServerSettings(
    message: UpdateServerSettings,
): Update<State, DoStoreSettings> =
    debugger(debugger.settings(message.host, message.port)) command { DoStoreSettings(debugger.settings) }

private fun State.onTimeTravel(
    message: TimeTravelMessage,
): Update<State, Command> {
    val server = server as? Server ?: return onUnhandledMessage(message)

    return command(when (message) {
        is PreviewSnapshot -> DoPreview(message.componentId, message.snapshotId, server)
        is ResumeLive -> DoResume(message.componentId, server)
        is RestartFromSnapshot -> DoRestart(message.componentId, message.snapshotId, message.rerunCommands, server)
    })
}

private fun State.onReplaySnapshotMessage(
    message: ReplaySnapshotMessage,
    server: Server,
): Update<State, Command> {
    // snapshots without a message have nothing to replay
    if (messageFor(message) == null) return noCommand()

    return command(DoReplayMessage(message.componentId, message.snapshotId, server))
}

private fun State.onRemoveSnapshots(
    id: ComponentId,
    ids: Set<SnapshotId>,
): Update<State, Nothing> =
    debugger(debugger.removeSnapshots(id, ids)).noCommand()

private fun State.onRemoveSnapshots(
    id: ComponentId,
): Update<State, Nothing> =
    debugger(debugger.removeSnapshots(id)).noCommand()

private fun State.onRemoveComponent(
    message: RemoveComponent,
): Update<State, Nothing> = debugger(debugger.removeComponent(message.id)).noCommand()

private fun State.onSelectComponent(
    id: ComponentId
) = debugger(debugger.selectComponent(id)).noCommand()

private fun State.onUpdateFilter(
    message: UpdateFilter,
): Update<State, Nothing> =
    debugger(debugger.updateFilter(message.id, message.input, message.ignoreCase, message.option)).noCommand()

private fun State.messageFor(
    message: ReplaySnapshotMessage,
) = snapshot(message.componentId, message.snapshotId).message
