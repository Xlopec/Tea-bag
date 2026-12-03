/*
 * MIT License
 *
 * Copyright (c) 2026. Maksym Oliinyk.
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package io.github.xlopec.tea.time.travel.encoders

import com.google.devtools.ksp.KspExperimental
import com.google.devtools.ksp.getAllSuperTypes
import com.google.devtools.ksp.isInternal
import com.google.devtools.ksp.isLocal
import com.google.devtools.ksp.isPublic
import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.processing.SymbolProcessorProvider
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSPropertyDeclaration
import com.google.devtools.ksp.symbol.KSType
import com.google.devtools.ksp.symbol.KSTypeAlias
import com.google.devtools.ksp.symbol.KSTypeParameter
import com.google.devtools.ksp.symbol.Modifier
import com.google.devtools.ksp.symbol.Origin
import com.google.devtools.ksp.symbol.Variance

/**
 * Creates the processor generating encoders of the classes a module declares, see GenerateEncoders
 */
public class EncodersProcessorProvider : SymbolProcessorProvider {
    override fun create(
        environment: SymbolProcessorEnvironment,
    ): SymbolProcessor = EncodersProcessor(environment.codeGenerator, environment.logger, environment.options)
}

// every module running the processor gets an object encoding the classes it declares, in a package all of them share,
// so an app module finds the objects of its dependencies there and wires them into the encoders it generates
private class EncodersProcessor(
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger,
    private val options: Map<String, String>,
) : SymbolProcessor {

    private var processed = false

    override fun process(
        resolver: Resolver,
    ): List<KSAnnotated> {
        if (processed) return emptyList()
        processed = true

        // the option only matters when two modules share a name
        val option = options[ModuleOption]

        if (option != null && !isModuleName(option)) {
            logger.error(
                "KSP option $ModuleOption names the generated object, so it must be an identifier, " +
                    "e.g. FixtureApp, but was \"$option\"",
            )
            return emptyList()
        }

        val module = option ?: moduleName(resolver).toIdentifier()
        val moduleEncoders = "${module}Encoders"
        val include = options[IncludeOption]?.let(::NamePatterns)
        val exclude = options[ExcludeOption]?.let(::NamePatterns)
        // the module decides which classes are state, services and the like read better as their string representation
        val isWanted = { declaration: KSClassDeclaration ->
            val name = declaration.qualifiedName!!.asString()

            include?.matches(name) != false && exclude?.matches(name) != true
        }
        val classes = resolver.getAllFiles().flatMap { file -> file.declarations }.flatMap(KSDeclaration::withNested)
            .filterIsInstance<KSClassDeclaration>()
            .filter { declaration -> declaration.isEncodable() && isWanted(declaration) }
            .toList()

        writeModuleEncoders(moduleEncoders, classes + libraryValueClasses(classes).filter(isWanted))
        resolver.getSymbolsWithAnnotation(GenerateEncoders).filterIsInstance<KSClassDeclaration>()
            .forEach { entryPoint -> writeEntryPoint(entryPoint, moduleEncoders, dependencyEncoders(resolver)) }

        return emptyList()
    }

    private fun writeModuleEncoders(
        name: String,
        classes: List<KSClassDeclaration>,
    ) {
        val entries = classes.joinToString(separator = "") { declaration -> declaration.encoderEntry() }
        // reading what an app declares may need its opt-ins, and deprecated properties hold state too
        val optIns = classes.flatMap(KSClassDeclaration::optInMarkers).distinct().sorted()
            .joinToString(prefix = "@file:OptIn(", postfix = ")\n") { marker -> "$marker::class" }
            .takeIf { optIn -> optIn != "@file:OptIn()\n" }
            .orEmpty()

        codeGenerator.createNewFile(Dependencies.ALL_FILES, GeneratedPackage, name).bufferedWriter().use { writer ->
            writer.write(
                """
                |// Generated by tea-time-travel, encodes the classes this module declares
                |$optIns@file:Suppress("DEPRECATION")
                |
                |package $GeneratedPackage
                |
                |public object $name {
                |    public val types: Map<kotlin.reflect.KClass<*>, $EncoderType> = mapOf(
                |$entries    )
                |}
                |
                """.trimMargin(),
            )
        }
    }

    private fun writeEntryPoint(
        entryPoint: KSClassDeclaration,
        moduleEncoders: String,
        dependencies: List<String>,
    ) {
        val encoders = entryPoint.getAllSuperTypes().firstOrNull { type ->
            type.declaration.qualifiedName?.asString() == "$Runtime.Encoders"
        }

        if (entryPoint.classKind != ClassKind.INTERFACE || encoders == null) {
            logger.error("@GenerateEncoders marks an interface extending Encoders", entryPoint)
            return
        }

        val (message, state, command) = encoders.arguments.map { argument -> argument.type!!.resolve().render() }
        val name = entryPoint.simpleName.asString()
        val visibility = if (entryPoint.isPublic()) "public" else "internal"
        val modules = (dependencies + "$GeneratedPackage.$moduleEncoders").joinToString { module -> "$module.types" }
        val packageName = entryPoint.packageName.asString()

        codeGenerator.createNewFile(Dependencies.ALL_FILES, packageName, "${name}Factory").bufferedWriter().use { writer ->
            writer.write(
                """
                |// Generated by tea-time-travel, encodes the classes of every module running the processor
                |package $packageName
                |
                |// overrides encode classes the modules' encoders don't or the way the app prefers, later ones win
                |$visibility fun $name(
                |    vararg overrides: Map<kotlin.reflect.KClass<*>, $Runtime.TypeEncoder>,
                |): $name = object : $name {
                |    private val encoders = $Runtime.Encoders<$message, $state, $command>(listOf($modules) + overrides)
                |
                |    override fun message(message: $message) = encoders.message(message)
                |
                |    override fun state(state: $state) = encoders.state(state)
                |
                |    override fun command(command: $command) = encoders.command(command)
                |}
                |
                """.trimMargin(),
            )
        }
    }

    @OptIn(KspExperimental::class)
    private fun moduleName(
        resolver: Resolver,
    ): String = resolver.getModuleName().asString()

    // objects other modules generated, their classes are on the classpath already
    @OptIn(KspExperimental::class)
    private fun dependencyEncoders(
        resolver: Resolver,
    ): List<String> = resolver.getDeclarationsFromPackage(GeneratedPackage)
        .filterIsInstance<KSClassDeclaration>()
        .filter { declaration -> declaration.classKind == ClassKind.OBJECT && declaration.origin != Origin.KOTLIN }
        .mapNotNull { declaration -> declaration.qualifiedName?.asString() }
        .toList()
}

