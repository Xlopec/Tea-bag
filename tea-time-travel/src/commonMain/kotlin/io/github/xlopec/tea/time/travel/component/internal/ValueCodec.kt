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

import io.github.xlopec.tea.time.travel.component.Encoders
import io.github.xlopec.tea.time.travel.component.Serializers
import io.github.xlopec.tea.time.travel.protocol.JsonSerializer
import kotlinx.serialization.json.JsonElement

// turns the values a component computes into the json the debugger shows
internal interface ValueCodec<in M, in S, in C, out J> {

    fun message(
        message: M,
    ): J

    fun state(
        state: S,
    ): J

    fun command(
        command: C,
    ): J
}

internal fun <M, S, C, J> JsonSerializer<J>.asValueCodec(): ValueCodec<M, S, C, J> = object : ValueCodec<M, S, C, J> {

    override fun message(
        message: M,
    ): J = toJsonTree(message)

    override fun state(
        state: S,
    ): J = toJsonTree(state)

    override fun command(
        command: C,
    ): J = toJsonTree(command)
}

internal fun <M, S, C> Encoders<M, S, C>.asValueCodec(): ValueCodec<M, S, C, JsonElement> = object : ValueCodec<M, S, C, JsonElement> {

    override fun message(
        message: M,
    ): JsonElement = this@asValueCodec.message(message)

    override fun state(
        state: S,
    ): JsonElement = this@asValueCodec.state(state)

    override fun command(
        command: C,
    ): JsonElement = this@asValueCodec.command(command)
}

internal fun <M, S, C> Serializers<M, S, C>.asEncoders(): Encoders<M, S, C> = object : Encoders<M, S, C> {

    override fun message(
        message: M,
    ): JsonElement = encodeMessage(message)

    override fun state(
        state: S,
    ): JsonElement = encodeState(state)

    override fun command(
        command: C,
    ): JsonElement = encodeCommand(command)
}
