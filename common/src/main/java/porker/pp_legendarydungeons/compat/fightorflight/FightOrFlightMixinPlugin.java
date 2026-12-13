package porker.pp_legendarydungeons.compat.fightorflight;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Selects optional hooks before either loader defines the Fight or Flight target classes. */
public final class FightOrFlightMixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOGGER = LoggerFactory.getLogger("pp_legendarydungeons");
    private static final String MOD_ID = "fightorflight";
    private static final String SUPPORTED_VERSION = "0.11.4";
    private static final String UTILS = "me.rufia.fightorflight.utils.PokemonUtils";
    private static final String CLAIMS = "me.rufia.fightorflight.utils.FOFTargetClaims";
    private static final String POKEMON = "Lcom/cobblemon/mod/common/entity/pokemon/PokemonEntity;";
    private static final String PRIORITY = "Lme/rufia/fightorflight/utils/FOFTargetPriority;";
    private static volatile String status = "unavailable";
    private boolean enabled;
    private boolean claimsApplied;
    private boolean combatApplied;

    @Override
    public void onLoad(String mixinPackage) {
        try {
            InstalledMod installed = installedMod();
            if (installed == null) {
                status = "absent";
                return;
            }
            String version = installed.version();
            if (!SUPPORTED_VERSION.equals(version)) {
                status = "unsupported " + version;
                LOGGER.warn("Fight or Flight {} is outside the reviewed dungeon compatibility version {}", version,
                        SUPPORTED_VERSION);
                return;
            }
            if (!expectedMethods(installed.resources())) {
                status = "hook signatures unavailable";
                LOGGER.warn("Fight or Flight {} signatures differ from the reviewed dungeon hooks", version);
                return;
            }
            enabled = true;
            status = "0.11.4 guards selected";
        } catch (ReflectiveOperationException | IOException | RuntimeException | LinkageError exception) {
            status = "hook discovery failed";
            LOGGER.warn("Fight or Flight dungeon hooks could not be selected: {}", exception.toString());
        }
    }

    public static String status() {
        return status;
    }

    private static InstalledMod installedMod() throws ReflectiveOperationException {
        ClassLoader loader = FightOrFlightMixinPlugin.class.getClassLoader();
        // Some NeoForge packs include Fabric Loader classes for compatibility. Prefer the actual Mixin service.
        if ("ModLauncher".equals(MixinService.getService().getName())) {
            Class<?> fml = Class.forName("net.neoforged.fml.loading.FMLLoader", false, loader);
            Object list = fml.getMethod("getLoadingModList").invoke(null);
            Object file = list.getClass().getMethod("getModFileById", String.class).invoke(list, MOD_ID);
            if (file == null) return null;
            Class<?> info = Class.forName("net.neoforged.neoforgespi.language.IModInfo", false, loader);
            for (Object mod : (List<?>) file.getClass().getMethod("getMods").invoke(file)) {
                if (MOD_ID.equals(info.getMethod("getModId").invoke(mod))) {
                    String version = info.getMethod("getVersion").invoke(mod).toString();
                    Object modFile = file.getClass().getMethod("getFile").invoke(file);
                    var findResource = modFile.getClass().getMethod("findResource", String[].class);
                    return new InstalledMod(version,
                            name -> (Path) findResource.invoke(modFile, (Object) name.split("/")));
                }
            }
            return null;
        }

        Class<?> fabric = Class.forName("net.fabricmc.loader.api.FabricLoader", false, loader);
        Object instance = fabric.getMethod("getInstance").invoke(null);
        Optional<?> container = (Optional<?>) fabric.getMethod("getModContainer", String.class).invoke(instance, MOD_ID);
        if (container.isEmpty()) return null;
        Class<?> modContainer = Class.forName("net.fabricmc.loader.api.ModContainer", false, loader);
        Class<?> metadata = Class.forName("net.fabricmc.loader.api.metadata.ModMetadata", false, loader);
        Class<?> version = Class.forName("net.fabricmc.loader.api.Version", false, loader);
        Object modMetadata = modContainer.getMethod("getMetadata").invoke(container.get());
        String versionString = (String) version.getMethod("getFriendlyString")
                .invoke(metadata.getMethod("getVersion").invoke(modMetadata));
        var findPath = modContainer.getMethod("findPath", String.class);
        return new InstalledMod(versionString, name ->
                (Path) ((Optional<?>) findPath.invoke(container.get(), name)).orElse(null));
    }

    private static boolean expectedMethods(ResourcePath resources) throws ReflectiveOperationException, IOException {
        ClassNode utils = readClass(resources, UTILS);
        ClassNode claims = readClass(resources, CLAIMS);
        if (utils == null || claims == null) return false;
        return has(utils, "shouldFightTarget", "(" + POKEMON + ")Z")
                && has(utils, "shouldAvoid", "(" + POKEMON + ")Z")
                && has(utils, "pokemonTryForceEncounter", "(" + POKEMON + "Lnet/minecraft/world/entity/Entity;)Z",
                        "(" + POKEMON + "Lnet/minecraft/class_1297;)Z")
                && has(utils, "pokemonForceEncounterPvE", "(" + POKEMON + POKEMON + ")Z")
                && has(utils, "pokemonForceEncounterPvE",
                        "(Lnet/minecraft/server/level/ServerPlayer;" + POKEMON + ")Z",
                        "(Lnet/minecraft/class_3222;" + POKEMON + ")Z")
                && has(claims, "tryClaim", "(" + POKEMON + "Lnet/minecraft/world/entity/LivingEntity;" + PRIORITY + "I)Z",
                        "(" + POKEMON + "Lnet/minecraft/class_1309;" + PRIORITY + "I)Z");
    }

    private static ClassNode readClass(ResourcePath resources, String binaryName)
            throws ReflectiveOperationException, IOException {
        // Read the mod file directly. Mixin's ModLauncher provider can't supply untransformed bytes.
        Path file = resources.find(binaryName.replace('.', '/') + ".class");
        if (file == null || !Files.isRegularFile(file)) return null;
        try (var stream = Files.newInputStream(file)) {
            ClassNode node = new ClassNode();
            new ClassReader(stream).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return node;
        }
    }

    private static boolean has(ClassNode node, String name, String... descriptors) {
        Set<String> expected = Set.of(descriptors);
        return node.methods.stream().anyMatch(method -> name.equals(method.name) && expected.contains(method.desc));
    }

    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String target, String mixin) { return enabled; }
    @Override public void acceptTargets(Set<String> own, Set<String> other) {}
    @Override public List<String> getMixins() { return List.of(); }
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
        if (CLAIMS.equals(target)) claimsApplied = true;
        if (UTILS.equals(target)) combatApplied = true;
        if (claimsApplied && combatApplied) status = "0.11.4 guards active";
    }

    private record InstalledMod(String version, ResourcePath resources) {}

    @FunctionalInterface
    private interface ResourcePath {
        Path find(String entry) throws ReflectiveOperationException;
    }
}
