package io.github.xlopec.tea.time.travel.plugin.e2e

import io.github.xlopec.tea.core.Initializer
import io.github.xlopec.tea.time.travel.plugin.environment.SimpleTestStorageResolver
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.PreviewSnapshot
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.RemoveComponent
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.ReplaySnapshotMessage
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.RestartFromSnapshot
import io.github.xlopec.tea.time.travel.plugin.feature.component.integration.ResumeLive
import io.github.xlopec.tea.time.travel.plugin.feature.notification.DoWarnSnapshotNotFound
import io.github.xlopec.tea.time.travel.plugin.feature.notification.NotificationResolver
import io.github.xlopec.tea.time.travel.plugin.feature.server.ServerCommandResolver
import io.github.xlopec.tea.time.travel.plugin.feature.server.StartServer
import io.github.xlopec.tea.time.travel.plugin.feature.server.StopServer
import io.github.xlopec.tea.time.travel.plugin.feature.settings.Settings
import io.github.xlopec.tea.time.travel.plugin.feature.settings.ValidatedHost
import io.github.xlopec.tea.time.travel.plugin.feature.settings.ValidatedPort
import io.github.xlopec.tea.time.travel.plugin.feature.storage.StorageResolver
import io.github.xlopec.tea.time.travel.plugin.integration.AppResolver
import io.github.xlopec.tea.time.travel.plugin.integration.AppUpdater
import io.github.xlopec.tea.time.travel.plugin.integration.Environment
import io.github.xlopec.tea.time.travel.plugin.integration.Message
import io.github.xlopec.tea.time.travel.plugin.integration.NotifyCommand
import io.github.xlopec.tea.time.travel.plugin.integration.PluginComponent
import io.github.xlopec.tea.time.travel.plugin.model.DebuggableComponent
import io.github.xlopec.tea.time.travel.plugin.model.NumberWrapper
import io.github.xlopec.tea.time.travel.plugin.model.OriginalSnapshot
import io.github.xlopec.tea.time.travel.plugin.model.Property
import io.github.xlopec.tea.time.travel.plugin.model.Ref
import io.github.xlopec.tea.time.travel.plugin.model.State
import io.github.xlopec.tea.time.travel.plugin.model.Type
import io.github.xlopec.tea.time.travel.plugin.model.Value
import io.github.xlopec.tea.time.travel.plugin.model.isStarted
import io.github.xlopec.tea.time.travel.plugin.util.freePort
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import java.math.BigDecimal
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Test

// Runs the real plugin, its server included, against an app the test plays over a websocket, see ScriptedApp
internal class TimeTravelE2ETest {

    private val port = freePort()
    private val pluginScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val serverEvents = MutableSharedFlow<Message>()
    private val pluginInput = MutableSharedFlow<Message>()
    private val pluginState = MutableStateFlow<State?>(null)
    private val notifications = MutableStateFlow<List<NotifyCommand>>(listOf())
    private val apps = mutableListOf<ScriptedApp>()

    @After
    fun tearDown() = runBlocking {
        apps.forEach { app -> runCatching { app.close() } }
        if (pluginState.value?.isStarted == true) {
            pluginInput.emit(StopServer)
            withTimeout(TestTimeout) { pluginState.filterNotNull().first { !it.isStarted } }
        }
        pluginScope.cancel()
    }

    @Test
    fun `app attaches and plugin shows its initial state`() = e2e {
        val app = connect()

        app.attach(counter(0))

        assertEquals(counterValue(0), awaitComponent { it.snapshots.size == 1 }.state)
    }

    @Test
    fun `app snapshots appear in plugin in their order`() = e2e {
        val app = connect()
        app.attach(counter(0))
        app.snapshot(add(1), counter(0), counter(1))
        app.snapshot(add(2), counter(1), counter(3))

        val snapshots = awaitComponent { it.snapshots.size == 3 }.snapshots

        assertEquals(listOf(null, addValue(1), addValue(2)), snapshots.map(OriginalSnapshot::message))
        assertEquals(listOf(counterValue(0), counterValue(1), counterValue(3)), snapshots.map(OriginalSnapshot::state))
        assertEquals(counterValue(3), awaitComponent { it.snapshots.size == 3 }.state)
    }

    @Test
    fun `replaying a snapshot's message asks app to replay it`() = e2e {
        val app = connect()
        app.attach(counter(0))
        val added = app.snapshot(add(2), counter(0), counter(2))
        awaitComponent { it.snapshots.size == 2 }

        pluginInput.emit(ReplaySnapshotMessage(AppId, added))

        assertEquals(request("replay-message.json", added), app.awaitRequest())
    }

    @Test
    fun `previewing a snapshot asks app to show it and marks it once app does`() = e2e {
        val app = connect()
        app.attach(counter(0))
        val first = app.snapshot(add(1), counter(0), counter(1))
        app.snapshot(add(2), counter(1), counter(3))
        awaitComponent { it.snapshots.size == 3 }

        pluginInput.emit(PreviewSnapshot(AppId, first))
        assertEquals(request("jump-to.json", first), app.awaitRequest())
        app.cursorMoved(first)

        awaitComponent { it.previewing == first }
    }

