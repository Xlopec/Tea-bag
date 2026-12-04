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

package io.github.xlopec.tea.time.travel.component

import app.cash.turbine.test
import io.github.xlopec.tea.core.Initial
import io.github.xlopec.tea.core.Regular
import io.github.xlopec.tea.time.travel.fake.AnySnapshotId
import io.github.xlopec.tea.time.travel.fake.CharEnv
import io.github.xlopec.tea.time.travel.fake.FakeDebugEnv
import io.github.xlopec.tea.time.travel.fake.RecordingDebugSession
import io.github.xlopec.tea.time.travel.fake.snapshotId
import io.github.xlopec.tea.time.travel.fake.withAnyId
import io.github.xlopec.tea.time.travel.protocol.ClientMessage
import io.github.xlopec.tea.time.travel.protocol.JumpTo
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentAttached
import io.github.xlopec.tea.time.travel.protocol.NotifyRestarted
import io.github.xlopec.tea.time.travel.protocol.NotifySnapshotNotFound
import io.github.xlopec.tea.time.travel.protocol.ProtocolVersion
import io.github.xlopec.tea.time.travel.protocol.RestartFrom
import io.github.xlopec.tea.time.travel.protocol.SnapshotId
import kotlin.uuid.Uuid
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

class DebugRestartTest {

    @Test
    fun `restarting cancels the effects of the dropped timeline`() = runTest {
        val messages = Channel<Char>()
        val requests = MutableSharedFlow<ClientMessage<Nothing>>()
        val session = RecordingDebugSession(requests)
        val effectGate = CompletableDeferred<Unit>()
        // message 'x' starts an effect that answers with 'y' once the gate opens
        val component = Component(FakeDebugEnv(CharEnv(onCommand = { c -> if (c == 'x') effectGate.await().let { 'y' } else null }), session))

        component(messages.receiveAsFlow()).test {
            awaitItem()
            messages.send('a')
            awaitItem()
            messages.send('x')
            awaitItem()
            delay(1.seconds)
            val snapshotA = session.packets[1].payload.snapshotId

            requests.emit(RestartFrom(snapshotA, rerunCommands = false))

            assertEquals(Initial(currentState = "a", commands = emptySet()), awaitItem())
            effectGate.complete(Unit)
            delay(1.seconds)
            expectNoEvents()
            assertEquals(NotifyRestarted(snapshotA), session.packets.last().payload)
        }
    }

    @Test
    fun `restarting with commands runs the effects of that snapshot again`() = runTest {
        val messages = Channel<Char>()
        val requests = MutableSharedFlow<ClientMessage<Nothing>>()
        val session = RecordingDebugSession(requests)
        val effectGate = CompletableDeferred<Unit>()
        var effectRuns = 0
        val component = Component(
            FakeDebugEnv(
                CharEnv(
                    onCommand = { c ->
                        if (c == 'x') {
                            effectRuns++
                            effectGate.await()
                            'y'
                        } else {
                            null
                        }
                    },
                ),
                session,
            ),
        )

        component(messages.receiveAsFlow()).test {
            awaitItem()
            messages.send('x')
            awaitItem()
            delay(1.seconds)
            val snapshotX = session.packets[1].payload.snapshotId

            requests.emit(RestartFrom(snapshotX, rerunCommands = true))

            assertEquals(Initial(currentState = "x", commands = setOf('x')), awaitItem())
            effectGate.complete(Unit)
            // only the effect run again by the new resolver answers, the first run was cancelled
            assertEquals(Regular(currentState = "xy", commands = setOf('y'), previousState = "x", message = 'y'), awaitItem())
            delay(1.seconds)
            expectNoEvents()
            assertEquals(2, effectRuns)
        }
    }

    @Test
    fun `commands run again even when the old resolver is slow to stop`() = runTest {
        val messages = Channel<Char>()
        val requests = MutableSharedFlow<ClientMessage<Nothing>>()
        val session = RecordingDebugSession(requests)
        var effectRuns = 0
        val component = Component(
            FakeDebugEnv(
                CharEnv(
                    onCommand = { c ->
                        if (c == 'x' && ++effectRuns == 1) {
                            // the old resolver generation finishes only once this is done
                            withContext(NonCancellable) { delay(5.seconds) }
                        }
                        null
                    },
                ),
                session,
            ),
        )

        component(messages.receiveAsFlow()).test {
            awaitItem()
            messages.send('x')
            awaitItem()
            delay(1.seconds)
            val snapshotX = session.packets[1].payload.snapshotId

            requests.emit(RestartFrom(snapshotX, rerunCommands = true))
            messages.send('z')
            delay(10.seconds)

            assertEquals(2, effectRuns)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `restarting drops the snapshots after it and continues from it`() = runTest {
        val messages = Channel<Char>()
        val requests = MutableSharedFlow<ClientMessage<Nothing>>()
        val session = RecordingDebugSession(requests)
        val component = Component(FakeDebugEnv(CharEnv(), session))

        component(messages.receiveAsFlow()).test {
            awaitItem()
            messages.send('a')
            awaitItem()
            messages.send('b')
            awaitItem()
            delay(1.seconds)
            val snapshotA = session.packets[1].payload.snapshotId
            val snapshotB = session.packets[2].payload.snapshotId

            requests.emit(RestartFrom(snapshotA, rerunCommands = false))
            awaitItem()

            requests.emit(JumpTo(snapshotB))
            delay(1.seconds)
            expectNoEvents()
            messages.send('c')
            assertEquals(Regular(currentState = "ac", commands = setOf('c'), previousState = "a", message = 'c'), awaitItem())
        }
    }

    @Test
    fun `restarting doesn't initialize the component again when the resolver is its only subscriber`() = runTest {
        val requests = MutableSharedFlow<ClientMessage<Nothing>>()
        val session = RecordingDebugSession(requests)
        var initializations = 0

        // nothing but the resolver subscribes to the component
        Component(FakeDebugEnv(CharEnv(onInitialize = { initializations++ }), session))
        delay(1.seconds)
        val initial = session.packets.single().payload.snapshotId

        requests.emit(RestartFrom(initial, rerunCommands = false))
        delay(1.seconds)

        assertEquals(1, initializations)
        assertEquals(
            listOf(
                NotifyComponentAttached(id = AnySnapshotId, protocolVersion = ProtocolVersion, state = "", commands = emptySet()),
                NotifyRestarted(id = AnySnapshotId),
            ),
            session.packets.map { it.payload.withAnyId() },
        )
    }

    @Test
    fun `restarting from an unknown snapshot changes nothing and tells so`() = runTest {
        val requests = MutableSharedFlow<ClientMessage<Nothing>>()
        val session = RecordingDebugSession(requests)
        val component = Component(FakeDebugEnv(CharEnv(), session))

        component(Channel<Char>().receiveAsFlow()).test {
            assertEquals(Initial(currentState = "", commands = emptySet()), awaitItem())
            delay(1.seconds)
            val unknown = SnapshotId(Uuid.random())

            requests.emit(RestartFrom(unknown, rerunCommands = false))
            delay(1.seconds)

            expectNoEvents()
            assertEquals(NotifySnapshotNotFound(unknown), session.packets.drop(1).single().payload)
        }
    }
}
