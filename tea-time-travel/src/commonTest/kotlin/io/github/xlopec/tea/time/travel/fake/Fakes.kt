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

@file:Suppress("TestFunctionName")

package io.github.xlopec.tea.time.travel.fake

import io.github.xlopec.tea.core.Env
import io.github.xlopec.tea.time.travel.component.DebugEnv
import io.github.xlopec.tea.time.travel.component.Settings
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import io.github.xlopec.tea.time.travel.protocol.JsonSerializer
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentAttached
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSnapshot
import io.github.xlopec.tea.time.travel.protocol.NotifyCursorMoved
import io.github.xlopec.tea.time.travel.protocol.NotifyRestarted
import io.github.xlopec.tea.time.travel.protocol.NotifyResumed
import io.github.xlopec.tea.time.travel.protocol.NotifyServer
import io.github.xlopec.tea.time.travel.protocol.ServerMessage
import io.github.xlopec.tea.time.travel.protocol.SnapshotId
import io.github.xlopec.tea.time.travel.session.DebugSession
import io.github.xlopec.tea.time.travel.session.SessionFactory
import io.ktor.http.Url
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.reflect.KClass
import kotlin.uuid.Uuid

val FakeComponentId = ComponentId("fake")

// snapshot ids are random, tests compare packets with this id instead
val AnySnapshotId = SnapshotId(Uuid.NIL)

fun ServerMessage<Any?>.withAnyId(): ServerMessage<Any?> = when (this) {
    is NotifyComponentAttached -> copy(id = AnySnapshotId)
    is NotifyComponentSnapshot -> copy(id = AnySnapshotId)
    is NotifyCursorMoved -> copy(id = AnySnapshotId)
    is NotifyResumed -> copy(id = AnySnapshotId)
    is NotifyRestarted -> copy(id = AnySnapshotId)
}

val ServerMessage<*>.snapshotId: SnapshotId
    get() = when (this) {
        is NotifyComponentAttached -> id
        is NotifyComponentSnapshot -> id
        is NotifyCursorMoved -> id
        is NotifyResumed -> id
        is NotifyRestarted -> id
    }

// values are their own json trees, so tests can run on every target without a json library
object IdentitySerializer : JsonSerializer<Any?> {

    override fun <T> toJsonTree(
        any: T,
    ): Any? = any

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> fromJsonTree(
        json: Any?,
        cl: KClass<T>,
    ): T = json as T

    override fun <T> toJson(
        any: T,
    ): String = error("Components don't encode packets to strings, sessions do")

    override fun <T : Any> fromJson(
        json: String,
        cl: KClass<T>,
    ): T = error("Components don't decode packets from strings, sessions do")
}

class RecordingDebugSession<M, S>(
    override val messages: Flow<M> = emptyFlow(),
    override val states: Flow<S> = emptyFlow(),
    override val jumps: Flow<SnapshotId> = emptyFlow(),
    override val resumes: Flow<Unit> = emptyFlow(),
) : DebugSession<M, S, Any?> {

    private val _packets = mutableListOf<NotifyServer<Any?>>()

    val packets: List<NotifyServer<Any?>> = _packets

    override suspend fun invoke(
        packet: NotifyServer<Any?>,
    ) {
        _packets += packet
    }
}

fun <M, S, C> FakeDebugEnv(
    env: Env<M, S, C>,
    session: DebugSession<M, S, Any?>,
) = FakeDebugEnv(env) { _, block -> session.block() }

fun <M, S, C> FakeDebugEnv(
    env: Env<M, S, C>,
    sessionFactory: SessionFactory<M, S, Any?>,
) = DebugEnv(
    env = env,
    settings = Settings(
        id = FakeComponentId,
        serializer = IdentitySerializer,
        url = Url("http://localhost"),
        sessionFactory = sessionFactory,
    ),
)
