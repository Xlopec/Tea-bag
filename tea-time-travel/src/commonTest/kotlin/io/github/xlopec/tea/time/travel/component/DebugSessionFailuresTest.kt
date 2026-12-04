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
import io.github.xlopec.tea.core.invoke
import io.github.xlopec.tea.core.noCommand
import io.github.xlopec.tea.time.travel.fake.AnySnapshotId
import io.github.xlopec.tea.time.travel.fake.FakeDebugEnv
import io.github.xlopec.tea.time.travel.fake.RecordingDebugSession
import io.github.xlopec.tea.time.travel.fake.snapshotId
import io.github.xlopec.tea.time.travel.fake.withAnyId
import io.github.xlopec.tea.time.travel.protocol.ClientMessage
import io.github.xlopec.tea.time.travel.protocol.JumpTo
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentAttached
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSnapshot
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSynced
import io.github.xlopec.tea.time.travel.protocol.NotifyCursorMoved
import io.github.xlopec.tea.time.travel.protocol.NotifyServer
import io.github.xlopec.tea.time.travel.protocol.ProtocolVersion
import io.github.xlopec.tea.time.travel.protocol.SyncedSnapshot
import io.github.xlopec.tea.time.travel.session.DebugSession
import io.github.xlopec.tea.time.travel.session.IncompatibleDebuggerException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeoutOrNull

class DebugSessionFailuresTest {

    @Test
    fun `component waits for debugger before initializing`() = runTest {
        var initialized = false
        val debuggerStarted = CompletableDeferred<Unit>()
        val env = Env<Char, String, Char>(
            initializer = {
                initialized = true
                Initial("", emptySet())
            },
            resolver = { snapshots -> contextOf<CoroutineScope>().launch { snapshots.collect() } },
            updater = { m, _ -> m.toString().noCommand() },
            scope = backgroundScope,
        )
        val component = Component(
            FakeDebugEnv(env) { _, block ->
                debuggerStarted.await()
                RecordingDebugSession().block()
            },
        )

        component(emptyFlow()).test {
            // within the retry policy's timeout
            delay(30.seconds)
            expectNoEvents()
            assertFalse(initialized)

            debuggerStarted.complete(Unit)

            assertEquals(Initial(currentState = "", commands = emptySet()), awaitItem())
            assertTrue(initialized)
        }
    }

    @Test
    fun `component pauses while debugger is disconnected`() = runTest {
        val messages = Channel<Char>()
        val debuggerBack = CompletableDeferred<Unit>()
        val session = RecordingDebugSession()
        var attempts = 0
        val component = Component(
            FakeDebugEnv(TestEnv()) { _, block ->
                when (++attempts) {
                    1 -> BreaksAfterFirstPacketSession().block()
                    else -> {
                        debuggerBack.await()
                        session.block()
                    }
                }
            },
        )

        component(messages.receiveAsFlow()).test {
            assertEquals(Initial(currentState = "", commands = emptySet()), awaitItem())
            messages.send('a')
            assertEquals(Regular(currentState = "a", commands = emptySet(), previousState = "", message = 'a'), awaitItem())
            // sending 'a' breaks the connection
            delay(1.seconds)

            messages.send('b')
            // within the retry policy's timeout
            delay(30.seconds)
            expectNoEvents()

            debuggerBack.complete(Unit)

            assertEquals(Regular(currentState = "b", commands = emptySet(), previousState = "a", message = 'b'), awaitItem())
            delay(1.seconds)
            assertEquals(
                listOf(
                    // the debugger might have lost what happened before the outage
                    NotifyComponentSynced(
                        protocolVersion = ProtocolVersion,
                        snapshots = listOf(
                            SyncedSnapshot(id = AnySnapshotId, message = null, state = "", commands = emptySet()),
                            SyncedSnapshot(id = AnySnapshotId, message = 'a', state = "a", commands = emptySet()),
                            // 'b' waited for the debugger, then it was handled before the sync request
                            SyncedSnapshot(id = AnySnapshotId, message = 'b', state = "b", commands = emptySet()),
                        ),
                        previewing = null,
                    ),
                ),
                session.packets.map { it.payload.withAnyId() },
            )
        }
    }

