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

@file:Suppress("FunctionName")

package io.github.xlopec.tea.time.travel.session

import io.github.xlopec.tea.time.travel.component.Settings
import io.ktor.client.*
import io.ktor.client.plugins.websocket.*
import io.ktor.http.*
import io.ktor.http.HttpMethod.Companion.Get
import io.ktor.websocket.CloseReason
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.serialization.json.JsonElement

/**
 * A function that for given server settings creates a new connection
 * to a debug server.
 *
 * @param J JSON tree type
 */
public typealias SessionFactory<J> = suspend (
    settings: Settings<J>,
    session: suspend DebugSession<J>.() -> Unit,
) -> Unit

/**
 * Creates a new web socket session using the supplied settings.
 *
 * @receiver configured [HttpClient] instance. The **WebSockets** feature must be installed and configured for the HTTP client.
 * @param settings server settings
 * @param block lambda to interact with [session][DebugSession]
 * @param J JSON tree type
 */
public suspend fun HttpClient.session(
    settings: Settings<JsonElement>,
    block: suspend DebugSession<JsonElement>.() -> Unit,
) { // todo add timeout
    ws(
        method = Get,
        host = settings.url.host,
        port = settings.url.port,
    ) {
        untilClosed(DebugWebSocketSession(settings, this)) { block() }
    }
}

// waiting for something to send doesn't notice the debugger closed the connection, so the session ends with it
internal suspend fun <J> DefaultClientWebSocketSession.untilClosed(
    session: DebugSession<J>,
    block: suspend DebugSession<J>.() -> Unit,
): Unit = coroutineScope {
    val work = async { session.block() }

    select {
        work.onAwait { }
        closeReason.onAwait { reason ->
            work.cancel()
            throw reason.toFailure()
        }
    }
}

// the debugger rejects a client talking another protocol version by closing the connection this way
internal fun CloseReason?.toFailure(): Exception =
    if (this?.knownReason == CloseReason.Codes.VIOLATED_POLICY) {
        IncompatibleDebuggerException(message)
    } else {
        IllegalStateException("The time travel debugger closed the connection, $this")
    }

// retrying can't fix it, only updating the library or the plugin can
internal class IncompatibleDebuggerException(
    message: String,
) : IllegalStateException(message)

internal val HttpClient: HttpClient by lazy { HttpClient { install(WebSockets) } }

internal val Localhost: Url by lazy { Url("http://localhost:8080") }
