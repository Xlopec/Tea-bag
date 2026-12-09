package io.github.xlopec.tea.time.travel.plugin.feature.settings

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.ui.UIUtil
import io.github.xlopec.tea.time.travel.plugin.model.toInt
import io.github.xlopec.tea.time.travel.plugin.util.isDetailedToStringEnabled
import io.github.xlopec.tea.time.travel.plugin.util.maxSnapshots
import io.github.xlopec.tea.time.travel.plugin.util.properties
import javax.swing.JCheckBox
import javax.swing.JComponent
import javax.swing.JSpinner

class PluginSettingsTest : BasePlatformTestCase() {

    fun `test settings page isn't modified right after it's opened`() {
        val settings = PluginSettings(project)
        settings.reset()

        assertFalse(settings.isModified)
    }

    fun `test applied settings are stored even when nothing listens to them`() {
        val settings = PluginSettings(project)
        val root = settings.createComponent()

        root.find<JCheckBox>().first().isSelected = !project.properties.isDetailedToStringEnabled
        root.find<JSpinner>().single().value = project.properties.maxSnapshots.toInt() + 1
        val expected = root.find<JCheckBox>().first().isSelected to root.find<JSpinner>().single().value
        settings.apply()

        assertEquals(expected, project.properties.isDetailedToStringEnabled to project.properties.maxSnapshots.toInt())
        assertFalse(settings.isModified)
    }
}

private inline fun <reified T : JComponent> JComponent.find(): List<T> = UIUtil.findComponentsOfType(this, T::class.java)