    @Test
    fun `messages queued before debugger disconnects wait for it too`() = runTest {
        val connectionBroken = CompletableDeferred<Unit>()
        // a slow resolver holds the component's outputs, so app input queues up meanwhile
        val resolverGate = CompletableDeferred<Unit>()
        var updates = 0
        var attempts = 0
        val env = Env<Char, String, Char>(
            initializer = Initializer(""),
            resolver = { snapshots -> contextOf<CoroutineScope>().launch { snapshots.collect { resolverGate.await() } } },
            updater = { m, _ ->
                updates++
                m.toString().noCommand()
            },
            scope = backgroundScope,
        )
        val component = Component(
            FakeDebugEnv(env) { _, block ->
                if (++attempts == 1) {
                    coroutineScope {
                        launch {
                            connectionBroken.await()
                            error("Connection closed")
                        }
                        RecordingDebugSession().block()
                    }
                } else {
                    awaitCancellation()
                }
            },
        )

        backgroundScope.launch { component(List(500) { i -> Char('a'.code + i) }).collect() }
        delay(1.seconds)
        connectionBroken.complete(Unit)
        delay(1.seconds)
        val updatesWhenDisconnected = updates

        resolverGate.complete(Unit)
        delay(1.seconds)

        assertEquals(updatesWhenDisconnected, updates)
    }