    @Test
    fun `resuming asks app to resume and unmarks the previewed snapshot once app does`() = e2e {
        val app = connect()
        app.attach(counter(0))
        val first = app.snapshot(add(1), counter(0), counter(1))
        val head = app.snapshot(add(2), counter(1), counter(3))
        awaitComponent { it.snapshots.size == 3 }
        pluginInput.emit(PreviewSnapshot(AppId, first))
        app.awaitRequest()
        app.cursorMoved(first)
        awaitComponent { it.previewing == first }

        pluginInput.emit(ResumeLive(AppId))
        assertEquals(request("resume.json"), app.awaitRequest())
        app.resumed(head)

        awaitComponent { it.previewing == null }
    }

    @Test
    fun `restarting from a snapshot asks app to restart and drops the snapshots after it once app does`() = e2e {
        val app = connect()
        val initial = app.attach(counter(0))
        val first = app.snapshot(add(1), counter(0), counter(1))
        app.snapshot(add(2), counter(1), counter(3))
        awaitComponent { it.snapshots.size == 3 }

        pluginInput.emit(RestartFromSnapshot(AppId, first, rerunCommands = true))
        assertEquals(request("restart-from.json", first), app.awaitRequest())
        app.restarted(first)

        val snapshots = awaitComponent { it.snapshots.size == 2 }.snapshots
        assertEquals(listOf(initial, first), snapshots.map { snapshot -> snapshot.meta.id })
    }

    @Test
    fun `plugin warns when app no longer has a snapshot it asked for`() = e2e {
        val app = connect()
        app.attach(counter(0))
        val dropped = app.snapshot(add(1), counter(0), counter(1))
        awaitComponent { it.snapshots.size == 2 }

        pluginInput.emit(PreviewSnapshot(AppId, dropped))
        app.awaitRequest()
        app.snapshotNotFound(dropped)

        notifications.first { commands -> DoWarnSnapshotNotFound(AppId) in commands }
    }

    @Test
    fun `app tells its history again when the plugin lost it`() = e2e {
        val app = connect()
        val initial = app.attach(counter(0))
        val first = app.snapshot(add(1), counter(0), counter(1))
        awaitComponent { it.snapshots.size == 2 }
        pluginInput.emit(StopServer)
        pluginState.filterNotNull().first { !it.isStarted }
        pluginInput.emit(RemoveComponent(AppId))
        pluginState.filterNotNull().first { AppId !in it.debugger.components }
        pluginInput.emit(StartServer)
        pluginState.filterNotNull().first { it.isStarted }

        connect().sync(listOf(SyncedSnapshot(initial, null, counter(0)), SyncedSnapshot(first, add(1), counter(1))), previewing = first)

        val component = awaitComponent { it.snapshots.size == 2 && it.previewing == first }
        assertEquals(listOf(null, addValue(1)), component.snapshots.map(OriginalSnapshot::message))
        assertEquals(listOf(counterValue(0), counterValue(1)), component.snapshots.map(OriginalSnapshot::state))
    }

    private fun e2e(
        block: suspend () -> Unit,
    ) = runBlocking {
        try {
            withTimeout(TestTimeout) {
                startPlugin()
                block()
            }
        } catch (th: TimeoutCancellationException) {
            throw AssertionError("Timed out, plugin state:\n${pluginState.value}\nnotifications:\n${notifications.value}", th)
        }
    }

    private suspend fun connect(): ScriptedApp = ScriptedApp.connect(port, AppId).also(apps::add)

    private suspend fun startPlugin() {
        val plugin = PluginComponent(PluginEnvironment(), Initializer(State(Settings(port))))

        pluginScope.launch { plugin(merge(pluginInput, serverEvents)).collect { pluginState.value = it.currentState } }
        // emissions without subscribers are dropped
        pluginInput.subscriptionCount.first { it > 0 }
        pluginInput.emit(StartServer)
        pluginState.filterNotNull().first { it.isStarted }
    }

    private suspend fun awaitComponent(
        predicate: (DebuggableComponent) -> Boolean,
    ): DebuggableComponent =
        pluginState.filterNotNull()
            .first { state -> state.debugger.components[AppId]?.let(predicate) == true }
            .debugger.components.getValue(AppId)

    private fun PluginEnvironment(): Environment = object : Environment,
        AppUpdater by AppUpdater(),
        StorageResolver by SimpleTestStorageResolver(),
        ServerCommandResolver by ServerCommandResolver(serverEvents),
        NotificationResolver by NotificationResolver({ command -> notifications.update { commands -> commands + command } }),
        AppResolver<Environment> by AppResolver(),
        CoroutineScope by pluginScope {}
}

private const val AppPackage = "app"
private val AppId = ComponentId("app")
private val TestTimeout = 30.seconds

private fun Settings(
    port: Int,
) = Settings(
    host = ValidatedHost("localhost"),
    port = ValidatedPort(port.toString()),
    isDetailedOutput = false,
    clearSnapshotsOnAttach = false,
)

private fun counter(
    value: Int,
): JsonElement = buildJsonObject {
    put("value", value)
    put("@type", JsonPrimitive("$AppPackage.Counter"))
}

private fun add(
    amount: Int,
): JsonElement = buildJsonObject {
    put("amount", amount)
    put("@type", JsonPrimitive("$AppPackage.Add"))
}

private fun counterValue(
    value: Int,
): Value = Ref(Type.of("$AppPackage.Counter"), Property("value", number(value)))

private fun addValue(
    amount: Int,
): Value = Ref(Type.of("$AppPackage.Add"), Property("amount", number(amount)))

private fun number(
    value: Int,
) = NumberWrapper(BigDecimal(value.toString()))
