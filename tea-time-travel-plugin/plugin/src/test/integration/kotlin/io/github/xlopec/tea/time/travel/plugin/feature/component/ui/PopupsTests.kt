package io.github.xlopec.tea.time.travel.plugin.feature.component.ui

import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.text.AnnotatedString
import io.github.xlopec.tea.time.travel.plugin.data.TestUserValue
import io.github.xlopec.tea.time.travel.plugin.environment.TestPlatform
import kotlin.test.assertEquals
import org.junit.Test

class PopupsTests {

    @Test
    fun `value popup items show the shortcuts of their actions`() {
        val dependencies = PopupDependencies(::toReadableStringShort, NoClipboard, TestPlatform())

        assertEquals(
            listOf("\$Copy", "TeaTimeTravel.JumpToStateTypeSource"),
            valuePopup(TestUserValue, dependencies).map(PopupItem::shortcutActionId),
        )
    }
}

private object NoClipboard : ClipboardManager {
    override fun getText(): AnnotatedString? = null

    override fun setText(
        annotatedString: AnnotatedString,
    ) = Unit
}
