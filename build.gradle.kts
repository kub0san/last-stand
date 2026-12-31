plugins {
    java
    jacoco
    id("xyz.jpenilla.run-paper") version "3.2.0"
}

group = "dev.laststand"
version = "0.1.0"
val packetEventsVersion = "2.15.1"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.codemc.io/repository/maven-releases/")
    maven("https://repo.onarandombox.com/multiverse-releases/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.278-stable")
    // Runtime-required, never shaded: the server installs PacketEvents and owns its lifecycle.
    compileOnly("com.github.retrooper:packetevents-spigot:$packetEventsVersion")
    // BetterModel: external model/animation engine (Paper plugin, required at runtime). API is
    // compile-only — the BetterModel plugin owns the implementation and its classloader.
    compileOnly("io.github.toxicity188:bettermodel-bukkit-api:3.9.0")
    // Optional Multiverse-Core integration (explicit world-provider: multiverse only). Compile
    // against its public API; never shade, bundle, or require it for the native Paper provider.
    compileOnly("org.mvplugins.multiverse.core:multiverse-core:5.9.0") { isTransitive = false }
    // Tests reference Bukkit types through PackManager; compileOnly is not on the test classpath.
    testImplementation("io.papermc.paper:paper-api:26.3.build.278-stable")
    testImplementation("com.github.retrooper:packetevents-spigot:$packetEventsVersion")
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-core:5.25.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly("io.github.toxicity188:bettermodel-bukkit-api:3.9.0")
}

java { toolchain.languageVersion.set(JavaLanguageVersion.of(25)) }

// Report-only coverage: no thresholds enforced. 0.8.16 officially supports Java 25+ class files.
jacoco { toolVersion = "0.8.16" }

val resourcePackZip = tasks.register<Zip>("resourcePackZip") {
    from("resourcepack")
    exclude("README.md")
    archiveFileName.set("laststand-resource-pack.zip")
    destinationDirectory.set(layout.buildDirectory.dir("generated/resourcepack"))
}

tasks {
    withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }
    test {
        useJUnitPlatform()
        finalizedBy("jacocoTestReport")
    }
    jacocoTestReport {
        reports {
            html.required.set(true)
            xml.required.set(true) // machine-readable output for future diff-coverage/PR tooling
        }
    }
    processResources {
        from(resourcePackZip)
        val props = mapOf("version" to project.version)
        inputs.properties(props)
        filesMatching("plugin.yml") { expand(props) }
    }
    processTestResources { from(resourcePackZip) }
    runServer { minecraftVersion("26.3") }
}

// PacketEvents is installed manually as the full shaded server plugin per the packaging decision.