private const val ModuleOption = "tea.encoders.module"
private const val IncludeOption = "tea.encoders.include"
private const val ExcludeOption = "tea.encoders.exclude"
private const val GeneratedPackage = "io.github.xlopec.tea.time.travel.generated"
private const val Runtime = "io.github.xlopec.tea.time.travel.component"
private const val GenerateEncoders = "$Runtime.GenerateEncoders"
private const val Json = "kotlinx.serialization.json"

// a plain function type, so modules declaring encoders needn't depend on tea-time-travel
private const val EncoderType = "(Any, (Any?) -> $Json.JsonElement) -> $Json.JsonElement"

// libraries rarely run the processor, so value classes of theirs the module's classes hold are encoded here too.
// Other library classes, e.g. dates or urls, read better as their string representation
private fun libraryValueClasses(
    classes: List<KSClassDeclaration>,
): List<KSClassDeclaration> {
    val found = mutableSetOf<String>()
    val result = mutableListOf<KSClassDeclaration>()
    val pending = ArrayDeque(classes.flatMap(KSClassDeclaration::heldTypes))

    while (pending.isNotEmpty()) {
        val type = pending.removeFirst().expanded()

        pending += type.arguments.mapNotNull { argument -> argument.type?.resolve() }

        val declaration = (type.declaration as? KSClassDeclaration)?.takeIf { declaration ->
            declaration.origin == Origin.KOTLIN_LIB &&
                declaration.isLibraryValue() &&
                found.add(declaration.qualifiedName!!.asString())
        }

        if (declaration != null) {
            declaration.getSealedSubclasses().forEach { subclass -> pending += subclass.asStarProjectedType() }

            if (declaration.isEncodable()) {
                result += declaration
                pending += declaration.heldTypes()
            }
        }
    }

    return result
}

// a property declared with a type alias holds a value of the aliased type
private fun KSType.expanded(): KSType = (declaration as? KSTypeAlias)?.type?.resolve()?.expanded() ?: this

private fun KSClassDeclaration.heldTypes(): List<KSType> =
    getAllProperties().filter(KSPropertyDeclaration::isEncodable).map { property -> property.type.resolve() }.toList()

private fun KSClassDeclaration.isLibraryValue(): Boolean =
    isPublic() &&
        LibraryPackagesLeftToRuntime.none { root -> packageName.asString().let { name -> name == root || name.startsWith("$root.") } } &&
        (Modifier.DATA in modifiers || classKind == ClassKind.OBJECT || Modifier.SEALED in modifiers)

// e.g. kotlin.Pair lives in the root package itself
private val LibraryPackagesLeftToRuntime = listOf("kotlin", "kotlinx", "java", "javax", "android")

private fun KSDeclaration.withNested(): Sequence<KSDeclaration> =
    sequenceOf(this) + ((this as? KSClassDeclaration)?.declarations?.flatMap(KSDeclaration::withNested) ?: emptySequence())

