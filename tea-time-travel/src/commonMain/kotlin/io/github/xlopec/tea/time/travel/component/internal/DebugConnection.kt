/*
 * MIT License
 *
 * Copyright (c) 2022. Maksym Oliinyk.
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

package io.github.xlopec.tea.time.travel.component.internal

import io.github.xlopec.tea.core.Initial
import io.github.xlopec.tea.core.Regular
import io.github.xlopec.tea.core.Snapshot
import io.github.xlopec.tea.time.travel.component.DebugEnv
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentAttached
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSnapshot
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSynced
import io.github.xlopec.tea.time.travel.protocol.NotifyServer
import io.github.xlopec.tea.time.travel.protocol.ProtocolVersion
import io.github.xlopec.tea.time.travel.protocol.ServerMessage
import io.github.xlopec.tea.time.travel.protocol.SnapshotId
import io.github.xlopec.tea.time.travel.protocol.SyncedSnapshot
import io.github.xlopec.tea.time.travel.session.DebugSession
import io.github.xlopec.tea.time.travel.session.IncompatibleDebuggerException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

// Keeps a debug session open while the receiver scope is active and sends the outbox through it. Failing to connect
// or to send ends the session, then it reconnects when the retry policy says so and asks the component to tell the
// debugger the whole history through the outbox. It fails once the policy gives up. The current session, if any, is
// published to sessions.
internal fun <M, S, C, J> CoroutineScope.launchDebugConnection(
    env: DebugEnv<M, S, C, J>,
    outbox: ReceiveChannel<ServerMessage<J>>,
    sessions: MutableStateFlow<DebugSession<J>?>,
    syncs: SendChannel<Unit>,
): Job = launch {
    var attempt = 0
    var connectedBefore = false

    while (true) {
        var failure: Throwable? = null

        try {
            coroutineScope {
                // e.g. a server that accepts the connection but never answers the handshake
                val connecting = launch {
                    delay(ConnectTimeout)
                    throw IllegalStateException("Couldn't connect to the time travel debugger within $ConnectTimeout")
                }

                env.settings.sessionFactory(env.settings) {
                    connecting.cancel()

                    // a connection that stays open while nothing gets through, e.g. the debugger's machine went to sleep,
                    // would hold the outbox and the component with it
                    suspend fun deliver(
                        message: ServerMessage<J>,
                    ) = withTimeoutOrNull(SendTimeout) {
                        invoke(NotifyServer(Uuid.random(), env.settings.id, message))
                    } ?: throw IllegalStateException("The time travel debugger took no packet for $SendTimeout")

                    // the debugger might not know what happened before, e.g. it restarted, so it gets the whole history
                    // first, packets queued before it are part of it
                    var catchingUp = connectedBefore
                    if (catchingUp) syncs.send(Unit)

                    sessions.value = this
                    connectedBefore = true

                    for (message in outbox) {
                        if (catchingUp && message !is NotifyComponentSynced) continue
                        catchingUp = false
                        deliver(message)
                        attempt = 0
                    }
                }
                connecting.cancel()
            }
        } catch (expectedFailure: Throwable) {
            // a broken connection may surface as a cancellation, only our own cancellation must propagate
            currentCoroutineContext().ensureActive()

            if (expectedFailure is IncompatibleDebuggerException) {
                throw IllegalStateException(
                    "The time travel debugger at ${env.settings.url} doesn't talk protocol version $ProtocolVersion, " +
                        "update the tea-time-travel library or the plugin so they match",
                    expectedFailure,
                )
            }

            failure = expectedFailure
        } finally {
            sessions.value = null
        }

        try {
            env.settings.retryPolicy.retry(++attempt, failure)
        } catch (expectedGiveUp: Throwable) {
            currentCoroutineContext().ensureActive()
            throw IllegalStateException("Can't reach the time travel debugger at ${env.settings.url}", expectedGiveUp)
        }
    }
}

private val SendTimeout = 10.seconds
private val ConnectTimeout = 10.seconds

internal fun <M, S, C, J> ValueCodec<M, S, C, J>.toSyncedMessage(
    history: List<History.Entry<Snapshot<M, S, C>>>,
    previewing: SnapshotId?,
): ServerMessage<J> = NotifyComponentSynced(
    ProtocolVersion,
    history.map { (id, snapshot) ->
        SyncedSnapshot(
            id,
            (snapshot as? Regular)?.let { regular -> message(regular.message) },
            state(snapshot.currentState),
            commands(snapshot.commands),
        )
    },
    previewing,
)

internal fun <M, S, C, J> ValueCodec<M, S, C, J>.toServerMessage(
    id: SnapshotId,
    snapshot: Snapshot<M, S, C>,
): ServerMessage<J> = when (snapshot) {
    is Initial -> NotifyComponentAttached(
        id,
        ProtocolVersion,
        state(snapshot.currentState),
        commands(snapshot.commands),
    )
    is Regular -> NotifyComponentSnapshot(
        id,
        message(snapshot.message),
        state(snapshot.previousState),
        state(snapshot.currentState),
        commands(snapshot.commands),
    )
}

private fun <C, J> ValueCodec<*, *, C, J>.commands(
    commands: Set<C>,
): Set<J> = commands.mapTo(HashSet(commands.size), ::command)
