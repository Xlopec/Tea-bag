package io.github.xlopec.tea.time.travel.plugin.feature.storage

import arrow.core.Either
import com.intellij.ide.util.PropertiesComponent
import io.github.xlopec.tea.core.Sink
import io.github.xlopec.tea.core.effects
import io.github.xlopec.tea.time.travel.plugin.feature.notification.ComponentExportResult
import io.github.xlopec.tea.time.travel.plugin.feature.notification.ComponentImportResult
import io.github.xlopec.tea.time.travel.plugin.feature.notification.OperationException
import io.github.xlopec.tea.time.travel.plugin.integration.InternalException
import io.github.xlopec.tea.time.travel.plugin.integration.Message
import io.github.xlopec.tea.time.travel.plugin.integration.StoreCommand
import io.github.xlopec.tea.time.travel.plugin.util.settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

interface StorageResolver {
    context(_: Sink<Message>, _: CoroutineScope)
    fun resolveStoreCommand(
        command: StoreCommand,
    )
}

fun StorageResolver(
    properties: PropertiesComponent
): StorageResolver = StorageResolverImpl(properties)

private class StorageResolverImpl(
    private val properties: PropertiesComponent,
) : StorageResolver {

    context(_: Sink<Message>, _: CoroutineScope)
    override fun resolveStoreCommand(
        command: StoreCommand,
    ) {
        effects {
            when (command) {
                is DoExportSessions -> command.exportSettings()
                is DoImportSession -> command.import()
                is DoStoreSettings -> command.storeSettings()
                else -> error("can't get here")
            }
        }
    }

    private suspend fun DoExportSessions.exportSettings(): Set<ComponentExportResult> = coroutineScope {
        sessions.map { debugState -> async { export(dir.generateFileNameForExport(debugState.id), debugState) } }
            .mapTo(mutableSetOf()) { it.await() }
    }

    private suspend fun DoImportSession.import(): Set<ComponentImportResult> = setOf(import(file))

    private fun DoStoreSettings.storeSettings(): Set<OperationException> =
        Either.catch { properties.settings = settings }
            .mapLeft { OperationException(InternalException("Plugin couldn't store settings", it), this) }
            .fold({ it }, { null })
            .let(::setOfNotNull)
}
