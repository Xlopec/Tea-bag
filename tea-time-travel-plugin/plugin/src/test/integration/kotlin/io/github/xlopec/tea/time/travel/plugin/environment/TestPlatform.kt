package io.github.xlopec.tea.time.travel.plugin.environment

import io.github.xlopec.tea.time.travel.plugin.feature.component.ui.PopupItem
import io.github.xlopec.tea.time.travel.plugin.feature.storage.ExportSessions
import io.github.xlopec.tea.time.travel.plugin.integration.ActionTooltip
import io.github.xlopec.tea.time.travel.plugin.integration.Platform
import io.github.xlopec.tea.time.travel.plugin.model.Type
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import java.awt.event.MouseEvent
import java.io.File
import kotlinx.collections.immutable.ImmutableSet

internal class TestPlatform : Platform {

    // every popup shown, newest last
    val popups = mutableListOf<List<PopupItem>>()
    var settingsOpened = 0
    var confirmsRemoval = true
    val removalConfirmations = mutableListOf<ComponentId>()

    override suspend fun chooseSessionFile(): File {
        TODO("Not yet implemented")
    }

    override suspend fun chooseExportSessionDirectory(ids: ImmutableSet<ComponentId>): ExportSessions? {
        TODO("Not yet implemented")
    }

    override fun navigateToSources(type: Type) {
        TODO("Not yet implemented")
    }

    override fun showPopup(
        items: List<PopupItem>,
        event: MouseEvent?,
    ) {
        popups += items
    }

    override fun navigateToSettings() {
        settingsOpened++
    }

    override fun actionTooltip(
        actionId: String,
    ) = ActionTooltip("$actionId text", "$actionId shortcut")

    override suspend fun confirmRemoval(
        id: ComponentId,
    ): Boolean {
        removalConfirmations += id
        return confirmsRemoval
    }
}
