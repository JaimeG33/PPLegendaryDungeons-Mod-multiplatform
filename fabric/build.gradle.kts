plugins {
    id("com.gradleup.shadow")
    id("dev.architectury.loom")
    id("architectury-plugin")
}

architectury {
    platformSetupLoomIde()
    fabric()
}

loom {
    enableTransitiveAccessWideners.set(true)
    silentMojangMappingsLicense()

    runs {
        named("client") {
            vmArg("-Xms2G")
            vmArg("-Xmx6G")
        }
    }
}

val shadowCommon: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    minecraft("net.minecraft:minecraft:${property("minecraft_version")}")
    mappings(loom.officialMojangMappings())

    modImplementation(
        "net.fabricmc:fabric-loader:${property("fabric_loader_version")}"
    )
    modImplementation(
        "net.fabricmc.fabric-api:fabric-api:${property("fabric_api_version")}"
    )
    modImplementation(
        "net.fabricmc:fabric-language-kotlin:${property("fabric_kotlin_version")}"
    )
    modImplementation(
        "dev.architectury:architectury-fabric:${property("architectury_api_version")}"
    )

    modImplementation("com.cobblemon:fabric:${property("cobblemon_version")}")

    // Development convenience only; not bundled into the published mod.
    modRuntimeOnly("maven.modrinth:modmenu:11.0.3")
    if (providers.gradleProperty("fight_or_flight_dev_enabled").orNull.toBoolean()) {
        modRuntimeOnly("maven.modrinth:9s6osm5g:${property("fight_or_flight_cloth_config_fabric_version_id")}")
        modRuntimeOnly("maven.modrinth:cTdIg5HZ:${property("fight_or_flight_fabric_version_id")}")
    }

    modRuntimeOnly(
        "io.wispforest:accessories-fabric:${property("accessories_version")}"
    )
    modRuntimeOnly(
        "maven.modrinth:SszvX85I:${property("mega_showdown_fabric_version_id")}"
    )

    implementation(project(":common", configuration = "namedElements"))
    "developmentFabric"(
        project(":common", configuration = "namedElements")
    )
    shadowCommon(
        project(":common", configuration = "transformProductionFabric")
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

        filesMatching("fabric.mod.json") {
            expand(project.properties)
        }
    }

    jar {
        archiveBaseName.set("cobblemon-eld")
        archiveClassifier.set("fabric-dev-slim")
    }

    shadowJar {
        archiveBaseName.set("cobblemon-eld")
        archiveClassifier.set("fabric-dev-shadow")
        configurations = listOf(shadowCommon)
    }

    remapJar {
        dependsOn(shadowJar)
        inputFile.set(shadowJar.flatMap { it.archiveFile })
        archiveBaseName.set("cobblemon-eld")
        archiveVersion.set(project.version.toString())
        val cobblemonRelease = project.property("cobblemon_version").toString().substringBefore('+')
        archiveClassifier.set("fabric-mc${project.property("minecraft_version")}-cob$cobblemonRelease")
    }
}
