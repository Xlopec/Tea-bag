plugins {
    kotlin("multiplatform")
    alias(libs.plugins.ksp)
}

kotlin {
    jvm()
    iosSimulatorArm64()

    sourceSets {
        commonMain {
            // generated into common code, see the KSP wiring below
            kotlin.srcDir("build/generated/ksp/metadata/commonMain/kotlin")

            dependencies {
                implementation(libs.serialization.json)
            }
        }
    }
}

dependencies {
    add("kspCommonMainMetadata", projects.teaTimeTravelEncodersProcessor)
}

tasks.configureEach {
    if ((name.startsWith("compile") && name != "compileCommonMainKotlinMetadata") || name.endsWith("SourcesJar")) {
        dependsOn("kspCommonMainKotlinMetadata")
    }
}

ksp {
    // names the generated encoders, common code passes them explicitly
    arg("tea.encoders.module", "common feature")
}
