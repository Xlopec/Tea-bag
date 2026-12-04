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

package io.github.xlopec.tea.time.travel.component

import kotlinx.serialization.json.JsonElement

/**
 * Encodes the values of a debuggable component into the json the debugger shows. [Serializers] encode them with
 * kotlinx.serialization, other implementations may encode them any way that suits the app.
 *
 * @param M message type
 * @param S state type
 * @param C command type
 */
public interface Encoders<in M, in S, in C> {

    /**
     * Encodes a [message] of the component
     */
    public fun message(
        message: M,
    ): JsonElement

    /**
     * Encodes a [state] of the component
     */
    public fun state(
        state: S,
    ): JsonElement

    /**
     * Encodes a [command] of the component
     */
    public fun command(
        command: C,
    ): JsonElement
}
