# Crystal Caves dependency review

December 15, 2026 · Minecraft 1.21.1 · Fabric and NeoForge

**Implementation update.** The build now pins Architectury Loom 1.11.458 and Architectury Plugin 3.4.164. Fabric declares Java 21 and Loader 0.17.2 as minimums. Both manifests admit Mega Showdown 1.4 for [manual verification](../RELEASE_CHECKLIST.md). Development stays on 1.3.3. The original review follows.

## Player requirements

The shipping constraints live in [fabric.mod.json](../../fabric/src/main/resources/fabric.mod.json) and [neoforge.mods.toml](../../neoforge/src/main/resources/META-INF/neoforge.mods.toml). Gradle pins in [gradle.properties](../../gradle.properties) select the development environment. A player's effective minimum also depends on the other mods in their pack.

| Component | Proposed Fabric declaration | Proposed NeoForge declaration | Reason |
| --- | --- | --- | --- |
| Minecraft | `1.21.1` | `[1.21.1]` | Keep the target shared by both builds. |
| Java | `>=21` | `[21,)` | Make Fabric's inherited minimum explicit. Use Java 21 with the reviewed Cobblemon releases. |
| Loader | `fabricloader >=0.17.2` | `neoforge [21.1.214,21.2)` | Cobblemon already requires this Fabric minimum. Mega Showdown requires this NeoForge minimum. |
| Fabric API | `*` | — | Cobblemon 1.8.2–1.8.4 already require at least 0.116.6 for 1.21.1. |
| Architectury API | `>=13.0.8` | `[13.0.8,14)` | Mega Showdown requires 13.0.8. Both allow 13.0.12. |
| Cobblemon | `>=1.8.2 <1.9.0` | `[1.8.2,1.9.0)` | Keep the current bounds. Required mixins depend on internal task and entity methods. |
| Mega Showdown | `>=1.3.0 <1.5.0` | `[1.3.0,1.5.0)` | Consider raising the current exclusive 1.4.0 ceiling after manual verification. |

### Mega Showdown decision

The reviewed [Fabric 1.4](https://modrinth.com/mod/cobblemon-mega-showdown/version/ZyP6pGGc) and [NeoForge 1.4](https://modrinth.com/mod/cobblemon-mega-showdown/version/w1eAR0kY) jars target Cobblemon 1.8.4. They retain the relevant dependency floors and resources for the orbs, Deoxys Meteorite, Mega Stone, Blank Z, Max Mushroom, Zygarde Cell, Mega Site, Megaroid and Wishing Weald. Resource presence alone cannot confirm registry behavior.

Use 1.8.4 with Mega Showdown 1.3.3 as the comparison point for 1.4. Retain the [1.8.2 and 1.3.0 hotfix baseline](../testing/HOTFIX_1.1.3_VALIDATION.md). The numeric ranges also admit mismatched pairs. Fabric build suffixes cannot enforce the correct hotfix. Recommend exact pairs in release notes and verify 1.8.3 separately. If approved, update both manifests, the compatibility guide and release checklist together.

## Optional and indirect dependencies

| Integration | Review decision |
| --- | --- |
| Lootr | Keep optional. Pinned [Fabric](https://modrinth.com/mod/lootr/version/nar56EsW) and [NeoForge](https://modrinth.com/mod/lootr/version/SPOrIzX8) 1.11.38.127 builds support brushables. Fabric needs Cloth Config 15.0.127 or later. NeoForge needs 21.1.195 or later. Older versions may lack individual archaeology. The decorative overlay depends on Lootr internals. |
| Fight or Flight | Keep optional and off in development. The hook selector accepts exactly 0.11.4 and verifies method signatures. Other releases can load without the guards. Consider `>=0.11.4 <0.12.0` for hook selection only after reviewing behavior and signatures. Keep Cloth Config 15.0.140 for its development setup. |
| Accessories and owo-lib | Let Mega Showdown require Accessories 1.1.0-beta.52 or later. The reviewed beta.54 retains the owo-lib floors of 0.12.15.1+1.21 on Fabric and 0.12.15.0+1.21 on NeoForge. Retain the development Endec and Jankson libraries with Accessories. |
| Kotlin | Keep Fabric Language Kotlin 1.13.7 with Kotlin 2.2.21 and Kotlin for Forge 5.10.0. Cobblemon bundles Fabric Language Kotlin 1.13.6 in the reviewed jars. [Fabric Language Kotlin 1.14.4](https://modrinth.com/mod/fabric-language-kotlin/version/5gm6MHc3) needs Loader 0.19.5 or later, above the current 0.17.3 pin. |
| Mod Menu and JUnit | Development and test tools only. No player requirements. |

## Development stability

1. Replace the moving plugin coordinates in [the root build](../../build.gradle.kts) with their current published resolutions, [Architectury Loom 1.11.458](https://maven.architectury.dev/dev/architectury/loom/dev.architectury.loom.gradle.plugin/1.11.458/) and [Architectury Plugin 3.4.164](https://maven.architectury.dev/architectury-plugin/architectury-plugin.gradle.plugin/3.4.164/). Keep Gradle 8.14.3, Shadow 9.3.1 and Kotlin 2.2.21 together for now. [Gradle explains why snapshot contents can change](https://docs.gradle.org/current/userguide/dependency_locking.html).
2. Review the temporary Fabric warning mode separately. Lootr's Fabric jar uses static mixin remapping and Loom 1.14.7. The current exception is activated by its pinned ID but relaxes the version check across the Fabric module. Check every new dependency's manifest while it is enabled. Trial a coordinated toolchain upgrade on an isolated branch before removing the exception. [Loom handles development remapping](https://docs.fabricmc.net/develop/loom/).
3. Before each upgrade, inspect both loader manifests, Java and Kotlin floors, nested dependencies, mixin targets and referenced registry IDs. Classify each addition as mandatory, optional or development-only. Verify clean startup, world load, loot, maps, trades, Dig and multiplayer brushing on both loaders before advertising support.

### IntelliJ resource filtering

The December 15 refresh finished with a warning about `MatchingCopyAction`. Both loader scripts use Gradle resource filtering to expand the mod version. Existing processed Fabric and NeoForge metadata showed `1.1.3`. IntelliJ's native builder may not reproduce those filters. Keep **Build and run using → Gradle** in [IntelliJ Gradle settings](https://www.jetbrains.com/help/idea/work-with-gradle-projects.html). Investigate if Gradle fails, a packaged manifest retains a literal `${version}`, or the loader reports invalid metadata. The earlier Loom validation workaround addresses a separate failure.

**Evidence limits.** The audit compared source, cached artifacts, published dependency jars and existing logs. The maintainer reported a successful refresh and NeoForge launch. No new builds, automated tests or Minecraft sessions were run for this review. Proposed combinations still need gameplay verification.
