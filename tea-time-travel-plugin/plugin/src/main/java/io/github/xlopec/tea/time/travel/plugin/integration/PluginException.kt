/*
 * Copyright (C) 2021. Maksym Oliinyk.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.github.xlopec.tea.time.travel.plugin.integration

import java.io.File

sealed class PluginException : Throwable {
    constructor(
        message: String,
        cause: Throwable
    ) : super(message, cause)

    constructor(message: String) : super(message)
    constructor(cause: Throwable) : super(cause)
    constructor(
        message: String,
        cause: Throwable?,
        enableSuppression: Boolean,
        writableStackTrace: Boolean
    ) : super(message, cause, enableSuppression, writableStackTrace)
}

class DebugServerException(
    message: String,
    cause: Throwable
) : PluginException(message, cause)

internal class IncompatibleClientException(
    message: String,
) : PluginException(message)

class PacketDecodeException(
    message: String,
    cause: Throwable
) : PluginException(message, cause)

class UserException(
    message: String,
    cause: Throwable
) : PluginException(message, cause)

class NetworkException(
    message: String,
    cause: Throwable
) : PluginException(message, cause)

class InternalException(
    message: String,
    cause: Throwable
) : PluginException(message, cause)

class FileException(
    message: String,
    cause: Throwable,
    val forFile: File? = null,
) : PluginException(message, cause)
