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

@file:Suppress("FunctionName")

package io.github.xlopec.tea.time.travel.plugin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposePanel
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowExceptionHandler
import com.intellij.diagnostic.AttachmentFactory
import com.intellij.openapi.Disposable
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.RemoveComponent
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.SelectComponent
import io.github.xlopec.tea.time.travel.plugin.feature.component.ui.Component
import io.github.xlopec.tea.time.travel.plugin.feature.component.ui.LocalStateTreeFactory
import io.github.xlopec.tea.time.travel.plugin.feature.component.ui.MessageHandler
import io.github.xlopec.tea.time.travel.plugin.feature.component.ui.StateTree
import io.github.xlopec.tea.time.travel.plugin.feature.info.InfoView
import io.github.xlopec.tea.time.travel.plugin.feature.server.StartServer
import io.github.xlopec.tea.time.travel.plugin.feature.server.StopServer
import io.github.xlopec.tea.time.travel.plugin.feature.storage.ImportSession
import io.github.xlopec.tea.time.travel.plugin.feature.storage.toJsonObject
import io.github.xlopec.tea.time.travel.plugin.integration.Message
import io.github.xlopec.tea.time.travel.plugin.integration.Platform
import io.github.xlopec.tea.time.travel.plugin.model.DebuggableComponent
import io.github.xlopec.tea.time.travel.plugin.model.State
import io.github.xlopec.tea.time.travel.plugin.model.componentIds
import io.github.xlopec.tea.time.travel.plugin.model.componentOrThrow
import io.github.xlopec.tea.time.travel.plugin.model.hasAttachedComponents
import io.github.xlopec.tea.time.travel.plugin.model.isStarted
import io.github.xlopec.tea.time.travel.plugin.ui.theme.PluginTheme
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.SimpleTabContent
import org.jetbrains.jewel.ui.component.TabData
import org.jetbrains.jewel.ui.component.TabStrip
import org.jetbrains.jewel.ui.theme.defaultTabStyle
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

internal val LocalPlatform = staticCompositionLocalOf<Platform> { error("No platform implementation provided") }

context(logger: Logger, project: Project)
@OptIn(ExperimentalComposeUiApi::class)
internal fun PluginSwingAdapter(
    component: (Flow<Message>) -> Flow<State>,
    parentDisposable: Disposable,
): ToolWindowPanel {
    val actionData = ToolWindowActionData()
    val content = ComposePanel()
        .apply {
            exceptionHandler = WindowExceptionHandler { th -> handleFatalException(component, th) }
            background = null
            setContent {
                PluginTheme {
                    val platform = remember { Platform(project, logger) }
                    val stateTreeFactory = remember { { StateTree(project) } }

                    CompositionLocalProvider(
                        LocalStateTreeFactory provides stateTreeFactory,
                        LocalToolWindowActionData provides actionData,
                    ) {
                        Plugin(platform, component)
                    }
                }
            }
        }

    return ToolWindowPanel(content, actionData, parentDisposable)
}

@Composable
internal fun Plugin(
    platform: Platform,
    component: (Flow<Message>) -> Flow<State>,
    messages: MutableSharedFlow<Message> = remember { MutableSharedFlow() },
) {
    val stateFlow = remember { component.invoke(messages) }
    val state = stateFlow.collectAsState(initial = null).value

    if (state != null) {
        CompositionLocalProvider(LocalPlatform provides platform) {
            val scope = rememberCoroutineScope()
            val messageHandler = remember { scope.messageHandlerFor(messages) }

            Plugin(state, messageHandler)
        }
    }
}

@Composable
internal fun Plugin(
    state: State,
    handler: MessageHandler,
) {
    val scope = rememberCoroutineScope()
    val platform = LocalPlatform.current
    val importSession = { scope.launch { handler(ImportSession(platform.chooseSessionFile())) }; Unit }
    val exportSession = {
        scope.launch { platform.chooseExportSessionDirectory(state.debugger.componentIds)?.also(handler::invoke) }
        Unit
    }
    val openSettings = { scope.launch { platform.navigateToSettings() }; Unit }
    val actionData = LocalToolWindowActionData.current

    SideEffect {
        actionData?.state = state
        actionData?.handler = handler
        actionData?.importSession = importSession
        actionData?.exportSession = exportSession
        actionData?.openSettings = openSettings
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier.weight(2f)
        ) {
            if (state.hasAttachedComponents) {
                ComponentsView(state, handler)
            } else {
                InfoView(state, handler)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // settings section
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SettingsFields(
                modifier = Modifier.fillMaxWidth(),
                verticalSpacing = 12.dp,
                horizontalSpacing = 8.dp,
                state = state,
                handler = handler
            )

            ActionsMenu(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                onImportSession = importSession,
                onExportSession = exportSession,
                onServerAction = { handler(if (state.isStarted) StopServer else StartServer) },
                onSettingsAction = openSettings,
                state = state,
            )
        }
    }
}

