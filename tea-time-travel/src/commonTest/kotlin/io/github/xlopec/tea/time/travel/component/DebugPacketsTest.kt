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
import io.github.xlopec.tea.core.Initializer
import io.github.xlopec.tea.core.Regular
import io.github.xlopec.tea.core.Sink
import io.github.xlopec.tea.core.command
import io.github.xlopec.tea.core.invoke
import io.github.xlopec.tea.core.noCommand
import io.github.xlopec.tea.time.travel.fake.AnySnapshotId
import io.github.xlopec.tea.time.travel.fake.FakeComponentId
import io.github.xlopec.tea.time.travel.fake.FakeDebugEnv
import io.github.xlopec.tea.time.travel.fake.RecordingDebugSession
import io.github.xlopec.tea.time.travel.fake.snapshotId
import io.github.xlopec.tea.time.travel.fake.withAnyId
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentAttached
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSnapshot
import io.github.xlopec.tea.time.travel.protocol.ProtocolVersion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DebugPacketsTest {

    @Test
    fun `debuggable component emits the same snapshots as a regular component`() = runTest {
        val component = Component(
            FakeDebugEnv(
                env = Env<Char, String, Char>(
                    initializer = Initializer(""),
                    resolver = { snapshots -> contextOf<CoroutineScope>().launch { snapshots.collect() } },
                    updater = { m, _ -> m.toString().noCommand() },
                    scope = backgroundScope,
                ),
                session = RecordingDebugSession(),
            ),
        )

        component('a', 'b').take(3).test {
            assertEquals(Initial(currentState = "", commands = emptySet()), awaitItem())
            assertEquals(Regular(currentState = "a", commands = emptySet(), previousState = "", message = 'a'), awaitItem())
            assertEquals(Regular(currentState = "b", commands = emptySet(), previousState = "a", message = 'b'), awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `every snapshot gets its own id`() = runTest {
        val session = RecordingDebugSession<Char, String>()
        val component = Component(
            FakeDebugEnv(
                env = Env<Char, String, Char>(
                    initializer = Initializer(""),
                    resolver = { snapshots -> contextOf<CoroutineScope>().launch { snapshots.collect() } },
                    updater = { m, _ -> m.toString().noCommand() },
                    scope = backgroundScope,
                ),
                session = session,
            ),
        )

        component('a', 'b').take(3).collect()

        assertEquals(3, session.packets.map { it.payload.snapshotId }.distinct().size)
    }

    @Test
    fun `every snapshot is reported to the debug session in order including messages from effects`() = runTest {
        val session = RecordingDebugSession<Char, String>()
        val component = Component(
            FakeDebugEnv(
                env = Env<Char, String, Char>(
                    initializer = Initializer(""),
                    // 'a' produces command 'b', which the resolver feeds back as a message
                    resolver = { snapshots ->
                        val sink = contextOf<Sink<Char>>()
                        contextOf<CoroutineScope>().launch { snapshots.collect { s -> s.commands.forEach { c -> sink(c) } } }
                    },
                    updater = { m, s -> if (m == 'a') (s + m) command 'b' else (s + m).noCommand() },
                    scope = backgroundScope,
                ),
                session = session,
            ),
        )

        component('a').take(3).collect()

        assertTrue(session.packets.all { it.componentId == FakeComponentId })
        assertEquals(
            listOf(
                NotifyComponentAttached(id = AnySnapshotId, protocolVersion = ProtocolVersion, state = "", commands = emptySet()),
                NotifyComponentSnapshot(id = AnySnapshotId, message = 'a', oldState = "", newState = "a", commands = setOf('b')),
                NotifyComponentSnapshot(id = AnySnapshotId, message = 'b', oldState = "a", newState = "ab", commands = emptySet()),
            ),
            session.packets.map { it.payload.withAnyId() },
        )
    }
}
