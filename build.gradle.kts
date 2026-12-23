plugins {
    kotlin("jvm") version "2.4.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
    id("org.jetbrains.compose") version "1.13.0"
}

group = "app.txttopdf"
version = "1.0"

val platform = if (System.getProperty("os.name").startsWith("Windows")) "windows-x64" else "linux-x64"

dependencies {
    implementation("org.jetbrains.compose.desktop:desktop-jvm-$platform:1.13.0")
    implementation("org.jetbrains.compose.material3:material3:1.13.0")
    implementation("io.github.vinceglb:filekit-dialogs:0.17.1") // the system's own file dialogs
    implementation("net.java.dev.jna:jna:5.19.1") // dark title bar on Windows
    runtimeOnly("org.slf4j:slf4j-nop:2.0.17") // no console messages from the dialog library

    testImplementation(kotlin("test"))
    testImplementation("org.apache.pdfbox:pdfbox:3.0.5")
}

kotlin {
    jvmToolchain(21)
}

tasks.processResources {
    val appVersion = version.toString()
    inputs.property("version", appVersion)
    filesMatching("app.properties") { expand("version" to appVersion) }
}

tasks.test {
    useJUnitPlatform()
}

/** Collects the program and all libraries for the release packages in build/release-libs. */
tasks.register<Sync>("releaseLibs") {
    val libraries = configurations.runtimeClasspath.get().incoming.artifacts
    // Some libraries of different groups have the same file name, so the group is put in front
    val names = libraries.resolvedArtifacts.map { all ->
        all.associate { it.file.path to "${it.id.componentIdentifier.displayName.substringBefore(':')}-${it.file.name}" }
    }
    from(tasks.jar) { rename { "app.jar" } }
    from(libraries.artifactFiles)
    eachFile { names.get()[file.path]?.let { name = it } }
    into(layout.buildDirectory.dir("release-libs"))
}

compose.desktop {
    application {
        mainClass = "app.txttopdf.MainKt"
        jvmArgs("--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED")

        // ./gradlew createDistributable builds a ready-to-run program folder on the own computer
        nativeDistributions {
            packageName = "TXT-to-PDF-Desktop"
            packageVersion = "$version.0"
            modules(
                "java.instrument", "jdk.accessibility", "jdk.charsets", "jdk.localedata", "jdk.net",
                "jdk.security.auth", "jdk.unsupported",
            )
            windows { iconFile = file("packaging/windows/icon.ico") }
            linux { iconFile = file("packaging/linux/icon.png") }
        }
    }
}
