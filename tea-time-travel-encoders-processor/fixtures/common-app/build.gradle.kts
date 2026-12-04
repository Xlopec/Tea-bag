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
                implementation(projects.teaTimeTravel)
                implementation(projects.teaTimeTravelEncodersProcessor.fixtures.commonFeature)
            }
        }

        commonTest {
            dependencies {
                implementation(libs.kotlin.test)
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
