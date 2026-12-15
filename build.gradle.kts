import com.android.build.api.dsl.LibraryExtension
import com.diffplug.gradle.spotless.SpotlessExtension
import dev.detekt.gradle.Detekt
import dev.detekt.gradle.extensions.DetektExtension
import kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.spotless) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.protobuf) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.kover) apply false
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
}

// Coverage gate for the core modules (docs/REFACTOR_PLAN.md R4.1).
val coreCoverageModules = setOf(":core:model", ":core:data", ":core:sensor", ":core:tracking")
val CORE_COVERAGE_MIN_PERCENT = 70
val performanceModules = setOf(":benchmark", ":baselineprofile")

// Shared configuration for every module: static analysis, formatting and the Android library
// defaults. Application-only settings (signing, release shrinking, version) stay in :app.
subprojects {
    apply(plugin = "dev.detekt")
    apply(plugin = "com.diffplug.spotless")
    if (path !in performanceModules) apply(plugin = "org.jetbrains.kotlinx.kover")

    if (path !in performanceModules) configure<KoverProjectExtension> {
        reports {
            filters {
                excludes {
                    androidGeneratedClasses()
                    // Generated Hilt/Room/proto/resource code is not application logic.
                    classes(
                        "*_Factory",
                        "*_Factory$*",
                        "*_Impl",
                        "*_Impl$*",
                        "*_MembersInjector",
                        "hilt_aggregated_deps.*",
                        "*.di.HiltWrapper_*",
                        "*.BuildConfig",
                        "*.R",
                        "*.R$*",
                        "*.settings.Settings",
                        "*.settings.Settings$*",
                        "*.settings.SettingsProto",
                        "*.settings.AppIconVariant",
                        "*.settings.AppIconVariant$*",
                        // Android framework wrapper around Health Connect; sync rules are covered by
                        // HealthConnectSyncTest with a fake gateway.
                        "com.stopokhod.app.core.data.health.AndroidHealthConnectGateway",
                    )
                }
            }
            if (project.path == ":core:tracking") {
                filters {
                    excludes {
                        // Android framework entry points (Service, BroadcastReceiver, sensor session
                        // glue) are exercised on the emulator; their logic is covered through the
                        // extracted StepSourceController/StepRecorder/StepBuffer/StepNotification.
                        classes(
                            "com.stopokhod.app.core.tracking.StepCounterService",
                            "com.stopokhod.app.core.tracking.StepCounterService$*",
                            "com.stopokhod.app.core.tracking.StepTrackingSession",
                            "com.stopokhod.app.core.tracking.StepTrackingSession$*",
                            "com.stopokhod.app.core.tracking.TrackingForegroundKt",
                            "com.stopokhod.app.core.tracking.BootReceiver",
                            "com.stopokhod.app.core.tracking.BootReceiver$*",
                            "com.stopokhod.app.core.tracking.DayChangeReceiver",
                        )
                    }
                }
            }
            if (project.path in coreCoverageModules) {
                verify {
                    rule {
                        minBound(CORE_COVERAGE_MIN_PERCENT)
                    }
                }
            }
        }
    }

    configure<DetektExtension> {
        buildUponDefaultConfig = true
        parallel = true
        config.setFrom(rootProject.files("config/detekt/detekt.yml"))
        baseline = rootProject.file("config/detekt/baseline.xml")
    }

    tasks.withType<Detekt>().configureEach {
        jvmTarget = JvmTarget.JVM_17.target
    }

    // Modules without their own tests are valid (for example a pure manifest/resources module).
    tasks.withType<Test>().configureEach {
        failOnNoDiscoveredTests = false
    }

    configure<SpotlessExtension> {
        kotlin {
            target("src/**/*.kt")
            ktlint()
        }
        kotlinGradle {
            target("*.gradle.kts")
            ktlint()
        }
    }

    plugins.withId("com.android.library") {
        extensions.configure<LibraryExtension> {
            compileSdk = 37
            compileSdkMinor = 2

            defaultConfig {
                minSdk = 26
            }

            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }

            testOptions {
                unitTests.isReturnDefaultValues = true
                unitTests.isIncludeAndroidResources = true
            }

            lint {
                abortOnError = true
                // Both languages are a product requirement, not a nice-to-have.
                error += setOf("MissingTranslation", "HardcodedText")
            }
        }
    }
}
