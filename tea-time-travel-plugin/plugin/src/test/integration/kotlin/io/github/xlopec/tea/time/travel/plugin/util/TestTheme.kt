package io.github.xlopec.tea.time.travel.plugin.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import org.jetbrains.jewel.intui.standalone.theme.IntUiTheme
import org.jetbrains.jewel.ui.icon.LocalNewUiChecker
import org.jetbrains.jewel.ui.icon.NewUiChecker

private data object TestNewUiChecker : NewUiChecker {
    override fun isNewUi(): Boolean = false
}

@Composable
fun TestTheme(
    content: @Composable () -> Unit
) {
    IntUiTheme(isDark = true) {
        CompositionLocalProvider(LocalNewUiChecker provides TestNewUiChecker) {
            content()
        }
    }
}
