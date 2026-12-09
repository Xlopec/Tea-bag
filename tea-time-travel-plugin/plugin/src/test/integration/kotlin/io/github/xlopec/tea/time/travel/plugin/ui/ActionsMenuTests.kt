package io.github.xlopec.tea.time.travel.plugin.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import io.github.xlopec.tea.time.travel.plugin.data.ComponentDebugStates
import io.github.xlopec.tea.time.travel.plugin.data.InvalidTestSettings
import io.github.xlopec.tea.time.travel.plugin.data.StartedTestServerStub
import io.github.xlopec.tea.time.travel.plugin.data.ValidTestSettings
import io.github.xlopec.tea.time.travel.plugin.environment.TestPlatform
import io.github.xlopec.tea.time.travel.plugin.model.Debugger
import io.github.xlopec.tea.time.travel.plugin.model.State
import io.github.xlopec.tea.time.travel.plugin.util.invoke
import io.github.xlopec.tea.time.travel.plugin.util.setTestContent
import kotlinx.collections.immutable.toPersistentMap
import org.junit.Rule
import org.junit.Test

class ActionsMenuTests {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `test action buttons displayed correctly given a valid stopped state`() = rule {
        setTestContent {
            ActionsMenu(
                onImportSession = {},
                onExportSession = {},
                onSettingsAction = {},
                onServerAction = {},
                state = State(ValidTestSettings),
            )
        }

        onNodeWithTag(ImportButtonTag).assertIsEnabled()
        onNodeWithTag(ExportButtonTag).assertIsNotEnabled()
        onNodeWithTag(ServerActionButtonTag).assertIsEnabled()
    }

    @Test
    fun `test action buttons displayed correctly given an invalid stopped state`() = rule {
        setTestContent {
            ActionsMenu(
                onImportSession = {},
                onExportSession = {},
                onSettingsAction = {},
                onServerAction = {},
                state = State(InvalidTestSettings),
            )
        }

        onNodeWithTag(ImportButtonTag).assertIsEnabled()
        onNodeWithTag(ExportButtonTag).assertIsNotEnabled()
        onNodeWithTag(ServerActionButtonTag).assertIsNotEnabled()
    }

    @Test
    fun `test action buttons displayed correctly given an empty started state`() = rule {
        setTestContent {
            ActionsMenu(
                onImportSession = {},
                onExportSession = {},
                onSettingsAction = {},
                onServerAction = {},
                state = State(debugger = Debugger(settings = ValidTestSettings), server = StartedTestServerStub),
            )
        }

        onNodeWithTag(ImportButtonTag).assertIsEnabled()
        onNodeWithTag(ExportButtonTag).assertIsNotEnabled()
        onNodeWithTag(ServerActionButtonTag).assertIsEnabled()
    }

    @Test
    fun `test action buttons displayed correctly given a non-empty started state`() = rule {
        setTestContent {
            val started = State(
                Debugger(ValidTestSettings, ComponentDebugStates().toMap().toPersistentMap()),
                StartedTestServerStub
            )

            ActionsMenu(
                onImportSession = {},
                onExportSession = {},
                onSettingsAction = {},
                onServerAction = {},
                state = started,
            )
        }

        onNodeWithTag(ImportButtonTag).assertIsEnabled()
        onNodeWithTag(ExportButtonTag).assertIsEnabled()
        onNodeWithTag(ServerActionButtonTag).assertIsEnabled()
    }

    @Test
    fun `when user hovers the server button of a stopped server then its tooltip shows the start action and its shortcut`() = rule {
        setActionsMenu(State(ValidTestSettings))

        hover(ServerActionButtonTag)

        awaitText("TeaTimeTravel.StartServer text")
        awaitText("TeaTimeTravel.StartServer shortcut")
    }

    @Test
    fun `when user hovers the server button of a running server then its tooltip shows the stop action and its shortcut`() = rule {
        setActionsMenu(State(debugger = Debugger(settings = ValidTestSettings), server = StartedTestServerStub))

        hover(ServerActionButtonTag)

        awaitText("TeaTimeTravel.StopServer text")
        awaitText("TeaTimeTravel.StopServer shortcut")
    }

    @Test
    fun `when user hovers the import button then its tooltip shows the import action`() = rule {
        setActionsMenu(State(ValidTestSettings))

        hover(ImportButtonTag)

        awaitText("TeaTimeTravel.ImportSession text")
    }

    @Test
    fun `when user hovers the export button then its tooltip shows the export action`() = rule {
        setActionsMenu(State(ValidTestSettings))

        hover(ExportButtonTag)

        awaitText("TeaTimeTravel.ExportSession text")
    }

    @Test
    fun `when user hovers the settings button then its tooltip shows the settings action`() = rule {
        setActionsMenu(State(ValidTestSettings))

        hover(SettingsButtonTag)

        awaitText("TeaTimeTravel.OpenSettings text")
    }

    private fun ComposeContentTestRule.setActionsMenu(
        state: State,
    ) = setTestContent {
        CompositionLocalProvider(LocalPlatform provides TestPlatform()) {
            ActionsMenu(
                onImportSession = {},
                onExportSession = {},
                onSettingsAction = {},
                onServerAction = {},
                state = state,
            )
        }
    }

    private fun ComposeContentTestRule.hover(
        tag: String,
    ) {
        onNodeWithTag(tag).performMouseInput { moveTo(center) }
    }

    private fun ComposeContentTestRule.awaitText(
        text: String,
    ) = waitUntil(TooltipTimeoutMillis) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
}

private const val TooltipTimeoutMillis = 5_000L
