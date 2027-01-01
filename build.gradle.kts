plugins {
    application
    id("org.openjfx.javafxplugin") version "0.1.0"
}

group = "com.matt"
version = "0.1.0"

repositories {
    mavenCentral()
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(26)
    }
}

javafx {
    version = "26.0.2"
    modules = listOf("javafx.controls")
}

// Small programs used while developing, such as building the dictionary; not part of the app.
val tools: SourceSet = sourceSets.create("tools")

dependencies {
    implementation("com.google.code.gson:gson:2.14.0")
    // Reading Anki decks (.apkg): their notes are in an SQLite database, which newer Anki
    // versions also compress with zstd.
    implementation("org.xerial:sqlite-jdbc:3.49.1.0")
    implementation("com.github.luben:zstd-jni:1.5.7-22")
    "toolsImplementation"("com.google.code.gson:gson:2.14.0")

    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
    mainClass = "com.matt.flashcards.FlashcardsApp"
    // JavaFX and the SQLite driver (for Anki decks) load native libraries.
    applicationDefaultJvmArgs = listOf("--enable-native-access=javafx.graphics,ALL-UNNAMED")
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-Xlint:all")
}

tasks.test {
    useJUnitPlatform()
    // The SQLite driver (for Anki decks) loads its own native library.
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

// Turns the JMdict and KRADFILE downloads (from github.com/scriptin/jmdict-simplified) into the
// compact dictionary the app uses. Run once when updating the dictionary:
//   gradlew buildDictionary -Pjmdict=<jmdict-eng.json> -Pkradfile=<kradfile.json>
tasks.register<JavaExec>("buildDictionary") {
    group = "build"
    description = "Rebuilds the dictionary resource from JMdict and KRADFILE JSON files."
    classpath = tools.runtimeClasspath
    mainClass = "com.matt.flashcards.tools.BuildDictionary"
    val jmdict = providers.gradleProperty("jmdict")
    val kradfile = providers.gradleProperty("kradfile")
    val output = file("src/main/resources/com/matt/flashcards/dictionary.tsv.gz")
    argumentProviders.add(CommandLineArgumentProvider {
        listOf(jmdict.get(), kradfile.get(), output.path)
    })
}

// Packaging: turn the app into a Windows program with its own .exe, using the JDK's jpackage tool.

val appName = "Japanese Flashcards"
val packagingDir = layout.buildDirectory.dir("packaging")
val jdkHome = javaToolchains.launcherFor {
    languageVersion = JavaLanguageVersion.of(26)
}.map { it.metadata.installationPath.asFile }

// jpackage builds a Java runtime that includes JavaFX from the JavaFX jars (the module path),
// and puts the app jar and its other libraries in the app folder (the classpath).
val preparePackagingInputs = tasks.register<Sync>("preparePackagingInputs") {
    into(packagingDir.map { it.dir("inputs") })
    into("app") {
        from(tasks.jar)
        from(configurations.runtimeClasspath) { exclude("javafx-*") }
    }
    into("javafx") {
        from(configurations.runtimeClasspath) { include("javafx-*") }
    }
}

val packageApp = tasks.register<Exec>("packageApp") {
    group = "distribution"
    description = "Builds a standalone Windows app folder with $appName.exe in build/packaging/image."
    dependsOn(preparePackagingInputs)
    val inputs = packagingDir.get().dir("inputs")
    val imageDir = packagingDir.get().dir("image")
    doFirst { delete(imageDir) }
    executable = jdkHome.get().resolve("bin/jpackage").path
    args(
        "--type", "app-image",
        "--name", appName,
        "--app-version", version.toString(),
        "--icon", file("src/main/packaging/app.ico").path,
        "--dest", imageDir.asFile.path,
        "--input", inputs.dir("app").asFile.path,
        "--main-jar", tasks.jar.get().archiveFileName.get(),
        "--main-class", application.mainClass.get(),
        "--module-path", inputs.dir("javafx").asFile.path,
        "--add-modules", "javafx.controls,jdk.unsupported,java.net.http,java.desktop,java.sql",
        "--java-options", "--enable-native-access=javafx.graphics,ALL-UNNAMED",
        "--jlink-options", "--strip-debug --no-header-files --no-man-pages",
    )
}

// Copies the app into the user's programs folder and puts a shortcut on their desktop.
tasks.register<Exec>("installDesktopApp") {
    group = "distribution"
    description = "Installs $appName for the current Windows user and adds a desktop shortcut."
    dependsOn(packageApp)
    val imageDir = packagingDir.get().dir("image/$appName").asFile.path
    val installDir = System.getenv("LOCALAPPDATA") + "\\Programs\\$appName"
    executable = "powershell"
    args(
        "-NoProfile", "-ExecutionPolicy", "Bypass",
        "-File", file("src/main/packaging/install-desktop-app.ps1").path,
        "-ImageDir", imageDir,
        "-InstallDir", installDir,
        "-AppName", appName,
    )
}
