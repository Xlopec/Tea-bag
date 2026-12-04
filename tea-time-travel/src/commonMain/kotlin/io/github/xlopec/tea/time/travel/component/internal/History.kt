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

import io.github.xlopec.tea.time.travel.protocol.SnapshotId

// Bounded history of snapshots with a cursor pointing at the current one. Appending while rewound drops the entries
// after the cursor. Not thread safe, a component accesses it from its single computation coroutine
internal class History<T>(
    private val capacity: Int,
) {
    data class Entry<out T>(
        val id: SnapshotId,
        val value: T,
    )

    private val _entries = ArrayDeque<Entry<T>>()
    private var cursorIndex = -1

    val entries: List<Entry<T>> = _entries

    val cursor: Entry<T>?
        get() = _entries.getOrNull(cursorIndex)

    val isRewound: Boolean
        get() = cursorIndex != _entries.lastIndex

    fun append(
        id: SnapshotId,
        value: T,
    ) {
        while (_entries.lastIndex > cursorIndex) _entries.removeLast()
        _entries.addLast(Entry(id, value))

        if (_entries.size > capacity) _entries.removeFirst()
        cursorIndex = _entries.lastIndex
    }

    operator fun get(
        id: SnapshotId,
    ): Entry<T>? = _entries.firstOrNull { entry -> entry.id == id }

    fun restartFrom(
        id: SnapshotId,
    ): Entry<T>? {
        val entry = jumpTo(id) ?: return null

        while (_entries.lastIndex > cursorIndex) _entries.removeLast()
        return entry
    }

    fun jumpTo(
        id: SnapshotId,
    ): Entry<T>? {
        val index = _entries.indexOfFirst { entry -> entry.id == id }

        if (index < 0) return null

        cursorIndex = index
        return _entries[index]
    }
}
