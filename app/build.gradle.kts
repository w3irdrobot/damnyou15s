import javax.xml.parsers.DocumentBuilderFactory

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.ktlint)
}

android {
    namespace = "io.github.w3irdrobot.damnyou15s"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    // Matches the build tools the Nix dev shell provides.
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "io.github.w3irdrobot.damnyou15s"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Each instrumented test starts from a fresh install's empty database.
        testInstrumentationRunnerArguments["clearPackageData"] = "true"
    }

    buildFeatures {
        compose = true
        // Settings shows the version name.
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
    }

    lint {
        warningsAsErrors = true
        abortOnError = true
        // These checks compare our pinned versions with what Google Maven,
        // Maven Central, and the Play SDK Index offer today. With warnings as
        // errors, a library publishing a release would fail `check` on a
        // commit that did not change. Upgrades are a deliberate change instead.
        disable +=
            setOf(
                "NewerVersionAvailable",
                "GradleDependency",
                "AndroidGradlePluginVersion",
                "KtxExtensionAvailable",
                "OutdatedLibrary",
                "RiskyLibrary",
                "PlaySdkIndexNonCompliant",
                "PlaySdkIndexVulnerability",
                "PlaySdkIndexGenericIssues",
                "PlaySdkIndexDeprecated",
            )
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        allWarningsAsErrors = true
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

ktlint {
    version = libs.versions.ktlint.cli
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.navigation.compose)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    ksp(libs.room.compiler)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestUtil(libs.androidx.test.orchestrator)
}

val checkMovementSeed =
    tasks.register<Exec>("checkMovementSeed") {
        group = "verification"
        description = "Checks that the bundled movement catalog matches its generator."
        workingDir(rootDir)
        commandLine("python3", "scripts/generate-movement-seed.py", "--check")
    }

tasks.named("check") {
    dependsOn(checkMovementSeed)
}

// The connected test task reports success when the test worker finds no
// device and runs nothing, so a green connectedCheck alone proves nothing.
val checkConnectedTestsRan =
    tasks.register("checkConnectedTestsRan") {
        group = "verification"
        description = "Fails when the instrumented test run executed no tests."
        val resultsDir = layout.buildDirectory.dir("outputs/androidTest-results/connected/debug")
        doLast {
            val resultFiles =
                resultsDir
                    .get()
                    .asFile
                    .listFiles { file -> file.name.startsWith("TEST-") && file.extension == "xml" }
                    .orEmpty()
            if (resultFiles.isEmpty()) {
                throw GradleException("No instrumented test results found; was a device connected?")
            }
            val documentBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            val testCount = resultFiles.sumOf { documentBuilder.parse(it).getElementsByTagName("testcase").length }
            if (testCount == 0) {
                throw GradleException("The instrumented test run executed 0 tests; see ${resultFiles.joinToString()}")
            }
            logger.lifecycle("Instrumented tests executed: $testCount")
        }
    }

tasks.matching { it.name == "connectedDebugAndroidTest" }.configureEach {
    finalizedBy(checkConnectedTestsRan)
}
