/*
 * MIT License
 *
 * Copyright (c) 2026. Maksym Oliinyk.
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

@file:Suppress("FunctionName", "KDocUnresolvedReference")

package io.github.xlopec.tea.time.travel.component

import io.github.xlopec.tea.core.Component
import io.github.xlopec.tea.core.Env
import io.github.xlopec.tea.core.Initial
import io.github.xlopec.tea.core.Initializer
import io.github.xlopec.tea.core.Regular
import io.github.xlopec.tea.core.Resolver
import io.github.xlopec.tea.core.ShareOptions
import io.github.xlopec.tea.core.ShareStateWhileSubscribed
import io.github.xlopec.tea.core.Snapshot
import io.github.xlopec.tea.core.Updater
import io.github.xlopec.tea.core.attachMessageCollector
import io.github.xlopec.tea.core.computeSnapshots
import io.github.xlopec.tea.core.initial
import io.github.xlopec.tea.time.travel.component.internal.mergeWith
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import io.github.xlopec.tea.time.travel.protocol.JsonSerializer
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentAttached
import io.github.xlopec.tea.time.travel.protocol.NotifyComponentSnapshot
import io.github.xlopec.tea.time.travel.protocol.NotifyServer
import io.github.xlopec.tea.time.travel.session.DebugSession
import io.github.xlopec.tea.time.travel.session.HttpClient
import io.github.xlopec.tea.time.travel.session.Localhost
import io.github.xlopec.tea.time.travel.session.SessionFactory
import io.github.xlopec.tea.time.travel.session.session
import io.ktor.http.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.Channel.Factory.RENDEZVOUS
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlin.uuid.Uuid

/**
 * Creates a new debuggable [component][Component].
 *
 * @param M message type
 * @param S state type
 * @param C command type
 * @param J serialized message type
 * @param id component identifier
 * @param initializer initializer that provides initial values
 * @param resolver resolver that resolves messages to commands and performs side effects
 * @param updater updater that computes new states and commands to be executed
 * @param scope scope in which the sharing coroutine is started
 * @param url URL used to connect to the debug server
 * @param jsonSerializer JSON serializer
 * @param sessionFactory a function that for given server settings creates a new connection
 * to a debug server
 * @param shareOptions sharing options, see [shareIn][kotlinx.coroutines.flow.shareIn] for more info
 * @return new debuggable component
 */
public inline fun <reified M : Any, reified S : Any, reified C, J> Component(
    id: ComponentId,
    noinline initializer: Initializer<S, C>,
    noinline resolver: Resolver<M, S, C>,
    noinline updater: Updater<M, S, C>,
    scope: CoroutineScope,
    // todo: group to reduce number of arguments
    url: Url = Localhost,
    jsonSerializer: JsonSerializer<J>,
    noinline sessionFactory: SessionFactory<M, S, J> = { settings, block -> HttpClient.session(settings, block) },
    noinline shareOptions: ShareOptions<Snapshot<M, S, C>> = ShareStateWhileSubscribed(),
): Component<M, S, C> =
    Component(
        DebugEnv(
            Env(initializer, resolver, updater, scope, shareOptions),
            Settings(id, jsonSerializer, url, sessionFactory),
        ),
    )

/**
 * Creates a new component using the preconfigured debug environment.
 *
 * @param M message type
 * @param S state type
 * @param C command type
 * @param J serialized message type
 * @param debugEnv environment to be used
 * @return new debuggable component
 */
public fun <M, S, C, J> Component(
    debugEnv: DebugEnv<M, S, C, J>,
): Component<M, S, C> = with(debugEnv.env) {

    val input = Channel<M>(RENDEZVOUS)
    val upstream = shareOptions(scope, debugEnv.computeSnapshots(input))

    context(input::send, scope) { resolver(upstream) }

    return { messages -> upstream.attachMessageCollector(messages, input::send) }
}

private fun <M, S, C, J> DebugEnv<M, S, C, J>.computeSnapshots(
    input: Channel<M>,
): Flow<Snapshot<M, S, C>> =
    channelFlow {
        val session = connect(settings)
        // a slow debugger must not hold component updates.
        // ponytail: drops the oldest snapshots when the debugger can't keep up, the plugin then misses them
        val outbox = Channel<Snapshot<M, S, C>>(OutboxCapacity, BufferOverflow.DROP_OLDEST)

        if (session != null) {
            launch { for (snapshot in outbox) session.notifyServerOrIgnore(this@computeSnapshots, snapshot) }
        }

        env.computeSnapshots(
            mergeInitialSnapshots(session?.states ?: emptyFlow()),
            input.receiveAsFlow().mergeWith(session?.messages ?: emptyFlow()),
        ).onEach { snapshot -> if (session != null) outbox.trySend(snapshot) }
            .collect(::send)
    }

private const val OutboxCapacity = 64

private fun <M, S, C, J> DebugEnv<M, S, C, J>.mergeInitialSnapshots(
    debugStates: Flow<S>,
) = env.initial().mergeWith(debugStates.toInitialSnapshots())

// Connects before the first snapshot is computed, so the debug server doesn't miss it. The session lives as long as
// the receiver scope. Without a session the component works as a regular one.
// ponytail: no reconnection yet, a component that lost or never got its session stays without debugger
private suspend fun <M, S, J> CoroutineScope.connect(
    settings: Settings<M, S, J>,
): DebugSession<M, S, J>? {
    val session = CompletableDeferred<DebugSession<M, S, J>?>()

    launch {
        try {
            settings.sessionFactory(settings) {
                session.complete(this)
                awaitCancellation()
            }
        } catch (ignored: Throwable) {
            currentCoroutineContext().ensureActive()
        } finally {
            session.complete(null)
        }
    }

    return session.await()
}

private fun <S> Flow<S>.toInitialSnapshots(): Flow<Initial<S, Nothing>> =
    // TODO what if we want to start from Regular snapshot?
    map { s -> Initial(s, setOf()) }

private suspend fun <M, S, C, J> DebugSession<M, S, J>.notifyServerOrIgnore(
    env: DebugEnv<M, S, C, J>,
    snapshot: Snapshot<M, S, C>,
) {
    try {
        notifyServer(env, snapshot)
    } catch (ignored: Throwable) {
        // a broken connection may surface as a cancellation, only our own cancellation must propagate
        currentCoroutineContext().ensureActive()
    }
}

/**
 * Notifies server about state changes
 */
// TODO context(DebugSession<M, S, J>, DebugEnv<M, S, C, J>)
private suspend fun <M, S, C, J> DebugSession<M, S, J>.notifyServer(
    env: DebugEnv<M, S, C, J>,
    snapshot: Snapshot<M, S, C>,
) = with(env.settings) {
    invoke(NotifyServer(Uuid.random(), id, serializer.toServerMessage(snapshot)))
}

private fun <M, S, C, J> JsonSerializer<J>.toServerMessage(
    snapshot: Snapshot<M, S, C>,
) = when (snapshot) {
    is Initial -> NotifyComponentAttached(toJsonTree(snapshot.currentState), toCommandsSet(snapshot.commands))
    is Regular -> NotifyComponentSnapshot(
        toJsonTree(snapshot.message),
        toJsonTree(snapshot.previousState),
        toJsonTree(snapshot.currentState),
        toCommandsSet(snapshot.commands),
    )
}

private fun <C, J> JsonSerializer<J>.toCommandsSet(
    s: Set<C>,
): Set<J> = s.mapTo(HashSet(s.size), ::toJsonTree)
