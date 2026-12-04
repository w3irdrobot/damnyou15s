import javax.xml.parsers.DocumentBuilderFactory

// Release versions come from the tag the release workflow builds: RELEASE_VERSION
// is the tag without its leading "v" (MAJOR.MINOR.PATCH). Local builds default
// to 0.1.0. versionCode packs the three parts into one number so it grows
// monotonically with the version; minor and patch must stay below 100.
val releaseVersion = System.getenv("RELEASE_VERSION") ?: "0.1.0"
val versionMatch =
    Regex("""(0|[1-9][0-9]*)\.(0|[1-9][0-9]?)\.(0|[1-9][0-9]?)""").matchEntire(releaseVersion)
        ?: throw GradleException("RELEASE_VERSION must look like MAJOR.MINOR.PATCH, got: $releaseVersion")
val (major, minor, patch) = versionMatch.destructured
val maxVersionCode = 2_100_000_000L
val packedVersionCode = major.toIntOrNull()?.let { it * 10_000L + minor.toInt() * 100 + patch.toInt() }
val computedVersionCode =
    packedVersionCode?.takeIf { it in 1..maxVersionCode }?.toInt()
        ?: throw GradleException(
            "RELEASE_VERSION must give a versionCode between 1 and $maxVersionCode: $releaseVersion",
        )

fun envOrNull(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }

val releaseKeystorePath = envOrNull("RELEASE_KEYSTORE_PATH")
val releaseKeystorePassword = envOrNull("RELEASE_KEYSTORE_PASSWORD")
val releaseKeyAlias = envOrNull("RELEASE_KEY_ALIAS")
val releaseKeyPassword = envOrNull("RELEASE_KEY_PASSWORD")

// With no settings, build unsigned. A partial set is a configuration error.
val releaseSigningSettings =
    mapOf(
        "RELEASE_KEYSTORE_PATH" to releaseKeystorePath,
        "RELEASE_KEYSTORE_PASSWORD" to releaseKeystorePassword,
        "RELEASE_KEY_ALIAS" to releaseKeyAlias,
        "RELEASE_KEY_PASSWORD" to releaseKeyPassword,
    )
val missingSigningSettings = releaseSigningSettings.filterValues { it == null }.keys
if (missingSigningSettings.size in 1 until releaseSigningSettings.size) {
    val missing = missingSigningSettings.joinToString()
    throw GradleException(
        "Incomplete release signing environment; missing: $missing. Set all signing variables or none.",
    )
}

// Instrumented tests use debug by default. With -PtestBuildType=release,
// the minified build retains shared Kotlin, coroutines, Compose, and AndroidX
// APIs, plus app classes including Room entities, repositories, and persisted
// movement and unit enums. The on-device smoke walk checks R8 on the shipped APK.
val instrumentedTestBuildType = providers.gradleProperty("testBuildType").orElse("debug").get()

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
        versionCode = computedVersionCode
        versionName = releaseVersion
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Each instrumented test starts from a fresh install's empty database.
        testInstrumentationRunnerArguments["clearPackageData"] = "true"
    }

    signingConfigs {
        releaseKeystorePath?.let { path ->
            create("release") {
                storeType = "PKCS12"
                storeFile = file(path)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (instrumentedTestBuildType == "release") {
                proguardFiles("proguard-test-support.pro")
                testProguardFiles("proguard-androidTest.pro")
            }
        }
    }

    buildFeatures {
        compose = true
        // Settings shows the version name.
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
        testBuildType = instrumentedTestBuildType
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
    if (instrumentedTestBuildType == "release") {
        // SetRowTest's createComposeRule launches ComponentActivity in the target app.
        add("releaseImplementation", libs.compose.ui.test.manifest)
    }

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

val checkReleaseSigning =
    tasks.register<Exec>("checkReleaseSigning") {
        group = "verification"
        description = "Runs the release signing script tests."
        workingDir(rootDir)
        commandLine("python3", "scripts/test-sign-release.py")
    }

tasks.named("check") {
    dependsOn(checkMovementSeed, checkReleaseSigning)
}

// The connected test task reports success when the test worker finds no
// device and runs nothing, so a green connectedCheck alone proves nothing.
fun registerCheckConnectedTestsRan(
    name: String,
    variant: String,
) = tasks.register(name) {
    group = "verification"
    description = "Fails when the $variant instrumented test run executed no tests."
    val resultsDir = layout.buildDirectory.dir("outputs/androidTest-results/connected/$variant")
    doLast {
        val resultFiles =
            resultsDir
                .get()
                .asFile
                .listFiles { file -> file.name.startsWith("TEST-") && file.extension == "xml" }
                .orEmpty()
        if (resultFiles.isEmpty()) {
            throw GradleException("No $variant instrumented test results found; was a device connected?")
        }
        val documentBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val testCount = resultFiles.sumOf { documentBuilder.parse(it).getElementsByTagName("testcase").length }
        if (testCount == 0) {
            throw GradleException(
                "The $variant instrumented test run executed 0 tests; see ${resultFiles.joinToString()}",
            )
        }
        logger.lifecycle("Instrumented tests executed: $testCount")
    }
}

// checkConnectedTestsRan keeps its name and covers the debug variant; the
// release variant has its own check so the minified build cannot slip through.
val checkConnectedTestsRan = registerCheckConnectedTestsRan("checkConnectedTestsRan", "debug")
val checkConnectedReleaseTestsRan = registerCheckConnectedTestsRan("checkConnectedReleaseTestsRan", "release")

tasks.matching { it.name == "connectedDebugAndroidTest" }.configureEach {
    finalizedBy(checkConnectedTestsRan)
}
tasks.matching { it.name == "connectedReleaseAndroidTest" }.configureEach {
    finalizedBy(checkConnectedReleaseTestsRan)
}
