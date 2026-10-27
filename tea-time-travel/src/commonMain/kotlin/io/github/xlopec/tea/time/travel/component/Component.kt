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
import io.github.xlopec.tea.core.Initializer
import io.github.xlopec.tea.core.Resolver
import io.github.xlopec.tea.core.ShareOptions
import io.github.xlopec.tea.core.ShareStateWhileSubscribed
import io.github.xlopec.tea.core.Sink
import io.github.xlopec.tea.core.Snapshot
import io.github.xlopec.tea.core.Updater
import io.github.xlopec.tea.core.attachMessageCollector
import io.github.xlopec.tea.core.initial
import io.github.xlopec.tea.time.travel.component.internal.DebugTimeline
import io.github.xlopec.tea.time.travel.component.internal.EffectMessage
import io.github.xlopec.tea.time.travel.component.internal.History
import io.github.xlopec.tea.time.travel.component.internal.Output
import io.github.xlopec.tea.time.travel.component.internal.ValueCodec
import io.github.xlopec.tea.time.travel.component.internal.WhileSubscribedOrPaused
import io.github.xlopec.tea.time.travel.component.internal.asEncoders
import io.github.xlopec.tea.time.travel.component.internal.asValueCodec
import io.github.xlopec.tea.time.travel.component.internal.launchDebugConnection
import io.github.xlopec.tea.time.travel.component.internal.liveFor
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import io.github.xlopec.tea.time.travel.protocol.JsonSerializer
import io.github.xlopec.tea.time.travel.protocol.ServerMessage
import io.github.xlopec.tea.time.travel.session.DebugSession
import io.github.xlopec.tea.time.travel.session.HttpClient
import io.github.xlopec.tea.time.travel.session.KotlinxPackets
import io.github.xlopec.tea.time.travel.session.Localhost
import io.github.xlopec.tea.time.travel.session.SessionFactory
import io.github.xlopec.tea.time.travel.session.session
import io.ktor.http.*
import kotlinx.coroutines.CompletableDeferred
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
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement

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
@Deprecated("Gson support is going away, use the overload taking serializers")
public fun <M, S, C, J> Component(
    id: ComponentId,
    initializer: Initializer<S, C>,
    resolver: Resolver<M, S, C>,
    updater: Updater<M, S, C>,
    scope: CoroutineScope,
    // todo: group to reduce number of arguments
    url: Url = Localhost,
    jsonSerializer: JsonSerializer<J>,
    sessionFactory: SessionFactory<J> = { settings, block -> HttpClient.session(settings, block) },
    shareOptions: ShareOptions<Snapshot<M, S, C>> = ShareStateWhileSubscribed(),
): Component<M, S, C> =
    Component(
        DebugEnv(
            Env(initializer, resolver, updater, scope, shareOptions),
            Settings(id, jsonSerializer, url, sessionFactory),
        ),
    )

/**
 * Creates a new debuggable [component][Component] that shows the debugger its messages, states and commands encoded with
 * kotlinx.serialization.
 *
 * @param M message type
 * @param S state type
 * @param C command type
 * @param id component identifier
 * @param initializer initializer that provides initial values
 * @param resolver resolver that resolves messages to commands and performs side effects
 * @param updater updater that computes new states and commands to be executed
 * @param scope scope in which the sharing coroutine is started
 * @param url URL used to connect to the debug server
 * @param serializers serializers of messages, states and commands
 * @param sessionFactory a function that for given server settings creates a new connection
 * to a debug server
 * @param shareOptions sharing options, see [shareIn][kotlinx.coroutines.flow.shareIn] for more info
 * @return new debuggable component
 */
public fun <M, S, C> Component(
    id: ComponentId,
    initializer: Initializer<S, C>,
    resolver: Resolver<M, S, C>,
    updater: Updater<M, S, C>,
    scope: CoroutineScope,
    url: Url = Localhost,
    serializers: Serializers<M, S, C>,
    sessionFactory: SessionFactory<JsonElement> = { settings, block -> HttpClient.session(settings, block) },
    shareOptions: ShareOptions<Snapshot<M, S, C>> = ShareStateWhileSubscribed(),
): Component<M, S, C> =
    Component(id, initializer, resolver, updater, scope, url, serializers.asEncoders(), sessionFactory, shareOptions)

/**
 * Creates a new debuggable [component][Component] that shows the debugger its messages, states and commands encoded
 * by [encoders].
 *
 * @param M message type
 * @param S state type
 * @param C command type
 * @param id component identifier
 * @param initializer initializer that provides initial values
 * @param resolver resolver that resolves messages to commands and performs side effects
 * @param updater updater that computes new states and commands to be executed
 * @param scope scope in which the sharing coroutine is started
 * @param url URL used to connect to the debug server
 * @param encoders encoders of messages, states and commands
 * @param sessionFactory a function that for given server settings creates a new connection
 * to a debug server
 * @param shareOptions sharing options, see [shareIn][kotlinx.coroutines.flow.shareIn] for more info
 * @return new debuggable component
 */
