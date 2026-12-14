import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.io.File

plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
    id("org.jetbrains.compose")
    kotlin("plugin.compose")
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":core"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
}

compose.desktop {
    application {
        mainClass = "app.scorp.MainKt"

        // A player does not need a 4 GB heap. These caps keep the process around
        // 250 MB instead of letting the JVM grow to a quarter of system RAM.
        jvmArgs += listOf(
            "-Xmx256m",
            "-XX:MaxMetaspaceSize=192m",
            "-XX:MaxDirectMemorySize=64m",
            "-XX:+UseSerialGC",
            "-XX:TieredStopAtLevel=1",
        )

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "Scorp"
            packageVersion = "1.0.0"
            description = "Local music player"
            vendor = "Scorp"
        }
    }
}

/**
 * Builds the C++ engine and stages the shared library into app resources, so
 * `./gradlew run` works from a clean checkout. A missing cmake is reported,
 * not fatal: the app still starts and says the engine is unavailable.
 */
val buildNative by tasks.registering {
    group = "build"
    description = "Compiles engine/ and stages the library for this platform."

    doLast {
        val root = project.rootDir
        val engineDir = root.resolve("engine")
        if (!engineDir.exists()) {
            logger.warn("engine/ is missing, skipping the native build")
            return@doLast
        }

        val cmake = findOnPath("cmake")
        if (cmake == null) {
            logger.warn(
                "cmake was not found on PATH. Install CMake 3.20+ and re-run ./gradlew buildNative, " +
                    "or build with scripts/build-native.sh.",
            )
            return@doLast
        }

        val buildDir = engineDir.resolve("build")
        val configure = providers.exec {
            commandLine(cmake, "-S", engineDir.absolutePath, "-B", buildDir.absolutePath,
                "-DCMAKE_BUILD_TYPE=Release")
            isIgnoreExitValue = true
        }
        val configureResult = configure.result.get()
        if (configureResult.exitValue != 0) {
            logger.warn("cmake configure failed; the app will run without audio until this is fixed")
            return@doLast
        }

        val build = providers.exec {
            commandLine(cmake, "--build", buildDir.absolutePath, "--config", "Release", "--parallel")
            isIgnoreExitValue = true
        }
        if (build.result.get().exitValue != 0) {
            logger.warn("cmake build failed; the app will run without audio until this is fixed")
            return@doLast
        }

        val os = System.getProperty("os.name").lowercase()
        val arch = System.getProperty("os.arch").lowercase()
        val libName = when {
            os.contains("win") -> "scorp_engine.dll"
            os.contains("mac") -> "libscorp_engine.dylib"
            else -> "libscorp_engine.so"
        }
        val osTag = when {
            os.contains("win") -> "windows"
            os.contains("mac") -> "macos"
            else -> "linux"
        }
        val archTag = if (arch.contains("aarch64") || arch.contains("arm64")) "arm64" else "x64"

        val candidates = listOf(
            buildDir.resolve("Release").resolve(libName),
            buildDir.resolve(libName),
        )
        val built = candidates.firstOrNull { it.exists() }
        if (built == null) {
            logger.warn("the engine library was not produced at $buildDir")
            return@doLast
        }

        val dest = root.resolve("app/src/main/resources/native/$osTag-$archTag")
        dest.mkdirs()
        built.copyTo(dest.resolve(libName), overwrite = true)
        logger.lifecycle("staged ${dest.resolve(libName)}")
    }
}

fun findOnPath(command: String): String? {
    val isWindows = System.getProperty("os.name").lowercase().contains("win")
    val executable = if (isWindows) "$command.exe" else command
    return System.getenv("PATH").orEmpty()
        .split(File.pathSeparatorChar)
        .filter { it.isNotBlank() }
        .map { File(it, executable) }
        .firstOrNull { it.isFile && it.canExecute() }
        ?.absolutePath
}

tasks.named("processResources") {
    dependsOn(buildNative)
}

tasks.register("stageNative") {
    group = "build"
    description = "Alias for buildNative."
    dependsOn(buildNative)
}
