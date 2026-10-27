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

import io.github.xlopec.tea.time.travel.protocol.JumpTo
import io.github.xlopec.tea.time.travel.protocol.NotifyServer
import io.github.xlopec.tea.time.travel.protocol.ReplayMessage
import io.github.xlopec.tea.time.travel.protocol.RestartFrom
import io.github.xlopec.tea.time.travel.protocol.Resume
import io.github.xlopec.tea.time.travel.protocol.SnapshotId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * A debug session with the ability to observe messages and states from
 * the debug server and the ability to send notifications.
 *
 * @param M message type
 * @param S state type
 * @param J JSON tree type
 */
public interface DebugSession<M, S, J> {

    /**
     * Messages to be consumed by debuggable component
     */
    public val messages: Flow<M>

    /**
     * States that must replace any current state of
     * debuggable component
     */
    public val states: Flow<S>

    /**
     * Snapshots the debug server asks to jump to, see [JumpTo]
     */
    public val jumps: Flow<SnapshotId>
        get() = emptyFlow()

    /**
     * Requests of the debug server to stop previewing and show the live timeline again, see [Resume]
     */
    public val resumes: Flow<Unit>
        get() = emptyFlow()

    /**
     * Requests of the debug server to continue from a past snapshot, see [RestartFrom]
     */
    public val restarts: Flow<RestartFrom>
        get() = emptyFlow()

    /**
     * Snapshots whose messages the debug server asks to apply again, see [ReplayMessage]
     */
    public val replays: Flow<SnapshotId>
        get() = emptyFlow()

    /**
     * Sends [packet] to debug server.
     *
     * @param packet notification to be sent to the server
     */
    public suspend operator fun invoke(
        packet: NotifyServer<J>,
    )
}
