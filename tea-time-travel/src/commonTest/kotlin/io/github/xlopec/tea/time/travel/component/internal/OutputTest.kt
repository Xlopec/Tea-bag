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

import io.github.xlopec.tea.core.Initial
import io.github.xlopec.tea.core.Snapshot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class OutputTest {

    @Test
    fun `a resolver generation gets live snapshots of its own generation only`() = runTest {
        val dropped = Initial<String, Char>("dropped", setOf('x'))
        val restarted = Initial<String, Char>("restarted", setOf())
        val next = Initial<String, Char>("next", setOf('y'))
        val outputs = flowOf<Output<Char, String, Char>>(
            Output(live = dropped, shown = dropped, generation = 0),
            Output(live = restarted, shown = restarted, generation = 1),
            Output(live = null, shown = dropped, generation = 1),
            Output(live = next, shown = next, generation = 1),
        )

        assertEquals(listOf<Snapshot<Char, String, Char>>(restarted, next), outputs.liveFor(1).toList())
    }
}
