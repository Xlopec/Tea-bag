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

package io.github.xlopec.tea.time.travel.component

import io.github.xlopec.tea.core.Env
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import io.github.xlopec.tea.time.travel.protocol.JsonSerializer
import io.github.xlopec.tea.time.travel.session.DebugSession
import io.github.xlopec.tea.time.travel.session.SessionFactory
import io.ktor.http.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * The same as [environment][Env] but with extra settings.
 *
 * @param env see [environment][Env]
 * @param settings server settings to use
 * @param M message type
 * @param S state type
 * @param C command type
 * @param J JSON tree type
 */
public data class DebugEnv<M, S, C, J>(
    val env: Env<M, S, C>,
    val settings: Settings<M, S, J>,
)

/**
 * Holds server settings such as the component identifier,
 * JSON serializer, debug server URL, and so on.
 *
 * @param id component identifier
 * @param url debug server URL
 * @param serializer JSON serializer
 * @param sessionFactory a function that for given server settings creates a new [debug session][DebugSession]
 * @param retryPolicy how to reconnect when the debug server can't be reached or the connection breaks
 * @param M message type
 * @param S state type
 * @param J JSON tree type
 */
public data class Settings<M, S, J>(
    val id: ComponentId,
    val serializer: JsonSerializer<J>,
    val url: Url,
    val sessionFactory: SessionFactory<M, S, J>,
    val retryPolicy: RetryPolicy = RetryPolicy(),
)

/**
 * Tells how a debuggable component reconnects to the debug server. The component waits for the server while
 * reconnecting, so the delay between attempts doubles after each failure, and when no packet could be delivered
 * for [timeout] the component fails with an [IllegalStateException].
 *
 * @param initialDelay delay before the first reconnection attempt
 * @param maxDelay upper bound of the delay between attempts
 * @param timeout how long to keep trying without delivering a packet, [Duration.INFINITE] to never give up
 */
public data class RetryPolicy(
    val initialDelay: Duration = 500.milliseconds,
    val maxDelay: Duration = 5.seconds,
    val timeout: Duration = 60.seconds,
)
