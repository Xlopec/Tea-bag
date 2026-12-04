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
import io.github.xlopec.tea.time.travel.session.DebugSession
import io.github.xlopec.tea.time.travel.session.SessionFactory
import io.ktor.http.*
import kotlinx.coroutines.delay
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
    val settings: Settings<J>,
)

/**
 * Holds server settings such as the component identifier,
 * JSON serializer, debug server URL, and so on.
 *
 * @param id component identifier
 * @param url debug server URL
 * @param sessionFactory a function that for given server settings creates a new [debug session][DebugSession]
 * @param retryPolicy how to reconnect when the debug server can't be reached or the connection breaks
 * @param J JSON tree type
 */
public data class Settings<J>(
    val id: ComponentId,
    val url: Url,
    val sessionFactory: SessionFactory<J>,
    val retryPolicy: RetryPolicy = RetryPolicy(),
)

/**
 * Tells how a debuggable component reconnects to the debug server. The component waits for the server while
 * reconnecting, and fails with an [IllegalStateException] caused by what the policy throws to give up.
 */
public fun interface RetryPolicy {
    /**
     * Called after a connection attempt failed or the connection broke, suspends until the next attempt or throws
     * to give up.
     *
     * @param attempt number of the failed attempt, counting from 1 again once the component reconnects
     * @param cause what went wrong, `null` when the server closed the connection
     */
    public suspend fun retry(
        attempt: Int,
        cause: Throwable?,
    )
}

/**
 * Creates a [RetryPolicy] that doubles the delay between attempts after each failure and gives up once it has
 * waited for [timeout] in total.
 *
 * @param initialDelay delay before the first reconnection attempt
 * @param maxDelay upper bound of the delay between attempts
 * @param timeout how long to wait in total without connecting, [Duration.INFINITE] to never give up
 */
public fun RetryPolicy(
    initialDelay: Duration = 500.milliseconds,
    maxDelay: Duration = 5.seconds,
    timeout: Duration = 60.seconds,
): RetryPolicy = RetryPolicy { attempt, cause ->
    val delays = generateSequence(initialDelay) { previous -> (previous * 2).coerceAtMost(maxDelay) }
        .take(attempt)
        .toList()
    val waited = minOf(delays.dropLast(1).fold(Duration.ZERO, Duration::plus), timeout)

    if (waited >= timeout) throw IllegalStateException("Gave up after waiting for $waited", cause)
    delay(minOf(delays.last(), timeout - waited))
}