public fun <M, S, C> Component(
    id: ComponentId,
    initializer: Initializer<S, C>,
    resolver: Resolver<M, S, C>,
    updater: Updater<M, S, C>,
    scope: CoroutineScope,
    url: Url = Localhost,
    encoders: Encoders<M, S, C>,
    sessionFactory: SessionFactory<JsonElement> = { settings, block -> HttpClient.session(settings, block) },
    shareOptions: ShareOptions<Snapshot<M, S, C>> = ShareStateWhileSubscribed(),
): Component<M, S, C> =
    Component(
        DebugEnv(
            Env(initializer, resolver, updater, scope, shareOptions),
            Settings(id, KotlinxPackets, url, sessionFactory),
        ),
        encoders.asValueCodec(),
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
): Component<M, S, C> = Component(debugEnv, debugEnv.settings.serializer.asValueCodec())

internal fun <M, S, C, J> Component(
    debugEnv: DebugEnv<M, S, C, J>,
    values: ValueCodec<M, S, C, J>,
): Component<M, S, C> = with(debugEnv.env) {

    // the debugger treats app input and messages from effects differently, so they come through separate channels
    val appInput = Channel<M>(RENDEZVOUS)
    val effectInput = Channel<EffectMessage<M>>(RENDEZVOUS)
    // restarting from a past snapshot replaces the resolver. A generation of it sees only its own outputs and its
    // effects count only while it's the current one. Sharing keeps going until the new resolver subscribes
    val resolverGeneration = MutableStateFlow(0)
    val isReplacingResolver = MutableStateFlow(false)
    // the resolver follows the live timeline while the app follows what the debugger shows, so outputs are shared here
    // and the share options apply to what the app sees
    val outputs = debugEnv.computeSnapshots(values, appInput, effectInput) { generation ->
        isReplacingResolver.value = true
        resolverGeneration.value = generation
    }.shareIn(scope, WhileSubscribedOrPaused(isReplacingResolver), replay = 1)
    val shown = shareOptions(scope, outputs.mapNotNull { output -> output.shown })

    // every generation of the resolver gets its own scope, so replacing it cancels the effects it launched.
    // The scope is a supervisor, one failed effect doesn't take the others down
    scope.launch(start = CoroutineStart.UNDISPATCHED) {
        resolverGeneration.collectLatest { generation ->
            val context = currentCoroutineContext()
            val sink: Sink<M> = { message -> effectInput.send(EffectMessage(generation, message)) }
            val live = outputs.onSubscription { isReplacingResolver.value = false }.liveFor(generation)

            context(sink, CoroutineScope(context + SupervisorJob(context.job))) { resolver(live) }
            awaitCancellation()
        }
    }

    return { messages -> shown.attachMessageCollector(messages, appInput::send) }
}

private fun <M, S, C, J> DebugEnv<M, S, C, J>.computeSnapshots(
    values: ValueCodec<M, S, C, J>,
    appInput: Channel<M>,
    effectInput: Channel<EffectMessage<M>>,
    replaceResolver: (generation: Int) -> Unit,
): Flow<Output<M, S, C>> =
    channelFlow {
        // keeps messages until they're sent, the debugger must see every one of them, so a full outbox suspends updates
        val outbox = Channel<ServerMessage<J>>(OutboxCapacity)
        // ponytail: fixed capacity, the same as the plugin keeps by default; make it a setting when someone needs more
        val history = History<Snapshot<M, S, C>>(HistoryCapacity)
        val sessions = MutableStateFlow<DebugSession<J>?>(null)
        val timeline = DebugTimeline(env, values, history, outbox, channel, replaceResolver)
        // the connection asks for the whole history when it connects again
        val syncs = Channel<CompletableDeferred<ServerMessage<J>>>()

        launchDebugConnection(this@computeSnapshots, outbox, sessions) {
            CompletableDeferred<ServerMessage<J>>().also { request -> syncs.send(request) }.await()
        }
        // a debuggable component is in sync with the debugger from the very beginning, initializer included,
        // and it pauses while the debugger is away
        sessions.awaitSession()
        timeline.record(env.initial().first())

        // events are handled one by one whatever their source is, so debugger events can't race app messages
        merge<suspend () -> Unit>(
            appInput.receiveAsFlow().onEach { sessions.awaitSession() }.map { m -> { timeline.onAppMessage(m) } },
            effectInput.receiveAsFlow().onEach { sessions.awaitSession() }.map { e -> { timeline.onEffectMessage(e) } },
            sessions.follow { session -> session.jumps }.map { id -> { timeline.preview(id) } },
            sessions.follow { session -> session.resumes }.map { { timeline.resume() } },
            sessions.follow { session -> session.restarts }.map { request -> { timeline.restartFrom(request) } },
            sessions.follow { session -> session.replays }.map { id -> { timeline.replay(id) } },
            syncs.receiveAsFlow().map { request -> { request.complete(timeline.sync()) } },
        ).collect { handle -> handle() }
    }

private const val OutboxCapacity = 64
private const val HistoryCapacity = 200

private suspend fun <J> StateFlow<DebugSession<J>?>.awaitSession() {
    first { session -> session != null }
}

// emits what the current session emits, nothing while there's no session
private fun <J, T> StateFlow<DebugSession<J>?>.follow(
    select: (DebugSession<J>) -> Flow<T>,
): Flow<T> = flatMapLatest { session -> session?.let(select) ?: emptyFlow() }
