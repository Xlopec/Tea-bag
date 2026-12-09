package io.github.xlopec.tea.time.travel.plugin.integration

import com.intellij.ide.DataManager
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.keymap.KeymapUtil
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.wm.IdeFocusManager
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiClass
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.ui.awt.RelativePoint
import com.intellij.util.PsiNavigateUtil
import com.intellij.util.concurrency.AppExecutorUtil
import io.github.xlopec.tea.time.travel.plugin.feature.component.ui.PopupItem
import io.github.xlopec.tea.time.travel.plugin.feature.settings.PluginSettings
import io.github.xlopec.tea.time.travel.plugin.feature.storage.ExportSessions
import io.github.xlopec.tea.time.travel.plugin.model.Type
import io.github.xlopec.tea.time.travel.plugin.util.chooseFile
import io.github.xlopec.tea.time.travel.plugin.util.javaPsiFacade
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import java.awt.event.MouseEvent
import java.io.File
import java.util.concurrent.CancellationException
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal interface Platform {

    suspend fun chooseSessionFile(): File

    suspend fun chooseExportSessionDirectory(
        ids: ImmutableSet<ComponentId>,
    ): ExportSessions?

    fun navigateToSources(
        type: Type
    )

    // shows the popup at the press, or at the focused component without one, e.g. when a key opens it
    fun showPopup(
        items: List<PopupItem>,
        event: MouseEvent?,
    )

    fun navigateToSettings()

    // closing a component drops its snapshots
    suspend fun confirmRemoval(
        id: ComponentId,
    ): Boolean

    // read when shown, so it follows keymap changes
    fun actionTooltip(
        actionId: String,
    ): ActionTooltip
}

internal data class ActionTooltip(
    val text: String,
    val shortcut: String?,
)

internal fun Platform(
    project: Project,
    logger: Logger,
): Platform = PlatformImpl(project, logger)

// modal dialogs spin a nested event loop, showing them from Compose's dispatcher re-enters it and crashes Compose,
// so they're shown on the IDE's EDT dispatcher instead
private class PlatformImpl(
    private val project: Project,
    private val logger: Logger,
) : Platform {

    override suspend fun chooseSessionFile(): File = withContext(Dispatchers.EDT) {
        project.chooseFile(
            FileChooserDescriptorFactory.createSingleFileDescriptor("json")
                .withRoots(listOfNotNull(project.baseVirtualDir))
                .withTitle("Choose Session to Import")
        )
    }

    override suspend fun chooseExportSessionDirectory(ids: ImmutableSet<ComponentId>): ExportSessions? = withContext(Dispatchers.EDT) {
        // if there is no ambiguity regarding what session we should store - don't show chooser popup
        val exportSelection = if (ids.size > 1) chooseComponentsForExport(ids.toList()) else ids

        if (exportSelection.isNotEmpty()) {
            ExportSessions(exportSelection, chooseExportSessionDir())
        } else {
            null
        }
    }

    // looking a class up is too slow for the EDT, so it happens in the background and navigation back on the EDT
    override fun navigateToSources(type: Type) {
        ReadAction.nonBlocking<PsiClass?> {
            project.javaPsiFacade.findClass(type.name, GlobalSearchScope.projectScope(project))
        }
            .inSmartMode(project)
            .finishOnUiThread(ModalityState.nonModal()) { psiClass -> psiClass?.let(PsiNavigateUtil::navigate) }
            .submit(AppExecutorUtil.getAppExecutorService())
            .onError { th -> if (th !is CancellationException) logger.warn("Can't find sources of $type", th) }
    }
    override fun showPopup(
        items: List<PopupItem>,
        event: MouseEvent?,
    ) {
        val actions = items.map { item ->
            DumbAwareAction.create(item.text, item.icon) { item.onClick() }
                .apply { item.shortcutActionId?.let(ActionManager.getInstance()::getAction)?.let(::copyShortcutFrom) }
        }

        val popup = JBPopupFactory.getInstance()
            .createActionGroupPopup(
                null,
                DefaultActionGroup(actions),
                DataManager.getInstance().getDataContext(event?.component ?: IdeFocusManager.getInstance(project).focusOwner),
                JBPopupFactory.ActionSelectionAid.SPEEDSEARCH,
                false,
            )

        // a popup opened by a key has no press to show it at
        if (event == null) popup.showInFocusCenter() else popup.show(RelativePoint(event))
    }

    override fun navigateToSettings() = ApplicationManager.getApplication().invokeLater {
        ShowSettingsUtil.getInstance().showSettingsDialog(project, PluginSettings::class.java)
    }

    override suspend fun confirmRemoval(
        id: ComponentId,
    ): Boolean = withContext(Dispatchers.EDT) {
        Messages.showOkCancelDialog(
            project,
            "Closing ${id.value} deletes its snapshots.",
            "Close Component",
            "Close",
            Messages.getCancelButton(),
            Messages.getQuestionIcon(),
        ) == Messages.OK
    }

    override fun actionTooltip(
        actionId: String,
    ): ActionTooltip {
        val action = ActionManager.getInstance().getAction(actionId)
        return ActionTooltip(action.templateText, KeymapUtil.getFirstKeyboardShortcutText(action).ifEmpty { null })
    }

    private val Project.baseVirtualDir: VirtualFile?
        get() = basePath?.let(LocalFileSystem.getInstance()::findFileByPath)

    private fun chooseExportSessionDir() =
        project.chooseFile(
            FileChooserDescriptorFactory.createSingleFolderDescriptor()
                .withFileFilter(VirtualFile::isDirectory)
                .withRoots(listOfNotNull(project.baseVirtualDir))
                .withTitle("Choose Directory to Save Session")
        )

    private fun chooseComponentsForExport(
        sessionIds: List<ComponentId>,
    ): List<ComponentId> {
        val option = Messages.showChooseDialog(
            project,
            "Select which session to export",
            "Export Session",
            null,
            arrayOf("All", *sessionIds.map(ComponentId::value).toTypedArray()),
            "All"
        )

        return when (option) {
            // cancel
            -1 -> listOf()
            // all
            0 -> sessionIds
            else -> sessionIds.subList(option - 1, option)
        }
    }
}