internal fun CoroutineScope.messageHandlerFor(
    messages: FlowCollector<Message>,
): MessageHandler =
    { message -> launch { messages.emit(message) } }

@Composable
private fun ComponentsView(
    state: State,
    handler: MessageHandler,
) {
    val debugger = state.debugger
    val currentDebugger by rememberUpdatedState(debugger)
    val platform = LocalPlatform.current
    val scope = rememberCoroutineScope()

    require(debugger.components.isNotEmpty())
    requireNotNull(debugger.selectedComponent)

    val tabData by remember(debugger.components.keys, debugger.selectedComponent) {
        derivedStateOf {
            debugger.components.keys.map { id ->
                TabData.Default(
                    selected = debugger.selectedComponent == id,
                    content = { tabState ->
                        SimpleTabContent(
                            label = id.value,
                            state = tabState,
                        )
                    },
                    // closing drops the snapshots, so it asks first unless there are none
                    onClose = {
                        if (currentDebugger.components[id]?.snapshots.isNullOrEmpty()) {
                            handler(RemoveComponent(id))
                        } else {
                            scope.launch { if (platform.confirmRemoval(id)) handler(RemoveComponent(id)) }
                        }
                    },
                    onClick = { handler(SelectComponent(id)) },
                )
            }
        }
    }

    TabStrip(
        modifier = Modifier.fillMaxWidth(),
        tabs = tabData,
        style = JewelTheme.defaultTabStyle,
    )

    // each component gets its own remembered UI state, e.g. the filter text
    key(debugger.selectedComponent) {
        Component(state, debugger.componentOrThrow(debugger.selectedComponent), handler)
    }
}

context(logger: Logger)
private fun handleFatalException(
    component: (Flow<Message>) -> Flow<State>,
    th: Throwable,
) {
    runBlocking(Dispatchers.IO) {

        val attachment = component.currentStateOrNull()
            ?.let { createCrashLogFile(it) }
            ?.let { LocalFileSystem.getInstance().findFileByIoFile(it) }
            ?.let { AttachmentFactory.createAttachment(it) }

        if (attachment == null) {
            logger.error(
                """
                Fatal error occurred inside Tea Time Travel plugin, no plugin state dump available.
                Please, fill a bug for this issue - $GithubIssuesLink with attached logs, stack traces, etc.
            """.trimIndent(),
                th
            )
        } else {
            logger.error(
                """
                Fatal error occurred inside Tea Time Travel plugin.
                Please, fill a bug for this issue - $GithubIssuesLink with attached logs, stack traces, etc.
            """.trimIndent(),
                th,
                attachment
            )
        }
    }
}

private const val GithubIssuesLink = "https://github.com/Xlopec/Tea-bag/issues"

private suspend fun ((Flow<Message>) -> Flow<State>).currentStateOrNull(
    timeout: Duration = 1.seconds,
) = withTimeoutOrNull(timeout) { invoke(flowOf()).first() }

private suspend fun createCrashLogFile(
    state: State,
    timestamp: LocalDateTime = LocalDateTime.now(),
) = withContext(Dispatchers.IO) {
    File.createTempFile("tea-time-travel-crash-${DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(timestamp)}", ".json")
        .also { file -> file.writeText(state.toCrashReport().toString()) }
}

// the components' sessions and the settings they ran with
private fun State.toCrashReport(): JsonObject = buildJsonObject {
    put("settings", debugger.settings.toString())
    put("server", server?.address?.toString())
    put("selectedComponent", debugger.selectedComponent?.value)
    put("components", JsonArray(debugger.components.values.map(DebuggableComponent::toJsonObject)))
}
