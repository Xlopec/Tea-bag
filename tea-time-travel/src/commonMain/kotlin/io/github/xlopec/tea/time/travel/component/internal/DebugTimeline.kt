/*
 * MIT License
 *
 * Copyright (c) 2022. Maksym Oliinyk.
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

package io.github.xlopec.tea.time.travel.component.internal

import io.github.xlopec.tea.core.Env
import io.github.xlopec.tea.core.Initial
import io.github.xlopec.tea.core.Regular
import io.github.xlopec.tea.core.Snapshot
import io.github.xlopec.tea.core.nextSnapshot
import io.github.xlopec.tea.time.travel.protocol.NotifyCursorMoved
import io.github.xlopec.tea.time.travel.protocol.NotifyRestarted
import io.github.xlopec.tea.time.travel.protocol.NotifyResumed
import io.github.xlopec.tea.time.travel.protocol.NotifySnapshotNotFound
import io.github.xlopec.tea.time.travel.protocol.RestartFrom
import io.github.xlopec.tea.time.travel.protocol.ServerMessage
import io.github.xlopec.tea.time.travel.protocol.SnapshotId
import kotlinx.coroutines.channels.SendChannel
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.mapNotNull

// a live snapshot belongs to the timeline effects run on, a shown one is what the app renders, they differ while
// the debugger previews a past snapshot. Outputs of a replaced resolver generation are for nobody
internal data class Output<out M, out S, out C>(
    val live: Snapshot<M, S, C>?,
    val shown: Snapshot<M, S, C>?,
    val generation: Int,
)

// A resolver generation can see outputs of another one: with parallel dispatchers a new resolver may subscribe before
// the restart output is out and get the latest output of the dropped timeline replayed, while the old resolver may get
// the restart output before it's cancelled. Running their commands would run effects twice
internal fun <M, S, C> Flow<Output<M, S, C>>.liveFor(
    generation: Int,
): Flow<Snapshot<M, S, C>> =
    filter { output -> output.generation == generation }.mapNotNull { output -> output.live }

internal data class EffectMessage<out M>(
    val generation: Int,
    val message: M,
)

// What a debuggable component runs and shows, it handles one event at a time
internal class DebugTimeline<M, S, C, J>(
    private val env: Env<M, S, C>,
    private val values: ValueCodec<M, S, C, J>,
    private val history: History<Snapshot<M, S, C>>,
    private val outbox: SendChannel<ServerMessage<J>>,
    private val outputs: SendChannel<Output<M, S, C>>,
    private val replaceResolver: (generation: Int) -> Unit,
) {
    // the snapshot the app shows instead of its live timeline
    private var previewing: SnapshotId? = null
    private var generation = 0

    private val current: Snapshot<M, S, C>
        get() = requireNotNull(history.cursor).value

    suspend fun record(
        snapshot: Snapshot<M, S, C>,
    ) {
        val id = SnapshotId(Uuid.random())

        history.append(id, snapshot)
        outbox.send(values.toServerMessage(id, snapshot))
        outputs.send(Output(live = snapshot, shown = snapshot.takeUnless { previewing != null }, generation = generation))
    }

    // the app shows a past snapshot while previewing, its input doesn't relate to the live timeline
    // the whole history and what the app shows, for a debugger that connects again. Packets queued before it are
    // part of it, the ones after it are newer
    suspend fun sync() = outbox.send(values.toSyncedMessage(history.entries, previewing))

    suspend fun onAppMessage(
        message: M,
    ) {
        if (previewing == null) record(env.nextSnapshot(current, message))
    }

    // effects of a replaced resolver belong to a dropped timeline
    suspend fun onEffectMessage(
        effect: EffectMessage<M>,
    ) {
        if (effect.generation == generation) record(env.nextSnapshot(current, effect.message))
    }

    // shows a past snapshot to the app while the live timeline goes on, its commands were executed already
    suspend fun preview(
        id: SnapshotId,
    ) {
        val entry = history[id] ?: return notFound(id)

        previewing = id
        outbox.send(NotifyCursorMoved(id))
        outputs.send(Output(live = null, shown = Initial(entry.value.currentState, setOf()), generation = generation))
    }

    suspend fun resume() {
        if (previewing == null) return

        val head = requireNotNull(history.cursor)

        previewing = null
        outbox.send(NotifyResumed(head.id))
        outputs.send(Output(live = null, shown = Initial(head.value.currentState, setOf()), generation = generation))
    }

    // applies a past message to the live timeline as if the app sent it, so the app shows the live timeline again
    suspend fun replay(
        id: SnapshotId,
    ) {
        val snapshot = history[id]?.value ?: return notFound(id)

        // the initial snapshot has no message to replay
        if (snapshot !is Regular) return

        resume()
        record(env.nextSnapshot(current, snapshot.message))
    }

    // continues from a past snapshot, the new resolver generation starts from it and effects of the dropped
    // timeline are cancelled together with the old one
    suspend fun restartFrom(
        request: RestartFrom,
    ) {
        val entry = history.restartFrom(request.id) ?: return notFound(request.id)
        // running commands again runs their effects for real, so it's only done when asked for
        val snapshot = Initial(entry.value.currentState, if (request.rerunCommands) entry.value.commands else setOf())

        previewing = null
        generation++
        replaceResolver(generation)
        outbox.send(NotifyRestarted(request.id))
        outputs.send(Output(live = snapshot, shown = snapshot, generation = generation))
    }

    // the history is bounded, so the debugger may name a snapshot that was dropped
    private suspend fun notFound(
        id: SnapshotId,
    ) = outbox.send(NotifySnapshotNotFound(id))
}
