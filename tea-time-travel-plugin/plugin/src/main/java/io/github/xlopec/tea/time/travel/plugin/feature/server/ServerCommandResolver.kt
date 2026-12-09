package io.github.xlopec.tea.time.travel.plugin.feature.server

import arrow.core.Either
import io.github.xlopec.tea.core.Sink
import io.github.xlopec.tea.core.effects
import io.github.xlopec.tea.time.travel.plugin.feature.notification.OperationException
import io.github.xlopec.tea.time.travel.plugin.feature.notification.ServerStarted
import io.github.xlopec.tea.time.travel.plugin.feature.notification.ServerStopped
import io.github.xlopec.tea.time.travel.plugin.feature.settings.ServerAddress
import io.github.xlopec.tea.time.travel.plugin.integration.DebugServerException
import io.github.xlopec.tea.time.travel.plugin.integration.Message
import io.github.xlopec.tea.time.travel.plugin.integration.NetworkException
import io.github.xlopec.tea.time.travel.plugin.integration.ServerCommand
import io.github.xlopec.tea.time.travel.plugin.model.Server
import io.github.xlopec.tea.time.travel.protocol.ClientMessage
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import io.github.xlopec.tea.time.travel.protocol.JumpTo
import io.github.xlopec.tea.time.travel.protocol.ReplayMessage
import io.github.xlopec.tea.time.travel.protocol.RestartFrom
import io.github.xlopec.tea.time.travel.protocol.Resume
import io.github.xlopec.tea.time.travel.protocol.SnapshotId as ProtocolSnapshotId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement

interface ServerCommandResolver {
    context(_: Sink<Message>, _: CoroutineScope)
    fun resolveServerCommand(
        command: ServerCommand,
    )
}

fun ServerCommandResolver(
    events: MutableSharedFlow<Message>,
): ServerCommandResolver = ServerCommandResolverImpl(events)

private class ServerCommandResolverImpl(
    private val events: MutableSharedFlow<Message>,
) : ServerCommandResolver {

    context(_: Sink<Message>, _: CoroutineScope)
    override fun resolveServerCommand(
        command: ServerCommand,
    ) {
        effects {
            when (command) {
                is DoStartServer -> command.start()
                is DoStopServer -> command.stop()
                is DoReplayMessage -> command.replay()
                is DoPreview -> command.preview()
                is DoResume -> command.resume()
                is DoRestart -> command.restart()
                else -> error("shouldn't get here")
            }.fold(::setOf, ::setOfNotNull)
        }
    }

    private suspend fun DoStopServer.stop() =
        Either.catch { server.stop() }
            .mapLeft {
                val message = "Plugin failed to stop debug server running on ${server.address.humanReadable}"
                OperationException(NetworkException(it.message ?: message, it), this, message)
            }.map { ServerStopped }

    private suspend fun DoStartServer.start() =
        Either.catch {
            withContext(Dispatchers.IO) {
                val newServer = KtorServer(address, events)
                newServer.start()
                newServer
            }
        }.mapLeft {
            val message =
                "Plugin failed to start debug server on address ${address.humanReadable}"
            OperationException(NetworkException(it.message ?: message, it), this, message)
        }.map(::ServerStarted)

    private suspend fun DoPreview.preview() = send(server, id, JumpTo(ProtocolSnapshotId(snapshotId.value)))

    private suspend fun DoResume.resume() = send(server, id, Resume)

    private suspend fun DoReplayMessage.replay() = send(server, id, ReplayMessage(ProtocolSnapshotId(snapshotId.value)))

    private suspend fun DoRestart.restart() =
        send(server, id, RestartFrom(ProtocolSnapshotId(snapshotId.value), rerunCommands))

    private suspend fun ServerCommand.send(
        server: Server,
        id: ComponentId,
        message: ClientMessage<JsonElement>,
    ) = Either.catch { server(id, message); null }
        .mapLeft {
            OperationException(
                DebugServerException("Plugin failed to send $message to component ${id.value}", it),
                this,
            )
        }
}

private val ServerAddress.humanReadable: String
    get() = "${host.value}:${port.value}"
