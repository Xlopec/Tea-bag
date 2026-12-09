package io.github.xlopec.tea.time.travel.plugin.feature.server

import io.github.xlopec.tea.time.travel.plugin.feature.notification.AppendSnapshot
import io.github.xlopec.tea.time.travel.plugin.feature.notification.ComponentAttached
import io.github.xlopec.tea.time.travel.plugin.feature.notification.ComponentSynced
import io.github.xlopec.tea.time.travel.plugin.feature.notification.CursorMoved
import io.github.xlopec.tea.time.travel.plugin.feature.notification.OperationException
import io.github.xlopec.tea.time.travel.plugin.feature.notification.Restarted
import io.github.xlopec.tea.time.travel.plugin.feature.notification.Resumed
import io.github.xlopec.tea.time.travel.plugin.feature.notification.SnapshotNotFound
import io.github.xlopec.tea.time.travel.plugin.feature.settings.Host
import io.github.xlopec.tea.time.travel.plugin.feature.settings.Port
import io.github.xlopec.tea.time.travel.plugin.feature.settings.ServerAddress
import io.github.xlopec.tea.time.travel.plugin.integration.Message
import io.github.xlopec.tea.time.travel.plugin.model.CollectionWrapper
import io.github.xlopec.tea.time.travel.plugin.model.Null
import io.github.xlopec.tea.time.travel.plugin.model.NumberWrapper
import io.github.xlopec.tea.time.travel.plugin.model.OriginalSnapshot
import io.github.xlopec.tea.time.travel.plugin.model.Property
import io.github.xlopec.tea.time.travel.plugin.model.Ref
import io.github.xlopec.tea.time.travel.plugin.model.SnapshotId
import io.github.xlopec.tea.time.travel.plugin.model.StringWrapper
import io.github.xlopec.tea.time.travel.plugin.model.Type
import io.github.xlopec.tea.time.travel.plugin.model.Value
import io.github.xlopec.tea.time.travel.plugin.util.freePort
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import io.github.xlopec.tea.time.travel.protocol.ReplayMessage
import io.github.xlopec.tea.time.travel.protocol.SnapshotId as ProtocolSnapshotId
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import java.math.BigDecimal
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

// Same fixtures as Tea-bag's tea-time-travel ProtocolContractTest, they pin what the client sends and expects
internal class ProtocolContractTest {

    @Test
    fun `server decodes attached packet sent by the client`() = exchange { _, events ->
        send(Frame.Text(fixture("attached.json")))

        val event = events.first()

        assertIs<ComponentAttached>(event, "unexpected event $event")
        assertEquals(TestComponentId, event.id)
        assertEquals(SnapshotId(Uuid.parse("00000000-0000-0000-0000-00000000000a")), event.meta.id)
        assertEquals(contractState(counter = "0", last = Reset), event.state)
        assertEquals(CollectionWrapper(command("init")), event.commands)
    }

    @Test
    fun `server rejects a client speaking another protocol version`() = exchange { _, events ->
        send(Frame.Text(fixture("attached.json") { payload -> payload["protocolVersion"] = JsonPrimitive(1) }))

        assertProtocolMismatch(events.first())
        assertNull(incoming.receiveCatching().getOrNull(), "server must close the connection")
    }

    @Test
    fun `server rejects a client that doesn't tell its protocol version`() = exchange { _, events ->
        // that's how clients speaking protocol v1 attach
        send(Frame.Text(fixture("attached.json") { payload -> payload.remove("protocolVersion"); payload.remove("id") }))

        assertProtocolMismatch(events.first())
        assertNull(incoming.receiveCatching().getOrNull(), "server must close the connection")
    }

    @Test
    fun `server decodes snapshot packet sent by the client`() = exchange { _, events ->
        send(Frame.Text(fixture("snapshot.json")))

        val event = events.first()

        assertIs<AppendSnapshot>(event, "unexpected event $event")
        assertEquals(TestComponentId, event.componentId)
        assertEquals(SnapshotId(Uuid.parse("00000000-0000-0000-0000-00000000000b")), event.meta.id)
        assertEquals(add("2"), event.message)
        assertEquals(contractState(counter = "0", last = Reset), event.oldState)
        assertEquals(contractState(counter = "2", last = add("2")), event.newState)
        assertEquals(CollectionWrapper(command("update")), event.commands)
    }

    @Test
    fun `server decodes synced packet sent by the client`() = exchange { _, events ->
        send(Frame.Text(fixture("synced.json")))

        val event = events.first()

        assertIs<ComponentSynced>(event, "unexpected event $event")
        assertEquals(TestComponentId, event.componentId)
        assertEquals(
            listOf("00000000-0000-0000-0000-00000000000a", "00000000-0000-0000-0000-00000000000b").map { SnapshotId(Uuid.parse(it)) },
            event.snapshots.map { snapshot -> snapshot.meta.id },
        )
        assertEquals(listOf(null, add("2")), event.snapshots.map(OriginalSnapshot::message))
        assertEquals(listOf(contractState(counter = "0", last = Reset), contractState(counter = "2", last = add("2"))), event.snapshots.map(OriginalSnapshot::state))
        assertEquals(listOf(CollectionWrapper(command("init")), CollectionWrapper(command("update"))), event.snapshots.map(OriginalSnapshot::commands))
        assertEquals(SnapshotId(Uuid.parse("00000000-0000-0000-0000-00000000000a")), event.previewing)
    }

