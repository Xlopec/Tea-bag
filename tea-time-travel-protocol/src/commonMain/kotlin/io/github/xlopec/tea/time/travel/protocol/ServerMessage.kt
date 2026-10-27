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
 * Represents messages that should be consumed by debug server
 *
 * @param J implementation specific json type
 */
public sealed interface ServerMessage<out J>

/**
 * Represents message that informs server about state changes
 *
 * @param id identifier of the snapshot this message describes
 * @param message message that was applied to debug component
 * @param oldState old component's state
 * @param newState new component's state
 * @param commands commands that were calculated by component
 * @param J implementation specific json type
 */
public data class NotifyComponentSnapshot<out J>(
    val id: SnapshotId,
    val message: J,
    val oldState: J,
    val newState: J,
    val commands: Set<J>,
) : ServerMessage<J>

/**
 * Notifies that new component attached to debug server
 *
 * @param id identifier of the initial snapshot
 * @param protocolVersion [version][ProtocolVersion] of the protocol the component talks
 * @param state current component's state
 * @param commands commands that were used to initialize component
 * @param J implementation specific json type
 */
public data class NotifyComponentAttached<out J>(
    val id: SnapshotId,
    val protocolVersion: Int,
    val state: J,
    val commands: Set<J>,
) : ServerMessage<J>

/**
 * Notifies that a component moved its history cursor to the snapshot [id], e.g. after a [JumpTo]
 *
 * @param id identifier of the snapshot the cursor points at
 */
public data class NotifyCursorMoved(
    val id: SnapshotId,
) : ServerMessage<Nothing>

/**
 * Notifies that a component stopped previewing and shows its live timeline again
 *
 * @param id identifier of the latest snapshot of the live timeline
 */
public data class NotifyResumed(
    val id: SnapshotId,
) : ServerMessage<Nothing>

/**
 * Notifies that a component continues from the snapshot [id] and dropped the snapshots after it
 *
 * @param id identifier of the snapshot the component continues from
 */
public data class NotifyRestarted(
    val id: SnapshotId,
) : ServerMessage<Nothing>

/**
 * Notifies that a component doesn't have the snapshot [id] a request named, e.g. it dropped the snapshot to keep its
 * history bounded
 *
 * @param id identifier of the snapshot the request named
 */
public data class NotifySnapshotNotFound(
    val id: SnapshotId,
) : ServerMessage<Nothing>

/**
 * Tells the debug server the whole history of a component that connected again, the server replaces what it knows
 * about the component with it
 *
 * @param protocolVersion [version][ProtocolVersion] of the protocol the component talks
 * @param snapshots snapshots of the component's history, oldest first
 * @param previewing identifier of the snapshot the component previews, null while it shows its live timeline
 * @param J implementation specific json type
 */
public data class NotifyComponentSynced<out J>(
    val protocolVersion: Int,
    val snapshots: List<SyncedSnapshot<J>>,
    val previewing: SnapshotId?,
) : ServerMessage<J>

/**
 * A snapshot of a component's history, see [NotifyComponentSynced]
 *
 * @param id identifier of the snapshot
 * @param message message that produced the snapshot, null for the initial snapshot
 * @param state component's state after the snapshot
 * @param commands commands of the snapshot
 * @param J implementation specific json type
 */
public data class SyncedSnapshot<out J>(
    val id: SnapshotId,
    val message: J?,
    val state: J,
    val commands: Set<J>,
)
