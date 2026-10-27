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
import io.github.xlopec.tea.core.Resolver
import io.github.xlopec.tea.core.ShareOptions
import io.github.xlopec.tea.core.ShareStateWhileSubscribed
import io.github.xlopec.tea.core.Snapshot
import io.github.xlopec.tea.core.Updater
import io.github.xlopec.tea.core.attachMessageCollector
import io.github.xlopec.tea.core.initial
import io.github.xlopec.tea.core.nextSnapshot
import io.github.xlopec.tea.time.travel.component.internal.History
import io.github.xlopec.tea.time.travel.component.internal.WhileSubscribedOrPaused
import io.github.xlopec.tea.time.travel.component.internal.launchDebugConnection
import io.github.xlopec.tea.time.travel.component.internal.toServerMessage
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import io.github.xlopec.tea.time.travel.protocol.JsonSerializer
import io.github.xlopec.tea.time.travel.protocol.NotifyCursorMoved
import io.github.xlopec.tea.time.travel.protocol.NotifyResumed
import io.github.xlopec.tea.time.travel.protocol.ServerMessage
import io.github.xlopec.tea.time.travel.protocol.SnapshotId
import io.github.xlopec.tea.time.travel.session.DebugSession
import io.github.xlopec.tea.time.travel.session.HttpClient
import io.github.xlopec.tea.time.travel.session.Localhost
import io.github.xlopec.tea.time.travel.session.SessionFactory
import io.github.xlopec.tea.time.travel.session.session
import io.ktor.http.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.Channel.Factory.RENDEZVOUS
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.receiveAsFlow
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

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

    // the debugger treats app input and messages from effects differently, so they come through separate channels
    val appInput = Channel<M>(RENDEZVOUS)
    val effectInput = Channel<M>(RENDEZVOUS)
    // replacing the resolver bumps its generation, sharing keeps going until the new resolver subscribes
    val resolverGeneration = MutableStateFlow(0)
    val isReplacingResolver = MutableStateFlow(false)
    // the resolver follows the live timeline while the app follows what the debugger shows, so outputs are shared here
    // and the share options apply to what the app sees
    val outputs = debugEnv.computeSnapshots(appInput, effectInput)
        .shareIn(scope, WhileSubscribedOrPaused(isReplacingResolver), replay = 1)
    val shown = shareOptions(scope, outputs.mapNotNull { output -> output.shown })
    val live = outputs.onSubscription { isReplacingResolver.value = false }.mapNotNull { output -> output.live }

    // every generation of the resolver gets its own scope, so replacing it cancels the effects it launched.
    // The scope is a supervisor, one failed effect doesn't take the others down
    scope.launch(start = CoroutineStart.UNDISPATCHED) {
        resolverGeneration.collectLatest {
            val context = currentCoroutineContext()

            context(effectInput::send, CoroutineScope(context + SupervisorJob(context.job))) { resolver(live) }
            awaitCancellation()
        }
    }

    return { messages -> shown.attachMessageCollector(messages, appInput::send) }
}

// a live snapshot belongs to the timeline effects run on, a shown one is what the app renders, they differ while
// the debugger previews a past snapshot
private data class Output<out M, out S, out C>(
    val live: Snapshot<M, S, C>?,
    val shown: Snapshot<M, S, C>?,
)

private fun <M, S, C, J> DebugEnv<M, S, C, J>.computeSnapshots(
    appInput: Channel<M>,
    effectInput: Channel<M>,
): Flow<Output<M, S, C>> =
    channelFlow {
        // keeps messages until they're sent, the debugger must see every one of them, so a full outbox suspends updates
        val outbox = Channel<ServerMessage<J>>(OutboxCapacity)
        // ponytail: fixed capacity, the same as the plugin keeps by default; make it a setting when someone needs more
        val history = History<Snapshot<M, S, C>>(HistoryCapacity)
        val sessions = MutableStateFlow<DebugSession<M, S, J>?>(null)

        launchDebugConnection(this@computeSnapshots, outbox, sessions)
        // a debuggable component is in sync with the debugger from the very beginning, initializer included,
        // and it pauses while the debugger is away
        sessions.awaitSession()

        var isPreviewing = false

        suspend fun record(
            snapshot: Snapshot<M, S, C>,
        ) {
            val id = SnapshotId(Uuid.random())

            history.append(id, snapshot)
            outbox.send(settings.serializer.toServerMessage(id, snapshot))
            send(Output(live = snapshot, shown = snapshot.takeUnless { isPreviewing }))
        }

        // shows a past snapshot to the app while the live timeline goes on, its commands were executed already
        suspend fun preview(
            id: SnapshotId,
        ) {
            val entry = history[id] ?: return

            isPreviewing = true
            outbox.send(NotifyCursorMoved(id))
            send(Output(live = null, shown = Initial(entry.value.currentState, setOf())))
        }

        suspend fun resume() {
            val head = requireNotNull(history.cursor)

            isPreviewing = false
            outbox.send(NotifyResumed(head.id))
            send(Output(live = null, shown = Initial(head.value.currentState, setOf())))
        }

        // snapshots are computed one by one whatever their source is, so debugger events can't race app messages
        record(env.initial().first())

        merge(
            appInput.receiveAsFlow().onEach { sessions.awaitSession() }.map(::AppMessageEvent),
            effectInput.receiveAsFlow().onEach { sessions.awaitSession() }.map(::MessageEvent),
            sessions.follow { session -> session.messages }.map(::MessageEvent),
            sessions.follow { session -> session.states }.map(::StateEvent),
            sessions.follow { session -> session.jumps }.map(::JumpEvent),
            sessions.follow { session -> session.resumes }.map { ResumeEvent },
        ).collect { event ->
            val current = requireNotNull(history.cursor).value

            when (event) {
                // the app shows a past snapshot while previewing, its input doesn't relate to the live timeline
                is AppMessageEvent -> if (!isPreviewing) record(env.nextSnapshot(current, event.message))
                is MessageEvent -> record(env.nextSnapshot(current, event.message))
                is StateEvent -> record(Initial(event.state, setOf()))
                is JumpEvent -> preview(event.id)
                ResumeEvent -> if (isPreviewing) resume()
            }
        }
    }

private const val OutboxCapacity = 64
private const val HistoryCapacity = 200

private sealed interface Event<out M, out S>

private data class AppMessageEvent<out M>(
    val message: M,
) : Event<M, Nothing>

private data class MessageEvent<out M>(
    val message: M,
) : Event<M, Nothing>

private data class StateEvent<out S>(
    val state: S,
) : Event<Nothing, S>

private data class JumpEvent(
    val id: SnapshotId,
) : Event<Nothing, Nothing>

private data object ResumeEvent : Event<Nothing, Nothing>

private suspend fun <M, S, J> StateFlow<DebugSession<M, S, J>?>.awaitSession() {
    first { session -> session != null }
}

// emits what the current session emits, nothing while there's no session
private fun <M, S, J, T> StateFlow<DebugSession<M, S, J>?>.follow(
    select: (DebugSession<M, S, J>) -> Flow<T>,
): Flow<T> = flatMapLatest { session -> session?.let(select) ?: emptyFlow() }
