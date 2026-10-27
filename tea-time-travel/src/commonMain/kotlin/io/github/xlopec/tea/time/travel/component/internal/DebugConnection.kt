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
import io.github.xlopec.tea.time.travel.protocol.JsonSerializer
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
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.uuid.Uuid

// Keeps a debug session open while the receiver scope is active and sends the outbox through it. Failing to connect
// or to send ends the session, then it reconnects according to the retry policy and tells the debugger the whole
// history, see sync. It gives up when the debugger stays unreachable for the policy's timeout, however long connection
// attempts take. The current session, if any, is published to sessions.
internal fun <M, S, C, J> CoroutineScope.launchDebugConnection(
    env: DebugEnv<M, S, C, J>,
    outbox: ReceiveChannel<ServerMessage<J>>,
    sessions: MutableStateFlow<DebugSession<J>?>,
    sync: suspend () -> ServerMessage<J>,
): Job = launch {
    val policy = env.settings.retryPolicy
    var backoff = policy.initialDelay
    var lastFailure: Throwable? = null
    // runs while the debugger is unreachable
    var giveUp: Job? = null
    var connectedBefore = false

    while (true) {
        if (giveUp == null) {
            giveUp = launch {
                delay(policy.timeout)
                throw IllegalStateException(
                    "Can't reach the time travel debugger at ${env.settings.url} for ${policy.timeout}",
                    lastFailure,
                )
            }
        }

        try {
            env.settings.sessionFactory(env.settings) {
                suspend fun deliver(
                    message: ServerMessage<J>,
                ) = invoke(NotifyServer(Uuid.random(), env.settings.id, message))

                if (connectedBefore) {
                    // the debugger might not know what happened before, e.g. it restarted, so it gets the whole history.
                    // The component records nothing until the session is published, queued messages are part of it
                    val history = sync()

                    do {
                        val queued = outbox.tryReceive()
                    } while (queued.isSuccess)
                    deliver(history)
                }

                sessions.value = this
                connectedBefore = true
                // connected and caught up
                giveUp?.cancel()
                giveUp = null
                backoff = policy.initialDelay

                for (message in outbox) deliver(message)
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

            lastFailure = expectedFailure
        } finally {
            sessions.value = null
        }

        delay(backoff)
        backoff = (backoff * 2).coerceAtMost(policy.maxDelay)
    }
}

internal fun <M, S, C, J> JsonSerializer<J>.toSyncedMessage(
    history: List<History.Entry<Snapshot<M, S, C>>>,
    previewing: SnapshotId?,
): ServerMessage<J> = NotifyComponentSynced(
    ProtocolVersion,
    history.map { (id, snapshot) ->
        SyncedSnapshot(
            id,
            (snapshot as? Regular)?.let { regular -> toJsonTree(regular.message) },
            toJsonTree(snapshot.currentState),
            toCommandsSet(snapshot.commands),
        )
    },
    previewing,
)

internal fun <M, S, C, J> JsonSerializer<J>.toServerMessage(
    id: SnapshotId,
    snapshot: Snapshot<M, S, C>,
): ServerMessage<J> = when (snapshot) {
    is Initial -> NotifyComponentAttached(
        id,
        ProtocolVersion,
        toJsonTree(snapshot.currentState),
        toCommandsSet(snapshot.commands),
    )
    is Regular -> NotifyComponentSnapshot(
        id,
        toJsonTree(snapshot.message),
        toJsonTree(snapshot.previousState),
        toJsonTree(snapshot.currentState),
        toCommandsSet(snapshot.commands),
    )
}

private fun <C, J> JsonSerializer<J>.toCommandsSet(
    s: Set<C>,
): Set<J> = s.mapTo(HashSet(s.size), ::toJsonTree)
