import java.awt.image.BufferedImage
import javax.imageio.ImageIO

plugins {
    id("dev.architectury.loom")
    id("architectury-plugin")
}

// Temporary item-only redesign markers. A replacement PNG at the normal source
// path automatically supersedes the generated preview without changing the model.
val builderIcons = tasks.register("generateBuilderIcons") {
    val texturePath = "assets/pp_legendarydungeons/textures/item"
    val source = layout.projectDirectory.dir("src/main/resources/$texturePath")
    val generated = layout.buildDirectory.dir("generated/builderIcons")
    inputs.dir(source)
    outputs.dir(generated)
    doLast {
        val icons = generated.get().dir(texturePath).asFile
        icons.mkdirs()
        val red = 0xFFFF0000.toInt()
        val checker = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB)
        for (y in 0..15) for (x in 0..15) {
            checker.setRGB(x, y, if ((x < 8) == (y < 8)) 0xFF000000.toInt() else 0xFFF800F8.toInt())
        }
        ImageIO.write(checker, "png", icons.resolve("builder_checker.png"))

        for (name in listOf("common_geode", "rare_geode", "secret_geode", "royal_geode",
                "dungeon_rule_parent", "dungeon_rule_zone")) {
            val output = icons.resolve("$name.png")
            if (source.file(output.name).asFile.exists()) {
                output.delete()
                continue
            }
            val original = ImageIO.read(source.file("${name}_legacy.png").asFile)
            // The rule icons are fully opaque. Leave their entire 16x16 design
            // intact inside a red border, scaling each pixel by an integer factor.
            val framed = name.startsWith("dungeon_rule_")
            val scale = if (framed) 7 else 1
            val inset = if (framed) 8 else 0
            val image = BufferedImage(original.width * scale + 2 * inset,
                original.height * scale + 2 * inset, BufferedImage.TYPE_INT_ARGB)
            for (y in 0 until image.height) for (x in 0 until image.width) {
                val pixel = if (x in inset until (image.width - inset) && y in inset until (image.height - inset))
                    original.getRGB((x - inset) / scale, (y - inset) / scale) else red
                image.setRGB(x, y, if ((pixel ushr 24) == 0) red else pixel)
            }
            ImageIO.write(image, "png", output)
        }
    }
}

sourceSets.main { resources.srcDir(builderIcons) }

architectury {
    common("fabric", "neoforge")
}

loom {
    silentMojangMappingsLicense()

    mixin {
        defaultRefmapName.set("pp_legendarydungeons-common-refmap.json")
    }
}

dependencies {
    minecraft("net.minecraft:minecraft:${property("minecraft_version")}")
    mappings(loom.officialMojangMappings())

    /*
     * Cobblemon's shared artifact contains Fabric @Environment metadata.
     * The loader is compile-only here so javac can resolve those annotation
     * types without packaging Fabric Loader into the common or NeoForge JAR.
     */
    compileOnly("net.fabricmc:fabric-loader:${property("fabric_loader_version")}")
    // Both loaders supply MixinExtras at runtime, as required by SAS.
    compileOnly("io.github.llamalad7:mixinextras-common:0.5.0")
    annotationProcessor("io.github.llamalad7:mixinextras-common:0.5.0")

    modImplementation(
        "dev.architectury:architectury:${property("architectury_api_version")}"
    )

    modImplementation("com.cobblemon:mod:${property("cobblemon_version")}") {
        isTransitive = false
    }

    // SAS 1.2.0's Fabric API jar was built with Loom 1.17.495.
    // Warning mode affects the entire module. Revisit when changing the pin.
    val sasVersion = property("skeletal_armor_stands_fabric_version_id")
    val loomVersionCheck = "loom.ignoreDependencyLoomVersionValidation"
    if (sasVersion == "HJhFchM1" && !project.hasProperty(loomVersionCheck)) {
        project.extensions.extraProperties.set(loomVersionCheck, "true")
    }
    modCompileOnly("maven.modrinth:AlzhH9hU:$sasVersion") {
        isTransitive = false
    }

    testImplementation(
        "org.junit.jupiter:junit-jupiter-api:${property("junit_version")}"
    )
    testRuntimeOnly(
        "org.junit.jupiter:junit-jupiter-engine:${property("junit_version")}"
    )
}
