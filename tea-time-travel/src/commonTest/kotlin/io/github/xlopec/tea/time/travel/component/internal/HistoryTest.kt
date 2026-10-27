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

import io.github.xlopec.tea.time.travel.component.internal.History.Entry
import io.github.xlopec.tea.time.travel.protocol.SnapshotId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class HistoryTest {

    @Test
    fun `appended entry becomes the cursor`() {
        val history = History<String>(capacity = 10)

        history.append(Id(1), "a")
        history.append(Id(2), "b")

        assertEquals(listOf(Entry(Id(1), "a"), Entry(Id(2), "b")), history.entries)
        assertEquals(Entry(Id(2), "b"), history.cursor)
        assertFalse(history.isRewound)
    }

    @Test
    fun `history keeps no more entries than its capacity`() {
        val history = History<String>(capacity = 2)

        history.append(Id(1), "a")
        history.append(Id(2), "b")
        history.append(Id(3), "c")

        assertEquals(listOf(Entry(Id(2), "b"), Entry(Id(3), "c")), history.entries)
    }

    @Test
    fun `jumping to an entry moves the cursor there`() {
        val history = History<String>(capacity = 10)

        history.append(Id(1), "a")
        history.append(Id(2), "b")

        assertEquals(Entry(Id(1), "a"), history.jumpTo(Id(1)))
        assertEquals(Entry(Id(1), "a"), history.cursor)
        assertTrue(history.isRewound)

        assertEquals(Entry(Id(2), "b"), history.jumpTo(Id(2)))
        assertFalse(history.isRewound)
    }

    @Test
    fun `jumping to an unknown entry changes nothing`() {
        val history = History<String>(capacity = 10)

        history.append(Id(1), "a")

        assertNull(history.jumpTo(Id(42)))
        assertEquals(Entry(Id(1), "a"), history.cursor)
    }

    @Test
    fun `restarting from an entry drops the entries after it`() {
        val history = History<String>(capacity = 10)

        history.append(Id(1), "a")
        history.append(Id(2), "b")
        history.append(Id(3), "c")

        assertEquals(Entry(Id(2), "b"), history.restartFrom(Id(2)))
        assertEquals(listOf(Entry(Id(1), "a"), Entry(Id(2), "b")), history.entries)
        assertEquals(Entry(Id(2), "b"), history.cursor)
        assertFalse(history.isRewound)
    }

    @Test
    fun `restarting from an unknown entry changes nothing`() {
        val history = History<String>(capacity = 10)

        history.append(Id(1), "a")
        history.append(Id(2), "b")

        assertNull(history.restartFrom(Id(42)))
        assertEquals(listOf(Entry(Id(1), "a"), Entry(Id(2), "b")), history.entries)
        assertEquals(Entry(Id(2), "b"), history.cursor)
    }

    @Test
    fun `appending while rewound drops the entries after the cursor`() {
        val history = History<String>(capacity = 10)

        history.append(Id(1), "a")
        history.append(Id(2), "b")
        history.append(Id(3), "c")
        history.jumpTo(Id(1))
        history.append(Id(4), "d")

        assertEquals(listOf(Entry(Id(1), "a"), Entry(Id(4), "d")), history.entries)
        assertEquals(Entry(Id(4), "d"), history.cursor)
        assertFalse(history.isRewound)
    }
}

@Suppress("TestFunctionName")
private fun Id(
    value: Long,
) = SnapshotId(Uuid.fromLongs(0, value))
