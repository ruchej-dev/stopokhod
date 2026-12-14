import dev.detekt.gradle.Detekt
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.detekt)
    alias(libs.plugins.spotless)
    alias(libs.plugins.ksp)
    alias(libs.plugins.protobuf)
    alias(libs.plugins.hilt)
}

// Release signing parameters live in keystore.properties (git-ignored).
val keystoreFile = rootProject.file("keystore.properties")
val keystoreProps =
    Properties().apply {
        if (keystoreFile.exists()) keystoreFile.inputStream().use { load(it) }
    }
val signingProperties = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
val hasReleaseSigning = signingProperties.all { !keystoreProps.getProperty(it).isNullOrBlank() }

// Fail early and with a clear message instead of packaging an unsigned release build.
if (!hasReleaseSigning && gradle.startParameter.taskNames.any { it.contains("release", ignoreCase = true) }) {
    throw GradleException(
        "Release signing is not configured. Create keystore.properties with " +
            signingProperties.joinToString() + " or run a debug build.",
    )
}

// Single source of truth for the app version (bump both values on every release).
val versionProps =
    Properties().apply {
        rootProject.file("version.properties").inputStream().use { load(it) }
    }

android {
    namespace = "com.stopokhod.app"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.stopokhod.app"
        minSdk = 26
        targetSdk = 36
        versionCode = versionProps.getProperty("versionCode").toInt()
        versionName = versionProps.getProperty("versionName")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    androidResources {
        // Ship only the locales the app actually supports (R0.3 / android-localization).
        localeFilters += listOf("en", "ru")
        // Generate the per-app language list from values-* directories (Android 13+).
        generateLocaleConfig = true
    }

    testOptions {
        // Robolectric-backed storage tests need the packaged resources.
        unitTests.isIncludeAndroidResources = true
        // android.util.Log in production code must not fail plain JVM tests.
        unitTests.isReturnDefaultValues = true
    }

    lint {
        abortOnError = true
        checkDependencies = true
        // Both languages are a product requirement, not a nice-to-have.
        error += setOf("MissingTranslation", "HardcodedText")
        // Legacy findings are tracked in the baseline; remove entries as they are fixed.
        baseline = file("lint-baseline.xml")
    }
}

ksp {
    // Schema JSON is the contract for migration tests: keep it in version control.
    arg("room.schemaLocation", "$projectDir/schemas")
}

protobuf {
    protoc {
        // Pinned compiler: generated code must match protobuf-javalite at runtime.
        artifact = "com.google.protobuf:protoc:${libs.versions.protobuf.get()}"
    }
    generateProtoTasks {
        all().configureEach {
            builtins {
                // Lite runtime: the full protobuf runtime is several times larger and unused here.
                create("java") { option("lite") }
            }
        }
    }
}

detekt {
    buildUponDefaultConfig = true
    parallel = true
    config.setFrom(rootProject.files("config/detekt/detekt.yml"))
    baseline = rootProject.file("config/detekt/baseline.xml")
}

tasks.withType<Detekt>().configureEach {
    jvmTarget = JvmTarget.JVM_17.target
}

spotless {
    kotlin {
        target("src/**/*.kt")
        ktlint()
    }
    kotlinGradle {
        target("*.gradle.kts")
        ktlint()
    }
}

// Compile and test against JDK 17 regardless of the JDK that launched the daemon.
// The Gradle daemon itself still has to run on a JDK supported by this Gradle version.
kotlin {
    jvmToolchain(17)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore)
    implementation(libs.protobuf.javalite)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    // Hilt 2.61 bundles a metadata reader capped at Kotlin 2.4; compileSdk uses Kotlin 2.5 metadata.
    annotationProcessor(libs.kotlin.metadata.jvm)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
