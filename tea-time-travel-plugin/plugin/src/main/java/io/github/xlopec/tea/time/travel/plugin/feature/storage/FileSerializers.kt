package io.github.xlopec.tea.time.travel.plugin.feature.storage

import arrow.core.Either
import io.github.xlopec.tea.time.travel.plugin.feature.notification.ComponentExportFailure
import io.github.xlopec.tea.time.travel.plugin.feature.notification.ComponentExportResult
import io.github.xlopec.tea.time.travel.plugin.feature.notification.ComponentExportSuccess
import io.github.xlopec.tea.time.travel.plugin.feature.notification.ComponentImportFailure
import io.github.xlopec.tea.time.travel.plugin.feature.notification.ComponentImportResult
import io.github.xlopec.tea.time.travel.plugin.feature.notification.ComponentImportSuccess
import io.github.xlopec.tea.time.travel.plugin.integration.FileException
import io.github.xlopec.tea.time.travel.plugin.model.DebuggableComponent
import io.github.xlopec.tea.time.travel.plugin.util.foldSuper
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

internal suspend fun export(
    file: File,
    debugState: DebuggableComponent
): ComponentExportResult =
    withContext(IO) {
        Either.catch {
            file.writeText(debugState.toJsonObject().toString())
            ComponentExportSuccess(debugState.id, file)
        }.mapLeft {
            ComponentExportFailure(debugState.id, FileException("Couldn't export session to file $file", it, file))
        }.foldSuper()
    }

internal suspend fun import(
    file: File
): ComponentImportResult =
    withContext(IO) {
        Either.catch {
            ComponentImportSuccess(file, Json.parseToJsonElement(file.readText()).jsonObject.toComponentDebugState())
        }.mapLeft {
            ComponentImportFailure(FileException("Couldn't import session from ${file.absolutePath}", it, file))
        }.foldSuper()
    }

// ids come from the debugged app, so characters some file systems reject or treat as separators are replaced
internal fun File.generateFileNameForExport(
    id: ComponentId,
    timestamp: LocalDateTime = LocalDateTime.now()
) = File(this, "${id.value.replace(UnsafeFileNameChars, "_")} session on ${ExportTimestampFormat.format(timestamp)}.json")

private val UnsafeFileNameChars = Regex("""[<>:"/\\|?*]""")
private val ExportTimestampFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss")
