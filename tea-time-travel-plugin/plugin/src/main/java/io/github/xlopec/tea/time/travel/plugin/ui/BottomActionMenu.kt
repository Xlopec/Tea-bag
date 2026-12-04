package io.github.xlopec.tea.time.travel.plugin.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.xlopec.tea.time.travel.plugin.model.State
import io.github.xlopec.tea.time.travel.plugin.model.canExport
import io.github.xlopec.tea.time.travel.plugin.model.canStart
import io.github.xlopec.tea.time.travel.plugin.model.isStarted
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.ActionButton
import org.jetbrains.jewel.ui.component.Icon
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.Tooltip
import org.jetbrains.jewel.ui.icon.IntelliJIconKey
import org.jetbrains.jewel.ui.icons.AllIconsKeys

internal const val ImportButtonTag = "import button"
internal const val ExportButtonTag = "export button"
internal const val SettingsButtonTag = "settings button"
internal const val ServerActionButtonTag = "server action button"

@Composable
internal fun ActionsMenu(
    onImportSession: () -> Unit,
    onExportSession: () -> Unit,
    onServerAction: () -> Unit,
    onSettingsAction: () -> Unit,
    state: State,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End)
    ) {
        ActionButton(
            modifier = Modifier.testTag(SettingsButtonTag),
            icon = AllIconsKeys.Actions.InlayGear,
            contentDescription = "Settings",
            actionId = "TeaTimeTravel.OpenSettings",
            onClick = onSettingsAction,
        )

        ActionButton(
            modifier = Modifier.testTag(ImportButtonTag),
            icon = AllIconsKeys.ToolbarDecorator.Import,
            contentDescription = "Import session",
            actionId = "TeaTimeTravel.ImportSession",
            onClick = onImportSession,
        )

        ActionButton(
            modifier = Modifier.testTag(ExportButtonTag),
            icon = AllIconsKeys.ToolbarDecorator.Export,
            contentDescription = "Export session",
            actionId = "TeaTimeTravel.ExportSession",
            onClick = onExportSession,
            enabled = state.canExport,
        )

        ActionButton(
            modifier = Modifier.testTag(ServerActionButtonTag),
            icon = state.serverActionIcon,
            contentDescription = "Start/Stop server",
            actionId = if (state.isStarted) "TeaTimeTravel.StopServer" else "TeaTimeTravel.StartServer",
            onClick = onServerAction,
            enabled = state.isStarted || state.canStart,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ActionButton(
    modifier: Modifier,
    icon: IntelliJIconKey,
    contentDescription: String,
    actionId: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Tooltip(tooltip = { ActionTooltip(actionId) }) {
        ActionButton(
            modifier = modifier,
            enabled = enabled,
            onClick = onClick,
        ) {
            Icon(
                key = icon,
                contentDescription = contentDescription,
            )
        }
    }
}

@Composable
internal fun ActionTooltip(
    actionId: String,
) {
    val tooltip = LocalPlatform.current.actionTooltip(actionId)

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tooltip.text)
        tooltip.shortcut?.let { shortcut -> Text(shortcut, color = JewelTheme.globalColors.text.info) }
    }
}

private val State.serverActionIcon: IntelliJIconKey
    get() = if (server == null) AllIconsKeys.Actions.Execute else AllIconsKeys.Actions.Suspend
