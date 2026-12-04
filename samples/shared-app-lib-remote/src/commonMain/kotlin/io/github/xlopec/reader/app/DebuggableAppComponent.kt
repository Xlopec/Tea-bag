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

@file:Suppress("FunctionName")

package io.github.xlopec.reader.app

import io.github.xlopec.reader.app.command.Command
import io.github.xlopec.tea.core.Component
import io.github.xlopec.tea.core.Initializer
import io.github.xlopec.tea.time.travel.component.Component
import io.github.xlopec.tea.time.travel.component.Encoders
import io.github.xlopec.tea.time.travel.component.GenerateEncoders
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import io.ktor.http.*

public fun DebuggableAppComponent(
    environment: Environment,
    initializer: Initializer<AppState, Command>,
): Component<Message, AppState, Command> =
    Component(
        id = ComponentId("News Reader App"),
        initializer = initializer,
        resolver = { c -> with(environment) { resolve(c) } },
        updater = { m, s -> update(m, s) },
        scope = environment,
        url = DebuggerUrl,
        encoders = appEncoders(),
    )

// encoders of every app type are generated, none of them is annotated
@GenerateEncoders
internal interface AppEncoders : Encoders<Message, AppState, Command>

// the factory is generated per target, so common code reaches it through the platforms
internal expect fun appEncoders(): AppEncoders

// the plugin listens on the host machine, each platform reaches it its own way
internal expect val DebuggerUrl: Url
