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

package io.github.xlopec.tea.time.travel.protocol

/**
 * Represents messages that should be applied by client
 *
 * @param J implementation specific json type
 */
public sealed interface ClientMessage<out J>

/**
 * Represents commands that tells client to apply debug [message] as if it was just
 * a regular message
 *
 * @param message message to consume
 * @param J implementation specific json type
 */
public data class ApplyMessage<out J>(
    val message: J,
) : ClientMessage<J>

/**
 * Represents commands that tells client to apply debug [state] as if it was just
 * a regular state
 *
 * @param state new application state
 * @param J implementation specific json type
 */
public data class ApplyState<J>(
    val state: J,
) : ClientMessage<J>

/**
 * Tells a client to move its history cursor to the snapshot [id]. The client then emits that snapshot's state and
 * nothing else, effects aren't run again
 *
 * @param id identifier of the snapshot to jump to
 */
public data class JumpTo(
    val id: SnapshotId,
) : ClientMessage<Nothing>

/**
 * Tells a client to stop previewing a past snapshot and show its live timeline again
 */
public data object Resume : ClientMessage<Nothing>

/**
 * Tells a client to continue from the snapshot [id]. Snapshots after it are dropped and the effects of the dropped
 * timeline are cancelled
 *
 * @param id identifier of the snapshot to continue from
 * @param rerunCommands whether the commands of that snapshot are executed again. Effects then run for real, e.g. a
 * request is sent again, so it's off unless asked for
 */
public data class RestartFrom(
    val id: SnapshotId,
    val rerunCommands: Boolean,
) : ClientMessage<Nothing>

/**
 * Tells a client to apply the message of the snapshot [id] to its live timeline again, as if the app sent it. A client
 * previewing a past snapshot resumes first
 *
 * @param id identifier of the snapshot whose message to apply
 */
public data class ReplayMessage(
    val id: SnapshotId,
) : ClientMessage<Nothing>
