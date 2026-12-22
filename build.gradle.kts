plugins {
    id("org.openstreetmap.josm").version("0.8.2")
    id("java")
}

repositories {
    mavenCentral()
}

dependencies {
    testImplementation("org.junit.jupiter:junit-jupiter:5.14.5")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.14.5")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
    options.encoding = "UTF-8"
}

tasks.named<Test>("test") {
    useJUnitPlatform()
    systemProperty("java.awt.headless", "true")
    testLogging {
        events("passed", "skipped", "failed")
    }
}

val josmJvmArgs = listOf(
    "--add-exports=java.base/sun.security.action=ALL-UNNAMED",
    "--add-exports=java.desktop/com.sun.imageio.plugins.jpeg=ALL-UNNAMED",
    "--add-exports=java.desktop/com.sun.imageio.spi=ALL-UNNAMED"
)
tasks.runJosm { jvmArgs(josmJvmArgs) }
tasks.debugJosm { jvmArgs(josmJvmArgs) }

tasks.compileJava_testedJosm {
    destinationDirectory = layout.buildDirectory.dir("comp")
}

josm {
    pluginName = "JOSM.Strava.Heatmap"
    debugPort = 3627
    // Another JOSM version can be tested with: ./gradlew test -PjosmVersion=19545
    josmCompileVersion = providers.gradleProperty("josmVersion").getOrElse("19700")
    manifest {
        author = "Maratkuls Kosojevs"
        description = "Sign in to Strava in a browser window and get the Strava Global Heatmap as an imagery layer. Expired heatmap links are renewed the same way."
        iconPath = "images/stravaheatmap.svg"
        mainClass = "org.openstreetmap.josm.plugins.stravaheatmap.StravaHeatmapPlugin"
        minJosmVersion = "19017"
        minJavaVersion = 17
        canLoadAtRuntime = true
    }
}
