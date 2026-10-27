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

package io.github.xlopec.tea.time.travel.session

import io.github.xlopec.tea.time.travel.component.Settings
import io.github.xlopec.tea.time.travel.protocol.ApplyMessage
import io.github.xlopec.tea.time.travel.protocol.ApplyState
import io.github.xlopec.tea.time.travel.protocol.ClientMessage
import io.github.xlopec.tea.time.travel.protocol.JsonSerializer
import io.github.xlopec.tea.time.travel.protocol.JumpTo
import io.github.xlopec.tea.time.travel.protocol.NotifyClient
import io.github.xlopec.tea.time.travel.protocol.NotifyServer
import io.github.xlopec.tea.time.travel.protocol.ReplayMessage
import io.github.xlopec.tea.time.travel.protocol.RestartFrom
import io.github.xlopec.tea.time.travel.protocol.Resume
import io.github.xlopec.tea.time.travel.protocol.SnapshotId
import io.ktor.websocket.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.shareIn
import kotlin.reflect.KClass

@PublishedApi
internal class DebugWebSocketSession<M : Any, S : Any, J>(
    private val mClass: KClass<M>,
    private val sClass: KClass<S>,
    private val settings: Settings<M, S, J>,
    socketSession: WebSocketSession,
) : DebugSession<M, S, J>, WebSocketSession by socketSession {

    private val requests: Flow<ClientMessage<J>> = incomingPackets(settings).map { packet -> packet.message }

    override val messages: Flow<M> = requests.mapNotNull { request ->
        if (request is ApplyMessage) settings.serializer.fromJsonTree(request.message, mClass) else null
    }

    override val states: Flow<S> = requests.mapNotNull { request ->
        if (request is ApplyState) settings.serializer.fromJsonTree(request.state, sClass) else null
    }

    override val jumps: Flow<SnapshotId> = requests.mapNotNull { request -> (request as? JumpTo)?.id }

    override val resumes: Flow<Unit> = requests.mapNotNull { request -> if (request == Resume) Unit else null }

    override val restarts: Flow<RestartFrom> = requests.mapNotNull { request -> request as? RestartFrom }

    override val replays: Flow<SnapshotId> = requests.mapNotNull { request -> (request as? ReplayMessage)?.id }

    override suspend fun invoke(packet: NotifyServer<J>) =
        send(settings.serializer.toJson(packet))
}

private fun <M, S, J> WebSocketSession.incomingPackets(
    settings: Settings<M, S, J>,
): Flow<NotifyClient<J>> =
    incoming.receiveAsFlow().shareIn(this, SharingStarted.Lazily)
        .filterIsInstance<Frame.Text>()
        .map { frame -> frame.readText() }
        .map { json -> settings.serializer.asNotifyClientPacket(json) }
        .filter { packet -> packet.component == settings.id }

@Suppress("UNCHECKED_CAST")
private fun <J> JsonSerializer<J>.asNotifyClientPacket(
    json: String,
) = fromJson(json, NotifyClient::class) as NotifyClient<J>
