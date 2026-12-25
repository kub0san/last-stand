plugins {
    java
    id("xyz.jpenilla.run-paper") version "3.2.0"
}

group = "dev.laststand"
version = "0.1.0"
val packetEventsVersion = "2.15.1"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.codemc.io/repository/maven-releases/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.277-stable")
    // Runtime-required, never shaded: the server installs PacketEvents and owns its lifecycle.
    compileOnly("com.github.retrooper:packetevents-spigot:$packetEventsVersion")
    // BetterModel: external model/animation engine (Paper plugin, required at runtime). API is
    // compile-only — the BetterModel plugin owns the implementation and its classloader.
    compileOnly("io.github.toxicity188:bettermodel-bukkit-api:3.8.0")
    // Tests reference Bukkit types through PackManager; compileOnly is not on the test classpath.
    testImplementation("io.papermc.paper:paper-api:26.3.build.277-stable")
    testImplementation("com.github.retrooper:packetevents-spigot:$packetEventsVersion")
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly("io.github.toxicity188:bettermodel-bukkit-api:3.8.0")
}

java { toolchain.languageVersion.set(JavaLanguageVersion.of(25)) }

// Resolvable copy of the external PacketEvents artifact for the bundled runServer task.
val packetEventsRuntime = configurations.create("packetEventsRuntime") {
    isCanBeResolved = true
    dependencies.add(project.dependencies.create("com.github.retrooper:packetevents-spigot:$packetEventsVersion"))
}

// LastStand now requires PacketEvents, so the bundled runServer task needs it in run/plugins.
val copyPacketEvents = tasks.register<Copy>("copyPacketEvents") {
    from(packetEventsRuntime) {
        include("packetevents-spigot-*.jar")
        rename { "packetevents.jar" }
    }
    into(layout.projectDirectory.dir("run/plugins"))
}

val resourcePackZip = tasks.register<Zip>("resourcePackZip") {
    from("resourcepack")
    exclude("README.md")
    archiveFileName.set("laststand-resource-pack.zip")
    destinationDirectory.set(layout.buildDirectory.dir("generated/resourcepack"))
}

tasks {
    withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }
    test { useJUnitPlatform() }
    processResources {
        from(resourcePackZip)
        val props = mapOf("version" to project.version)
        inputs.properties(props)
        filesMatching("plugin.yml") { expand(props) }
    }
    processTestResources { from(resourcePackZip) }
    runServer { minecraftVersion("26.3") }
}

tasks.named("runServer") { dependsOn(copyPacketEvents) }