// generated code reads the properties of concrete classes it can see, their values are always of a concrete class
private fun KSClassDeclaration.isEncodable(): Boolean =
    (classKind == ClassKind.CLASS || classKind == ClassKind.OBJECT) &&
        !isCompanionObject &&
        !isLocal() &&
        Modifier.ABSTRACT !in modifiers &&
        Modifier.SEALED !in modifiers &&
        Modifier.EXPECT !in modifiers &&
        packageName.asString() != GeneratedPackage &&
        generateSequence<KSDeclaration>(this) { declaration -> declaration.parentDeclaration }
            .all { declaration -> declaration.isPublic() || declaration.isInternal() }

private fun KSClassDeclaration.encoderEntry(): String {
    val type = qualifiedName!!.asString()
    val cast = if (typeParameters.isEmpty()) type else typeParameters.joinToString(prefix = "$type<", postfix = ">") { "*" }
    val properties = getAllProperties().filter(KSPropertyDeclaration::isEncodable).joinToString(separator = "") { property ->
        val name = property.simpleName.asString()

        "                put(\"$name\", encode(value.`$name`))\n"
    }

    return """
        |        $type::class to { value: Any, encode: (Any?) -> $Json.JsonElement ->
        |            value as $cast
        |            $Json.buildJsonObject {
        |$properties                put("@type", $Json.JsonPrimitive("$type"))
        |            }
        |        },
        |
    """.trimMargin()
}

// state is what fields hold, other modules' internal properties aren't accessible
private fun KSPropertyDeclaration.isEncodable(): Boolean =
    extensionReceiver == null &&
        (hasBackingField || isLibraryConstructorProperty()) &&
        !isDelegated() &&
        !isInaccessiblyDeprecated() &&
        (isPublic() || (isInternal() && origin == Origin.KOTLIN))

// KSP doesn't always tell compiled properties have a backing field, e.g. ones of a library's sealed subclasses,
// a property the primary constructor declares has one
private fun KSPropertyDeclaration.isLibraryConstructorProperty(): Boolean =
    origin == Origin.KOTLIN_LIB &&
        (parentDeclaration as? KSClassDeclaration)?.primaryConstructor?.parameters.orEmpty().any { parameter ->
            (parameter.isVal || parameter.isVar) && parameter.name?.asString() == simpleName.asString()
        }

// a property deprecated with an error can't be read at all
private fun KSPropertyDeclaration.isInaccessiblyDeprecated(): Boolean = annotations.any { annotation ->
    annotation.annotationType.resolve().declaration.qualifiedName?.asString() == "kotlin.Deprecated" &&
        annotation.arguments.any { argument ->
            argument.name?.asString() == "level" &&
                argument.value.toString().let { level -> "ERROR" in level || "HIDDEN" in level }
        }
}

// opt-in markers the generated code reading the class has to opt into
private fun KSClassDeclaration.optInMarkers(): List<String> {
    val properties = getAllProperties().filter(KSPropertyDeclaration::isEncodable).toList()
    val types = properties.flatMap { property -> property.type.resolve().withArguments() }

    return (listOf<KSAnnotated>(this) + properties + types.map(KSType::declaration)).flatMap { annotated ->
        annotated.annotations.mapNotNull { annotation ->
            val marker = annotation.annotationType.resolve().declaration

            marker.qualifiedName?.asString()?.takeIf {
                marker.annotations.any { meta -> meta.shortName.asString() == "RequiresOptIn" }
            }
        }
    }
}

private fun KSType.withArguments(): List<KSType> =
    listOf(this) + arguments.mapNotNull { argument -> argument.type?.resolve() }.flatMap(KSType::withArguments)

private fun KSType.render(): String {
    val name = when (val declaration = declaration) {
        is KSTypeParameter -> declaration.name.asString()
        else -> declaration.qualifiedName!!.asString()
    }
    val arguments = if (arguments.isEmpty()) {
        ""
    } else {
        arguments.joinToString(prefix = "<", postfix = ">") { argument ->
            when (argument.variance) {
                Variance.STAR -> "*"
                Variance.COVARIANT -> "out ${argument.type!!.resolve().render()}"
                Variance.CONTRAVARIANT -> "in ${argument.type!!.resolve().render()}"
                Variance.INVARIANT -> argument.type!!.resolve().render()
            }
        }
    }

    return name + arguments + if (isMarkedNullable) "?" else ""
}

internal fun isModuleName(
    name: String,
): Boolean = name.matches(Regex("[A-Za-z_][A-Za-z0-9_]*"))

// module names Gradle gives, e.g. shared-app-lib, aren't identifiers
private fun String.toIdentifier(): String =
    split(Regex("[^A-Za-z0-9]+")).filter(String::isNotEmpty).joinToString(separator = "") { part ->
        part.replaceFirstChar(Char::uppercaseChar)
    }
