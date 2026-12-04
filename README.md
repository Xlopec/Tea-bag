[![Maven Central](https://img.shields.io/maven-central/v/io.github.xlopec/tea-core?style=plastic&versionPrefix=1.0.0-alpha14)](https://mvnrepository.com/artifact/io.github.xlopec/tea-core)
[![Jetbrains Market Place](https://img.shields.io/jetbrains/plugin/d/14254)](https://plugins.jetbrains.com/plugin/14254-time-travel-debugger)

# TEA Bag

<img align="right" alt="Tea Bag Logo" height="200px" src="res/tea-bag-logo.png">

Tea Bag is a simple implementation of [TEA](https://guide.elm-lang.org/architecture/)
architecture written in Kotlin. This library is based on Kotlin's coroutines, extensively uses
extension-based approach and supports many targets including ```jvm```, ```js```, ```wasmJs```, ```ios```, ```macos```, ```tvos```,
```watchos```, ```linux``` and ```mingw```.

This library is designed to be a lightweight, simple, and multiplatform-first implementation of
the TEA architecture. It provides a minimal set of abstractions to build TEA app

## Quick Sample

Nothing special: we just need to code our initializer, resolver (`tracker` function),
updater (`computeNewState` function), and UI (`renderSnapshot` function). After that, we should pass
them to an appropriate `Component` builder overload.

```kotlin
@file:OptIn(ExperimentalTeaApi::class)

package io.github.xlopec.counter

import io.github.xlopec.tea.core.*
import kotlinx.coroutines.runBlocking

/**Async initializer, provides initial state*/
suspend fun initializer(): Initial<Int, Int> = Initial(0)

/**Some tracker*/
fun track(
  event: Snapshot<Int, Int, Int>,
  ctx: ResolveCtx<Int>,
) {
  ctx sideEffect { println("Track: \"$event\"") }
}

/**App logic, for now it just adds delta to count and returns this as result*/
fun add(
  delta: Int,
  counter: Int,
): Update<Int, Int> = (counter + delta) command delta

/**Some UI, e.g. console*/
suspend fun display(
  snapshot: Snapshot<*, *, *>,
) {
  println("Display: $snapshot")
}

fun main() = runBlocking {
  // Somewhere at the application level
  val component = Component(
    initializer = ::initializer,
    resolver = ::track,
    updater = ::add,
    scope = this,
  )
  // UI = component([message1, message2, ..., message N])
  component(+1, +2, -3).collect(::display)
}
```

The sample above will print the following:

```text
Display: Initial(currentState=0, commands=[])
Track: "Regular(currentState=1, commands=[1], previousState=0, message=1)"
Track: "Initial(currentState=0, commands=[])"
Track: "Regular(currentState=3, commands=[2], previousState=1, message=2)"
Track: "Regular(currentState=0, commands=[-3], previousState=3, message=-3)"
Display: Regular(currentState=1, commands=[1], previousState=0, message=1)
Display: Regular(currentState=3, commands=[2], previousState=1, message=2)
Display: Regular(currentState=0, commands=[-3], previousState=3, message=-3)
```

Real-world examples include [Android](https://github.com/Xlopec/Tea-bag/tree/master/samples/app) and
[iOS](https://github.com/Xlopec/Tea-bag/tree/master/samples/iosApp) app samples that use the same application component
and share common entities, application, and navigation logic.
[IntelliJ plugin](https://github.com/Xlopec/Tea-bag/tree/master/tea-time-travel-plugin) is built on top of the library
as well.

For more info, visit the [Wiki](https://github.com/Xlopec/Tea-bag/wiki) page.

## Main Features

- **Multiplatform** this library supports ```jvm```, ```js```, ```wasmJs```, ```ios```, ```macos```, ```tvos```, ```watchos```, ```linux```
  and ```mingw``` targets
- **Scalability** it is build on the top of a simple idea of having pure functions that operate on
  plain data separated from impure one. Those functions are building blocks and form testable
  components that can be combined to build complex applications
- **Simplicity** component implementation resides in a single file
- **Extensibility** additional functionality and API is implemented as component extensions which
  means you can easily add your own
- **Debugger** [Intellij debugger plugin](https://plugins.jetbrains.com/plugin/14254-time-travel-debugger)
  is available for this library, though it's not production ready yet

## Gradle

Add the dependency:

```kotlin
implementation("io.github.xlopec:tea-core:[version]")
implementation("io.github.xlopec:tea-compose:[version]")
implementation("io.github.xlopec:tea-async:[version]")
implementation("io.github.xlopec:tea-async-compose:[version]")
implementation("io.github.xlopec:tea-navigation:[version]")
```

Make sure that you have `mavenCentral()` in the list of repositories.

## Plugin

<p align="center">
  <img alt="Demo" src="res/demo.gif">
</p>

Plugin is available on [JetBrains marketplace](https://plugins.jetbrains.com/plugin/14254-time-travel-debugger)

### Debugging a component

A debuggable component shows the plugin its messages, states and commands and lets you preview, restart from and replay
past snapshots. The plugin has to understand the app's values, and there are two ways to tell the library how to encode
them:

- **Generated encoders**, no app type needs annotating. Run the KSP processor in every module declaring app types and
  in the module creating the component, then mark an interface naming the component's types:

  ```kotlin
  plugins {
      id("com.google.devtools.ksp")
  }

  dependencies {
      implementation("io.github.xlopec:tea-time-travel:[version]")
      // multiplatform modules add it per target, e.g. kspAndroid, kspIosArm64
      ksp("io.github.xlopec:tea-time-travel-encoders-processor:[version]")
  }
  ```

  ```kotlin
  @GenerateEncoders
  internal interface AppEncoders : Encoders<Message, AppState, Command>

  val component = Component(
      id = ComponentId("app"),
      initializer = initializer,
      resolver = resolver,
      updater = updater,
      scope = scope,
      url = Url("http://10.0.2.2:8080"),
      encoders = AppEncoders(),
  )
  ```

  Modules declaring app types need neither `tea-time-travel` nor the KSP option, only `kotlinx-serialization-json`.
  Data classes, objects and sealed types of libraries the app's classes hold are encoded too, values of other library
  classes, e.g. dates, show as their string representation. The KSP options `tea.encoders.include` and
  `tea.encoders.exclude` take comma separated patterns of qualified class names, `*` standing for one segment and `**`
  for any, to keep services and the like out, e.g. `**.network.**, **Impl`; they show as their string representation
  then. The generated object is named after the module, e.g. `SharedAppLibEncoders`. Only when two modules of different
  builds share a name, rename one with the KSP option `tea.encoders.module`, a Kotlin identifier, e.g.
  `arg("tea.encoders.module", "CoreUi")` names it `CoreUiEncoders`.

  The generated factory takes hand written encoders that override the generated ones, later ones win:

  ```kotlin
  AppEncoders(mapOf(Secret::class to { _, _ -> JsonPrimitive("***") }))
  ```

  To create the encoders in common code of a multiplatform module, run the processor with `kspCommonMainMetadata` and
  add its output to `commonMain`. Common code can't discover the encoders of other modules, so name them with the
  `tea.encoders.module` option and pass them explicitly, e.g. `AppEncoders(FeatureEncoders.types)` for a feature module
  setting it to `Feature`.
- **kotlinx.serialization**, for apps whose types are `@Serializable` already: pass
  `serializers = Serializers(Message.serializer(), AppState.serializer(), Command.serializer())` instead.

## Main Modules

- **tea-core** - contains core types along with basic component implementation
- **tea-compose** - contains Compose Multiplatform integration
- **tea-async** - generic state containers (`Loadable`, `Paginatable`) for modelling the
  lifecycle of asynchronous operations (network fetches, form submissions, paginated lists, …)
- **tea-async-compose** - Compose helpers for building UI from `Loadable` and `Paginatable`
  values. Exposes slot-based dispatchers (`Loadable`, `Paginatable`) and their `LazyListScope`
  variants (`loadableItems`, `paginatableItems`) that route each state of the container to its
  own composable slot
- **tea-navigation** - contains navigation extensions as well as predictive back navigation for iOS target
- **tea-time-travel** - contains debuggable version of the component
- **tea-time-travel-encoders-processor** - KSP processor generating encoders that show the debugger an app's values
  without annotating its types, see `GenerateEncoders`
- **tea-time-travel-protocol** - contains debug protocol types definitions

## How to build and run

The plugin is a separate Gradle build in `tea-time-travel-plugin`, so opening this repo doesn't download an IDE. It
builds against `tea-core` and `tea-time-travel-protocol` from this repo. Open `tea-time-travel-plugin` in the IDE to
work on the plugin.

To build the plugin from sources, use the ```cd tea-time-travel-plugin && ./gradlew buildPlugin``` command.
The installable plugin will be located in the ```tea-time-travel-plugin/plugin/build/distributions``` directory.

To run IntelliJ IDEA with the installed plugin, use the ```cd tea-time-travel-plugin && ./gradlew runIde```
command.

To build the Android app sample, run ```./gradlew :samples:app:assembleDefaultDebug``` or ```./gradlew :samples:app:assembleRemoteDebug```.
The last command assembles a debuggable version of the application that connects to the currently running instance of
the debugger (will try connecting to http://localhost:8080).

To debug the iOS app sample, run the ```iosApp Remote``` scheme of ```samples/iosApp/iosApp.xcodeproj``` on a simulator.
It builds the debuggable version the same way, the ```iosApp``` scheme builds the regular one. The project needs Xcode 27 or newer.

## Planned features and TODOs

- Re-implement client-server communication protocol from scratch.
- Release v1.0.0.
- Add GitHub Wiki.
- Rework component builders and possibly replace them with some kind of DSL.
- Add keyboard shortcuts for the plugin; consider improving plugin UX.

## Contribution

Contributions are more than welcome. If something cannot be done, is not convenient, or does not work -
create an issue or PR.
