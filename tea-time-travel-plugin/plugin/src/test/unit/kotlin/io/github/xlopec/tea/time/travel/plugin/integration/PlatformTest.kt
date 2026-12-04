package io.github.xlopec.tea.time.travel.plugin.integration

import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.keymap.KeymapManager
import com.intellij.openapi.keymap.KeymapUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class PlatformTest : BasePlatformTestCase() {

    fun `test action tooltip shows the action text and its shortcut in the active keymap`() {
        assertEquals(
            ActionTooltip("Start Time Travel Server", KeymapUtil.getShortcutText(activeShortcut("TeaTimeTravel.StartServer"))),
            platform().actionTooltip("TeaTimeTravel.StartServer"),
        )
    }

    fun `test action tooltip of an action without a shortcut shows only the action text`() {
        assertEquals(ActionTooltip("Import Time Travel Session", null), platform().actionTooltip("TeaTimeTravel.ImportSession"))
    }

    private fun activeShortcut(
        actionId: String,
    ) = KeymapManager.getInstance().activeKeymap.getShortcuts(actionId).first()

    private fun platform() = Platform(project, Logger.getInstance(PlatformTest::class.java))
}