    @Test
    fun `server tells a null message apart from the initial snapshot's missing one when syncing`() = exchange { _, events ->
        send(Frame.Text(fixture("synced.json") { payload ->
            val snapshots = payload.getValue("snapshots").jsonArray
            payload["snapshots"] = JsonArray(snapshots.dropLast(1) + JsonObject(snapshots.last().jsonObject + ("message" to JsonNull)))
        }))

        val event = events.first()

        assertIs<ComponentSynced>(event, "unexpected event $event")
        assertEquals(listOf(null, Null), event.snapshots.map(OriginalSnapshot::message))
    }

    @Test
    fun `server rejects a client syncing in another protocol version`() = exchange { _, events ->
        send(Frame.Text(fixture("synced.json") { payload -> payload["protocolVersion"] = JsonPrimitive(1) }))

        assertProtocolMismatch(events.first())
        assertNull(incoming.receiveCatching().getOrNull(), "server must close the connection")
    }

    @Test
    fun `server decodes snapshot not found packet sent by the client`() = exchange { _, events ->
        send(Frame.Text(fixture("snapshot-not-found.json")))

        assertEquals(SnapshotNotFound(TestComponentId, SnapshotId(Uuid.parse("00000000-0000-0000-0000-00000000000f"))), events.first())
    }

    @Test
    fun `server decodes cursor moved packet sent by the client`() = exchange { _, events ->
        send(Frame.Text(fixture("cursor-moved.json")))

        assertEquals(CursorMoved(TestComponentId, SnapshotId(Uuid.parse("00000000-0000-0000-0000-00000000000c"))), events.first())
    }

    @Test
    fun `server decodes resumed packet sent by the client`() = exchange { _, events ->
        send(Frame.Text(fixture("resumed.json")))

        assertEquals(Resumed(TestComponentId, SnapshotId(Uuid.parse("00000000-0000-0000-0000-00000000000d"))), events.first())
    }

    @Test
    fun `server decodes restarted packet sent by the client`() = exchange { _, events ->
        send(Frame.Text(fixture("restarted.json")))

        assertEquals(Restarted(TestComponentId, SnapshotId(Uuid.parse("00000000-0000-0000-0000-00000000000e"))), events.first())
    }

    @Test
    fun `server encodes replay message packet the way the client expects`() = exchange { server, _ ->
        server(TestComponentId, ReplayMessage(ProtocolSnapshotId(Uuid.parse("00000000-0000-0000-0000-00000000000b"))))

        assertEquals(fixtureTree("replay-message.json"), receiveTree())
    }
}

private const val ContractPackage = "io.github.xlopec.tea.time.travel.component"
private val TestComponentId = ComponentId("test")
private val Reset = Ref(Type.of("$ContractPackage.Reset"))

private fun contractState(
    counter: String,
    last: Value,
) = Ref(
    Type.of("$ContractPackage.ContractState"),
    Property("counter", number(counter)),
    Property("tags", CollectionWrapper(StringWrapper("a"), StringWrapper("b"))),
    Property("scores", Ref(Type.of("Map"), Property("x", number("1")))),
    Property("nested", Ref(Type.of("$ContractPackage.Nested"), Property("value", StringWrapper("n")))),
    Property("nothing", Null),
    Property("mode", StringWrapper("On")),
    Property("last", last),
)

private fun add(
    amount: String,
) = Ref(Type.of("$ContractPackage.Add"), Property("amount", number(amount)))

private fun command(
    name: String,
) = Ref(Type.of("$ContractPackage.ContractCommand"), Property("name", StringWrapper(name)))

private fun number(
    value: String,
) = NumberWrapper(BigDecimal(value))

private fun exchange(
    block: suspend DefaultClientWebSocketSession.(server: KtorServer, events: MutableSharedFlow<Message>) -> Unit,
) = runBlocking {
    val port = freePort()
    val events = MutableSharedFlow<Message>(replay = 1)
    val calls = MutableSharedFlow<RemoteCall>()
    val server = KtorServer(ServerAddress(Host.newOrNull("localhost")!!, Port(port)), events, calls)
    val client = HttpClient(CIO) { install(WebSockets) }

    server.start()

    try {
        withTimeout(10.seconds) {
            client.webSocket(host = "localhost", port = port, path = "/") {
                // calls emitted before the server's session subscribes are dropped
                calls.subscriptionCount.first { it > 0 }
                block(server, events)
            }
        }
    } finally {
        client.close()
        server.stop()
    }
}

// call ids are random, so they aren't part of the contract
private suspend fun DefaultClientWebSocketSession.receiveTree(): JsonElement =
    JsonObject(Json.parseToJsonElement((incoming.receive() as Frame.Text).readText()).jsonObject - "id")

private fun fixtureTree(
    name: String,
): JsonElement = JsonObject(Json.parseToJsonElement(fixture(name)).jsonObject - "id")

private fun assertProtocolMismatch(
    event: Message,
) {
    assertIs<OperationException>(event, "unexpected event $event")
    assertContains(event.exception.message.orEmpty(), "protocol version")
}

private fun fixture(
    name: String,
    edit: (payload: MutableMap<String, JsonElement>) -> Unit,
): String {
    val packet = Json.parseToJsonElement(fixture(name)).jsonObject
    val payload = packet.getValue("payload").jsonObject.toMutableMap().apply(edit)

    return JsonObject(packet + ("payload" to JsonObject(payload))).toString()
}

private fun fixture(
    name: String,
): String = requireNotNull(ProtocolContractTest::class.java.getResource("/protocol/$name")) { "no fixture $name" }.readText()
