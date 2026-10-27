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
import io.github.xlopec.tea.core.Env
import io.github.xlopec.tea.core.Initial
import io.github.xlopec.tea.core.Regular
import io.github.xlopec.tea.core.Sink
import io.github.xlopec.tea.core.command
import io.github.xlopec.tea.time.travel.fake.AnySnapshotId
import io.github.xlopec.tea.time.travel.fake.FakeDebugEnv
import io.github.xlopec.tea.time.travel.fake.RecordingDebugSession
import io.github.xlopec.tea.time.travel.fake.snapshotId
import io.github.xlopec.tea.time.travel.fake.withAnyId
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentAttached
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSnapshot
import io.github.xlopec.tea.time.travel.protocol.NotifyCursorMoved
import io.github.xlopec.tea.time.travel.protocol.NotifyResumed
import io.github.xlopec.tea.time.travel.protocol.ProtocolVersion
import io.github.xlopec.tea.time.travel.protocol.SnapshotId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

class DebugJumpTest {

    @Test
    fun `jumping to a snapshot emits its state and nothing else`() = runTest {
        val messages = Channel<Char>()
        val jumps = MutableSharedFlow<SnapshotId>()
        val session = RecordingDebugSession<Char, String>(jumps = jumps)
        var initializations = 0
        val component = Component(FakeDebugEnv(TestEnv(onInitialize = { initializations++ }), session))

        component(messages.receiveAsFlow()).test {
            assertEquals(Initial(currentState = "", commands = emptySet()), awaitItem())
            messages.send('a')
            assertEquals(Regular(currentState = "a", commands = setOf('a'), previousState = "", message = 'a'), awaitItem())
            messages.send('b')
            assertEquals(Regular(currentState = "ab", commands = setOf('b'), previousState = "a", message = 'b'), awaitItem())
            delay(1.seconds)
            val snapshotA = session.packets[1].payload.snapshotId

            jumps.emit(snapshotA)

            // effects of the past snapshot must not run again
            assertEquals(Initial(currentState = "a", commands = emptySet()), awaitItem())
            delay(1.seconds)
            assertEquals(1, initializations)
            assertEquals(
                listOf(
                    NotifyComponentAttached(id = AnySnapshotId, protocolVersion = ProtocolVersion, state = "", commands = emptySet()),
                    NotifyComponentSnapshot(id = AnySnapshotId, message = 'a', oldState = "", newState = "a", commands = setOf('a')),
                    NotifyComponentSnapshot(id = AnySnapshotId, message = 'b', oldState = "a", newState = "ab", commands = setOf('b')),
                    NotifyCursorMoved(id = AnySnapshotId),
                ),
                session.packets.map { it.payload.withAnyId() },
            )
            assertEquals(snapshotA, session.packets.last().payload.snapshotId)
        }
    }

    @Test
    fun `effects keep running on the live timeline while previewing and the future stays`() = runTest {
        val messages = Channel<Char>()
        val jumps = MutableSharedFlow<SnapshotId>()
        val session = RecordingDebugSession<Char, String>(jumps = jumps)
        val effectGate = CompletableDeferred<Unit>()
        // message 'x' starts an effect that answers with 'y' once the gate opens
        val component = Component(FakeDebugEnv(TestEnv(onCommand = { c -> if (c == 'x') effectGate.await().let { 'y' } else null }), session))

        component(messages.receiveAsFlow()).test {
            awaitItem()
            messages.send('a')
            awaitItem()
            messages.send('x')
            awaitItem()
            delay(1.seconds)
            val snapshotA = session.packets[1].payload.snapshotId
            val snapshotX = session.packets[2].payload.snapshotId

            jumps.emit(snapshotA)
            assertEquals(Initial(currentState = "a", commands = emptySet()), awaitItem())

            effectGate.complete(Unit)
            delay(1.seconds)

            // the effect's result is live, the debugger records it, the app keeps showing the preview
            expectNoEvents()
            assertEquals(
                NotifyComponentSnapshot(id = AnySnapshotId, message = 'y', oldState = "ax", newState = "axy", commands = setOf('y')),
                session.packets.last().payload.withAnyId(),
            )
            // previewing drops nothing
            jumps.emit(snapshotX)
            assertEquals(Initial(currentState = "ax", commands = emptySet()), awaitItem())
        }
    }