    @Test
    fun `component reconnects to debugger and delivers pending snapshots in order`() = runTest {
        val session = RecordingDebugSession()
        var attempts = 0
        val component = Component(
            FakeDebugEnv(TestEnv()) { _, block ->
                if (++attempts < 3) error("Debug server isn't running yet")
                session.block()
            },
        )

        component('a', 'b').test {
            repeat(3) { awaitItem() }
            // virtual time, lets the background connection go through its backoff
            delay(1.minutes)

            assertEquals(3, attempts)
            assertEquals(
                listOf(
                    NotifyComponentAttached(id = AnySnapshotId, protocolVersion = ProtocolVersion, state = "", commands = emptySet()),
                    NotifyComponentSnapshot(id = AnySnapshotId, message = 'a', oldState = "", newState = "a", commands = emptySet()),
                    NotifyComponentSnapshot(id = AnySnapshotId, message = 'b', oldState = "a", newState = "b", commands = emptySet()),
                ),
                session.packets.map { it.payload.withAnyId() },
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `component fails when debugger stays unreachable`() = runTest {
        val scope = FailureRecordingScope(this)
        val component = Component(FakeDebugEnv(TestEnv(scope)) { _, _ -> error("Debug server isn't running") })

        try {
            scope.launch { component(emptyFlow()).collect() }
            delay(2.minutes)

            val failure = assertIs<IllegalStateException>(scope.failures.singleOrNull())
            assertContains(failure.message.orEmpty(), "http://localhost")
        } finally {
            // otherwise retrying forever keeps the test scheduler busy
            scope.cancel()
        }
    }

    @Test
    fun `retry policy decides when to reconnect and when to give up`() = runTest {
        val scope = FailureRecordingScope(this)
        val retries = mutableListOf<Pair<Int, String?>>()
        val env = FakeDebugEnv(TestEnv(scope)) { _, _ -> error("Debug server isn't running") }
        val policy = RetryPolicy { attempt, cause ->
            retries += attempt to cause?.message
            if (attempt == 3) throw IllegalStateException("Gave up", cause)
            delay(1.seconds)
        }
        val component = Component(env.copy(settings = env.settings.copy(retryPolicy = policy)))

        try {
            scope.launch { component(emptyFlow()).collect() }
            delay(1.minutes)

            assertEquals(listOf(1, 2, 3), retries.map { (attempt, _) -> attempt })
            assertEquals(listOf("Debug server isn't running"), retries.map { (_, cause) -> cause }.distinct())
            val failure = assertIs<IllegalStateException>(scope.failures.singleOrNull())
            assertContains(failure.message.orEmpty(), "http://localhost")
            // coroutines may wrap the failure in a copy of it to recover the stack trace
            assertContains(generateSequence(failure.cause, Throwable::cause).map(Throwable::message).toList(), "Gave up")
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `component fails at once when debugger rejects its protocol version`() = runTest {
        val scope = FailureRecordingScope(this)
        val component = Component(
            FakeDebugEnv(TestEnv(scope)) { _, _ -> throw IncompatibleDebuggerException("Incompatible protocol version") },
        )

        try {
            scope.launch { component(emptyFlow()).collect() }
            // retrying can't help, so there's no waiting for the retry policy's timeout
            delay(1.seconds)

            val failure = assertIs<IllegalStateException>(scope.failures.singleOrNull())
            assertContains(failure.message.orEmpty(), "protocol version")
            assertContains(failure.message.orEmpty(), "http://localhost")
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `component keeps running when debugger reconnects and nothing is pending`() = runTest {
        val scope = FailureRecordingScope(this)
        var attempts = 0
        val component = Component(
            FakeDebugEnv(TestEnv(scope)) { _, block ->
                // the first connection drops once the component attached
                if (++attempts == 1) {
                    withTimeoutOrNull(1.seconds) { RecordingDebugSession().block() }
                } else {
                    RecordingDebugSession().block()
                }
            },
        )

        try {
            scope.launch { component(emptyFlow()).collect() }
            delay(2.minutes)

            assertEquals(emptyList(), scope.failures)
            assertEquals(2, attempts)
        } finally {
            // otherwise the session keeps the test scheduler busy
            scope.cancel()
        }
    }

    @Test
    fun `component fails when debugger connection keeps breaking`() = runTest {
        val scope = FailureRecordingScope(this)
        val component = Component(FakeDebugEnv(TestEnv(scope), BrokenDebugSession()))

        try {
            scope.launch { component(emptyFlow()).collect() }
            delay(2.minutes)

            val failure = assertIs<IllegalStateException>(scope.failures.singleOrNull())
            assertContains(failure.message.orEmpty(), "http://localhost")
        } finally {
            // otherwise retrying forever keeps the test scheduler busy
            scope.cancel()
        }
    }

    @Test
    fun `snapshots queued when the connection breaks are told once`() = runTest {
        val second = RecordingDebugSession()
        var attempts = 0
        val component = Component(
            FakeDebugEnv(TestEnv()) { _, block -> if (++attempts == 1) SlowlyBreakingSession().block() else second.block() },
        )

        component('a', 'b', 'c').test {
            repeat(4) { awaitItem() }
            delay(1.minutes)

            assertEquals(
                listOf(
                    NotifyComponentSynced(
                        protocolVersion = ProtocolVersion,
                        snapshots = listOf(
                            SyncedSnapshot(id = AnySnapshotId, message = null, state = "", commands = emptySet()),
                            SyncedSnapshot(id = AnySnapshotId, message = 'a', state = "a", commands = emptySet()),
                            SyncedSnapshot(id = AnySnapshotId, message = 'b', state = "b", commands = emptySet()),
                            SyncedSnapshot(id = AnySnapshotId, message = 'c', state = "c", commands = emptySet()),
                        ),
                        previewing = null,
                    ),
                ),
                second.packets.map { it.payload.withAnyId() },
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `component tells which snapshot it previews when it connects again`() = runTest {
        val requests = MutableSharedFlow<ClientMessage<Nothing>>()
        val first = BreaksOnPreviewSession(requests)
        val second = RecordingDebugSession()
        var attempts = 0
        val component = Component(FakeDebugEnv(TestEnv()) { _, block -> if (++attempts == 1) first.block() else second.block() })

        component(emptyFlow()).test {
            awaitItem()
            delay(1.seconds)
            val initial = first.packets.single().payload.snapshotId

            requests.emit(JumpTo(initial))
            awaitItem()
            delay(1.minutes)

            assertEquals(
                NotifyComponentSynced(
                    protocolVersion = ProtocolVersion,
                    snapshots = listOf(SyncedSnapshot(id = initial, message = null, state = "", commands = emptySet())),
                    previewing = initial,
                ),
                second.packets.single().payload,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `slow debugger receives every snapshot in order`() = runTest {
        val session = SlowDebugSession()
        val messages = List(100) { i -> Char('a'.code + i) }
        val component = Component(FakeDebugEnv(TestEnv(), session))

        component(messages).test {
            repeat(messages.size + 1) { awaitItem() }
            delay(1.minutes)

            assertEquals(listOf(null) + messages, session.packets.map { (it.payload as? NotifyComponentSnapshot)?.message })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `snapshot that failed to send is part of the history told after reconnect`() = runTest {
        val broken = BrokenDebugSession()
        val session = RecordingDebugSession()
        var attempts = 0
        val component = Component(
            FakeDebugEnv(TestEnv()) { _, block ->
                // the first connection breaks on its first packet
                if (++attempts == 1) broken.block() else session.block()
            },
        )

        component('a').test {
            repeat(2) { awaitItem() }
            delay(1.minutes)

            val synced = assertIs<NotifyComponentSynced<Any?>>(session.packets.first().payload)

            assertEquals(
                listOf(
                    NotifyComponentSynced(
                        protocolVersion = ProtocolVersion,
                        snapshots = listOf(
                            SyncedSnapshot(id = AnySnapshotId, message = null, state = "", commands = emptySet()),
                            // 'a' came while the debugger was away, so it waited for the debugger
                            SyncedSnapshot(id = AnySnapshotId, message = 'a', state = "a", commands = emptySet()),
                        ),
                        previewing = null,
                    ),
                ),
                session.packets.map { it.payload.withAnyId() },
            )
            // it's the same snapshot, so the debugger must see the same id
            assertEquals(broken.attempted.single().payload.snapshotId, synced.snapshots.first().id)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `component connects again when connecting hangs`() = runTest {
        val session = RecordingDebugSession()
        var attempts = 0
        val component = Component(
            FakeDebugEnv(TestEnv()) { _, block ->
                // e.g. the server accepts the connection but never answers the handshake
                if (++attempts == 1) awaitCancellation()
                session.block()
            },
        )

        component(emptyFlow()).test {
            delay(1.minutes)

            assertEquals(Initial(currentState = "", commands = emptySet()), awaitItem())
            assertEquals(2, attempts)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `component reconnects when debugger stops taking packets`() = runTest {
        val second = RecordingDebugSession()
        var attempts = 0
        val component = Component(
            FakeDebugEnv(TestEnv()) { _, block ->
                // the connection stays open, but nothing gets through anymore
                if (++attempts == 1) HangingSession(CompletableDeferred()).block() else second.block()
            },
        )

        component('a').test {
            repeat(2) { awaitItem() }
            delay(1.minutes)

            assertEquals(
                listOf(
                    NotifyComponentSynced(
                        protocolVersion = ProtocolVersion,
                        snapshots = listOf(
                            SyncedSnapshot(id = AnySnapshotId, message = null, state = "", commands = emptySet()),
                            SyncedSnapshot(id = AnySnapshotId, message = 'a', state = "a", commands = emptySet()),
                        ),
                        previewing = null,
                    ),
                ),
                second.packets.map { it.payload.withAnyId() },
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `component catches up when the connection breaks while the outbox is full`() = runTest {
        val connectionBroken = CompletableDeferred<Unit>()
        val second = RecordingDebugSession()
        var attempts = 0
        // more than the outbox holds, the rest wait in the component
        val messages = List(100) { i -> Char('a'.code + i) }
        val component = Component(
            FakeDebugEnv(TestEnv()) { _, block ->
                if (++attempts == 1) HangingSession(connectionBroken).block() else second.block()
            },
        )

        component(messages).test {
            delay(1.seconds)
            connectionBroken.complete(Unit)
            delay(1.minutes)

            // every snapshot exactly once and in order, either in the sync or after it
            assertEquals(
                listOf(null) + messages,
                second.packets.flatMap { packet ->
                    when (val payload = packet.payload) {
                        is NotifyComponentSynced -> payload.snapshots.map { snapshot -> snapshot.message }
                        is NotifyComponentSnapshot -> listOf(payload.message)
                        else -> emptyList()
                    }
                },
            )
            cancelAndIgnoreRemainingEvents()
        }
    }
}

private fun TestScope.TestEnv(
    scope: CoroutineScope = backgroundScope,
) = Env<Char, String, Char>(
    initializer = Initializer(""),
    resolver = { snapshots -> contextOf<CoroutineScope>().launch { snapshots.collect() } },
    updater = { m, _ -> m.toString().noCommand() },
    scope = scope,
)

// a root scope on the test scheduler that records failures instead of failing the test
private class FailureRecordingScope(
    testScope: TestScope,
) : CoroutineScope {
    val failures = mutableListOf<Throwable>()

    override val coroutineContext =
        StandardTestDispatcher(testScope.testScheduler) + SupervisorJob() + CoroutineExceptionHandler { _, th -> failures += th }
}

private class SlowDebugSession : DebugSession<Any?> {

    override val requests = emptyFlow<ClientMessage<Nothing>>()

    private val _packets = mutableListOf<NotifyServer<Any?>>()
    val packets: List<NotifyServer<Any?>> = _packets

    override suspend fun invoke(
        packet: NotifyServer<Any?>,
    ) {
        delay(10.milliseconds)
        _packets += packet
    }
}

private class BreaksAfterFirstPacketSession : DebugSession<Any?> {

    override val requests = emptyFlow<ClientMessage<Nothing>>()

    private var sent = 0

    override suspend fun invoke(
        packet: NotifyServer<Any?>,
    ) {
        check(++sent == 1) { "Connection closed" }
    }
}

private class BrokenDebugSession : DebugSession<Any?> {

    override val requests = emptyFlow<ClientMessage<Nothing>>()
    private val _attempted = mutableListOf<NotifyServer<Any?>>()
    val attempted: List<NotifyServer<Any?>> = _attempted

    override suspend fun invoke(
        packet: NotifyServer<Any?>,
    ) {
        _attempted += packet
        throw IllegalStateException("Connection closed")
    }
}

// the connection breaks once the component tells it previews a snapshot
private class BreaksOnPreviewSession(
    override val requests: Flow<ClientMessage<Nothing>>,
) : DebugSession<Any?> {

    private val _packets = mutableListOf<NotifyServer<Any?>>()
    val packets: List<NotifyServer<Any?>> = _packets

    override suspend fun invoke(
        packet: NotifyServer<Any?>,
    ) {
        check(packet.payload !is NotifyCursorMoved) { "Connection closed" }
        _packets += packet
    }
}

// delivers slowly and breaks on the second packet, so later snapshots are still queued by then
private class SlowlyBreakingSession : DebugSession<Any?> {

    override val requests = emptyFlow<ClientMessage<Nothing>>()

    private var sent = 0

    override suspend fun invoke(
        packet: NotifyServer<Any?>,
    ) {
        delay(10.milliseconds)
        check(++sent == 1) { "Connection closed" }
    }
}

private class HangingSession(
    private val connectionBroken: CompletableDeferred<Unit>,
) : DebugSession<Any?> {

    override val requests = emptyFlow<ClientMessage<Nothing>>()

    override suspend fun invoke(
        packet: NotifyServer<Any?>,
    ) {
        connectionBroken.await()
        error("Connection closed")
    }
}
