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

package io.github.xlopec.tea.time.travel.session

import io.ktor.websocket.CloseReason
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertIsNot

class CloseFailureTest {

    @Test
    fun `debugger rejecting the protocol version of a client is a failure retrying won't fix`() {
        val reason = CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Incompatible protocol version")

        assertIs<IncompatibleDebuggerException>(reason.toFailure())
    }

    @Test
    fun `debugger going away is a failure retrying may fix`() {
        assertIsNot<IncompatibleDebuggerException>(CloseReason(CloseReason.Codes.GOING_AWAY, "Stopped").toFailure())
        assertIsNot<IncompatibleDebuggerException>(null.toFailure())
    }
}
