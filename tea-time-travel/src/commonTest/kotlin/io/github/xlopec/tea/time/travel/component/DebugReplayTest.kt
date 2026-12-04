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
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSnapshot
import io.github.xlopec.tea.time.travel.protocol.NotifyResumed
import io.github.xlopec.tea.time.travel.protocol.NotifySnapshotNotFound
import io.github.xlopec.tea.time.travel.protocol.ReplayMessage
import io.github.xlopec.tea.time.travel.protocol.SnapshotId
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

class DebugReplayTest {

    @Test
    fun `replaying a snapshot applies its message to the live timeline again`() = runTest {
        val messages = Channel<Char>()
        val requests = MutableSharedFlow<ClientMessage<Nothing>>()
        val session = RecordingDebugSession(requests)
        val component = Component(FakeDebugEnv(CharEnv(), session))

        component(messages.receiveAsFlow()).test {
            awaitItem()
            messages.send('a')
            awaitItem()
            delay(1.seconds)

            requests.emit(ReplayMessage(session.packets[1].payload.snapshotId))

            assertEquals(Regular(currentState = "aa", commands = setOf('a'), previousState = "a", message = 'a'), awaitItem())
            delay(1.seconds)
            assertEquals(
                NotifyComponentSnapshot(id = AnySnapshotId, message = 'a', oldState = "a", newState = "aa", commands = setOf('a')),
                session.packets.last().payload.withAnyId(),
            )
        }
    }

    @Test
    fun `replaying while previewing resumes first`() = runTest {
        val messages = Channel<Char>()
        val requests = MutableSharedFlow<ClientMessage<Nothing>>()
        val session = RecordingDebugSession(requests)
        val component = Component(FakeDebugEnv(CharEnv(), session))

        component(messages.receiveAsFlow()).test {
            awaitItem()
            messages.send('a')
            awaitItem()
            delay(1.seconds)
            requests.emit(JumpTo(session.packets[0].payload.snapshotId))
            awaitItem()
            delay(1.seconds)
            val head = session.packets[1].payload.snapshotId

            requests.emit(ReplayMessage(head))

            assertEquals(Initial(currentState = "a", commands = emptySet()), awaitItem())
            assertEquals(Regular(currentState = "aa", commands = setOf('a'), previousState = "a", message = 'a'), awaitItem())
            delay(1.seconds)
            assertEquals(NotifyResumed(head), session.packets[session.packets.lastIndex - 1].payload)
            // app input counts again
            messages.send('b')
            assertEquals(Regular(currentState = "aab", commands = setOf('b'), previousState = "aa", message = 'b'), awaitItem())
        }
    }

    @Test
    fun `replaying a snapshot without a message or an unknown one changes nothing`() = runTest {
        val requests = MutableSharedFlow<ClientMessage<Nothing>>()
        val session = RecordingDebugSession(requests)
        val component = Component(FakeDebugEnv(CharEnv(), session))

        component(Channel<Char>().receiveAsFlow()).test {
            assertEquals(Initial(currentState = "", commands = emptySet()), awaitItem())
            delay(1.seconds)

            val unknown = SnapshotId(Uuid.random())

            requests.emit(ReplayMessage(session.packets[0].payload.snapshotId))
            requests.emit(ReplayMessage(unknown))
            delay(1.seconds)

            expectNoEvents()
            // the initial snapshot has nothing to replay, the unknown one isn't there
            assertEquals(NotifySnapshotNotFound(unknown), session.packets.drop(1).single().payload)
        }
    }
}