    @Test
    fun `resuming shows the live timeline again`() = runTest {
        val messages = Channel<Char>()
        val jumps = MutableSharedFlow<SnapshotId>()
        val resumes = MutableSharedFlow<Unit>()
        val session = RecordingDebugSession<Char, String>(jumps = jumps, resumes = resumes)
        val effectGate = CompletableDeferred<Unit>()
        val component = Component(FakeDebugEnv(TestEnv(onCommand = { c -> if (c == 'x') effectGate.await().let { 'y' } else null }), session))

        component(messages.receiveAsFlow()).test {
            awaitItem()
            messages.send('x')
            awaitItem()
            delay(1.seconds)
            jumps.emit(session.packets[0].payload.snapshotId)
            awaitItem()
            effectGate.complete(Unit)
            delay(1.seconds)
            val head = session.packets.last().payload.snapshotId

            resumes.emit(Unit)

            // the effect's result landed on the live timeline while previewing
            assertEquals(Initial(currentState = "xy", commands = emptySet()), awaitItem())
            delay(1.seconds)
            assertEquals(NotifyResumed(head), session.packets.last().payload)
            // app input counts again
            messages.send('c')
            assertEquals(Regular(currentState = "xyc", commands = setOf('c'), previousState = "xy", message = 'c'), awaitItem())
        }
    }

    @Test
    fun `app input is ignored while previewing`() = runTest {
        val messages = Channel<Char>()
        val jumps = MutableSharedFlow<SnapshotId>()
        val session = RecordingDebugSession<Char, String>(jumps = jumps)
        val component = Component(FakeDebugEnv(TestEnv(), session))

        component(messages.receiveAsFlow()).test {
            awaitItem()
            messages.send('a')
            awaitItem()
            delay(1.seconds)
            jumps.emit(session.packets[0].payload.snapshotId)
            awaitItem()
            delay(1.seconds)
            val packets = session.packets.size

            messages.send('b')
            delay(1.seconds)

            expectNoEvents()
            assertEquals(packets, session.packets.size)
        }
    }

    @Test
    fun `jumping to an unknown snapshot changes nothing`() = runTest {
        val jumps = MutableSharedFlow<SnapshotId>()
        val session = RecordingDebugSession<Char, String>(jumps = jumps)
        val component = Component(FakeDebugEnv(TestEnv(), session))

        component(Channel<Char>().receiveAsFlow()).test {
            assertEquals(Initial(currentState = "", commands = emptySet()), awaitItem())
            delay(1.seconds)

            jumps.emit(SnapshotId(Uuid.random()))
            delay(1.seconds)

            expectNoEvents()
            assertEquals(1, session.packets.size)
        }
    }
}

// every message becomes a command, so tests can tell whether effects would run. onCommand is an effect, a non-null
// result is sent back as a message
private fun TestScope.TestEnv(
    onInitialize: () -> Unit = {},
    onCommand: suspend (Char) -> Char? = { null },
) = Env<Char, String, Char>(
    initializer = {
        onInitialize()
        Initial("", emptySet())
    },
    resolver = { snapshots ->
        val sink = contextOf<Sink<Char>>()
        val scope = contextOf<CoroutineScope>()

        scope.launch {
            snapshots.collect { snapshot ->
                snapshot.commands.forEach { command -> scope.launch { onCommand(command)?.let { sink(it) } } }
            }
        }
    },
    updater = { m, s -> (s + m) command m },
    scope = backgroundScope,
)
