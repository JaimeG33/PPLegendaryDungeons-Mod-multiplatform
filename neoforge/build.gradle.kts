plugins {
    id("com.gradleup.shadow")
    id("dev.architectury.loom")
    id("architectury-plugin")
}

architectury {
    platformSetupLoomIde()
    neoForge()
}

loom {
    enableTransitiveAccessWideners.set(true)
    silentMojangMappingsLicense()

    // Architectury resolves PokemonEntity before NeoForge applies dependency ATs.
    // Mirror Cobblemon's rule on Loom's development Minecraft jar only.
    neoForge {
        accessTransformer(file("src/dev/cobblemon-access.cfg"))
    }
}

val shadowCommon: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    minecraft("net.minecraft:minecraft:${property("minecraft_version")}")
    mappings(loom.officialMojangMappings())
    neoForge("net.neoforged:neoforge:${property("neoforge_version")}")

    modImplementation(
        "dev.architectury:architectury-neoforge:${property("architectury_api_version")}"
    )

    modImplementation(
        "com.cobblemon:neoforge:${property("cobblemon_version")}"
    )

    forgeRuntimeLibrary(
        "thedarkcolour:kotlinforforge-neoforge:${property("kotlin_for_forge_version")}"
    ) {
        exclude("net.neoforged.fancymodloader", "loader")
    }

    /*
     * Accessories' Architectury NeoForge development setup does not always
     * expose all of its jar-in-jar libraries to the launch classpath.
     */
    forgeRuntimeLibrary("io.wispforest:endec:0.1.8")
    forgeRuntimeLibrary("io.wispforest.endec:gson:0.1.5")
    forgeRuntimeLibrary("io.wispforest.endec:netty:0.1.4")
    forgeRuntimeLibrary("io.wispforest.endec:jankson:0.1.5")

    /*
     * The Endec Jankson adapter references the Jankson 1.x API directly.
     */
    forgeRuntimeLibrary("blue.endless:jankson:1.2.3")

    modRuntimeOnly(
        "io.wispforest:accessories-neoforge:${property("accessories_version")}"
    )
    modRuntimeOnly(
        "maven.modrinth:SszvX85I:${property("mega_showdown_neoforge_version_id")}"
    )
    modRuntimeOnly(
        "maven.modrinth:AlzhH9hU:${property("skeletal_armor_stands_neoforge_version_id")}"
    )
    if (providers.gradleProperty("lootr_dev_enabled").orNull.toBoolean()) {
        val version = property("lootr_neoforge_version_id")
        val localJar = file("run/lootr-dev/$version.jar")
        modRuntimeOnly(if (localJar.isFile) files(localJar) else "maven.modrinth:EltpO5cN:$version")
    }
    if (providers.gradleProperty("fight_or_flight_dev_enabled").orNull.toBoolean()) {
        modRuntimeOnly("maven.modrinth:9s6osm5g:${property("fight_or_flight_cloth_config_neoforge_version_id")}")
        modRuntimeOnly("maven.modrinth:cTdIg5HZ:${property("fight_or_flight_neoforge_version_id")}")
    }

    implementation(project(":common", configuration = "namedElements"))
    "developmentNeoForge"(
        project(":common", configuration = "namedElements")
    ) {
        isTransitive = false
    }
    shadowCommon(
        project(":common", configuration = "transformProductionNeoForge")
    )

    testImplementation(
        "org.junit.jupiter:junit-jupiter-api:${property("junit_version")}"
    )
    testRuntimeOnly(
        "org.junit.jupiter:junit-jupiter-engine:${property("junit_version")}"
    )
}

tasks {
    processResources {
        inputs.property("version", project.version)

        filesMatching("META-INF/neoforge.mods.toml") {
            expand(project.properties)
        }
    }

    jar {
        archiveBaseName.set("cobblemon-eld")
        archiveClassifier.set("neoforge-dev-slim")
    }

    shadowJar {
        exclude("fabric.mod.json")
        archiveBaseName.set("cobblemon-eld")
        archiveClassifier.set("neoforge-dev-shadow")
        configurations = listOf(shadowCommon)
    }

    remapJar {
        dependsOn(shadowJar)
        inputFile.set(shadowJar.flatMap { it.archiveFile })
        archiveBaseName.set("cobblemon-eld")
        archiveVersion.set(project.version.toString())
        val cobblemonRelease = project.property("cobblemon_version").toString().substringBefore('+')
        archiveClassifier.set("neoforge-mc${project.property("minecraft_version")}-cob$cobblemonRelease")
    }
}
