plugins {
    java
}

group = "io.github.drizefrize0"
version = "0.23.0"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.extendedclip.com/releases/")
    maven("https://maven.enginehub.org/repo/")
}

val paperVersion: String by project

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperVersion")
    // Optional: %vetocore_...% placeholders for TAB. Only used when PlaceholderAPI is installed.
    compileOnly("me.clip:placeholderapi:2.11.6")
    // WorldGuard regions for the rentable houses. Only used when WorldGuard is installed. Not transitive: WorldEdit pins
    // library versions that clash with Paper's.
    for (lib in listOf("worldguard:worldguard-bukkit:7.0.9", "worldguard:worldguard-core:7.0.9",
            "worldedit:worldedit-bukkit:7.2.15", "worldedit:worldedit-core:7.2.15")) {
        compileOnly("com.sk89q.$lib") { isTransitive = false }
    }

    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    // Paper ships its own SQLite driver at runtime; tests need one too.
    testImplementation("org.xerial:sqlite-jdbc:3.47.1.0")
    // Gson comes with Paper at runtime; the stats tests need it too.
    testImplementation("com.google.code.gson:gson:2.11.0")
    // Paper parses plugin.yml with SnakeYAML; the plugin.yml test uses it too.
    testImplementation("org.yaml:snakeyaml:2.3")
}

tasks.test {
    useJUnitPlatform()
}

tasks.processResources {
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}

tasks.jar {
    archiveFileName.set("VetoCore-${project.version}.jar")
}
