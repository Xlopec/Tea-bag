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
import io.github.xlopec.tea.time.travel.protocol.NotifyServer
import io.github.xlopec.tea.time.travel.protocol.ProtocolVersion
import io.github.xlopec.tea.time.travel.protocol.SnapshotId
import io.github.xlopec.tea.time.travel.session.DebugSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.uuid.Uuid

// Keeps a debug session open while the receiver scope is active and sends the outbox through it. Failing to connect
// or to send ends the session, then it reconnects according to the retry policy and resends the snapshot that failed.
// The current session, if any, is published to sessions.
// ponytail: the retry timeout counts time spent in backoff, not in connection attempts
internal fun <M, S, C, J> CoroutineScope.launchDebugConnection(
    env: DebugEnv<M, S, C, J>,
    outbox: ReceiveChannel<Snapshot<M, S, C>>,
    sessions: MutableStateFlow<DebugSession<M, S, J>?>,
): Job = launch {
    val policy = env.settings.retryPolicy
    var backoff = policy.initialDelay
    var failingFor = Duration.ZERO
    // a packet is built once per snapshot, so a resent snapshot keeps its id
    var unsent: NotifyServer<J>? = null

    while (true) {
        try {
            env.settings.sessionFactory(env.settings) {
                sessions.value = this

                suspend fun deliver(packet: NotifyServer<J>) {
                    unsent = packet
                    invoke(packet)
                    unsent = null
                    backoff = policy.initialDelay
                    failingFor = Duration.ZERO
                }

                unsent?.let { packet -> deliver(packet) }
                for (snapshot in outbox) deliver(env.toPacket(snapshot))
            }
        } catch (expectedFailure: Throwable) {
            // a broken connection may surface as a cancellation, only our own cancellation must propagate
            currentCoroutineContext().ensureActive()

            if (failingFor >= policy.timeout) {
                throw IllegalStateException(
                    "Can't reach the time travel debugger at ${env.settings.url} for ${policy.timeout}",
                    expectedFailure,
                )
            }
        } finally {
            sessions.value = null
        }

        delay(backoff)
        failingFor += backoff
        backoff = (backoff * 2).coerceAtMost(policy.maxDelay)
    }
}

private fun <M, S, C, J> DebugEnv<M, S, C, J>.toPacket(
    snapshot: Snapshot<M, S, C>,
) = with(settings) {
    NotifyServer(Uuid.random(), id, serializer.toServerMessage(snapshot))
}

private fun <M, S, C, J> JsonSerializer<J>.toServerMessage(
    snapshot: Snapshot<M, S, C>,
) = when (snapshot) {
    is Initial -> NotifyComponentAttached(
        SnapshotId(Uuid.random()),
        ProtocolVersion,
        toJsonTree(snapshot.currentState),
        toCommandsSet(snapshot.commands),
    )
    is Regular -> NotifyComponentSnapshot(
        SnapshotId(Uuid.random()),
        toJsonTree(snapshot.message),
        toJsonTree(snapshot.previousState),
        toJsonTree(snapshot.currentState),
        toCommandsSet(snapshot.commands),
    )
}

private fun <C, J> JsonSerializer<J>.toCommandsSet(
    s: Set<C>,
): Set<J> = s.mapTo(HashSet(s.size), ::toJsonTree)
