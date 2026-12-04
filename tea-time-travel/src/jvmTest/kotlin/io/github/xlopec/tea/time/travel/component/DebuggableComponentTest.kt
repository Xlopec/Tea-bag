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

package io.github.xlopec.tea.time.travel.component

import io.github.xlopec.tea.core.component.ComponentTestBase
import io.github.xlopec.tea.time.travel.protocol.ClientMessage
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import io.github.xlopec.tea.time.travel.protocol.NotifyServer
import io.github.xlopec.tea.time.travel.session.DebugSession
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement

// a debuggable component built the way apps build it must behave like a regular one
class DebuggableComponentTest : ComponentTestBase({ env ->
    Component(
        id = ComponentId("test"),
        initializer = env.initializer,
        resolver = env.resolver,
        updater = env.updater,
        scope = env.scope,
        serializers = Serializers(Char.serializer(), String.serializer(), Char.serializer()),
        sessionFactory = { _, block -> AcceptingDebugSession.block() },
        shareOptions = env.shareOptions,
    )
})

private object AcceptingDebugSession : DebugSession<JsonElement> {
    override val requests = emptyFlow<ClientMessage<Nothing>>()

    override suspend fun invoke(
        packet: NotifyServer<JsonElement>,
    ) = Unit
}
