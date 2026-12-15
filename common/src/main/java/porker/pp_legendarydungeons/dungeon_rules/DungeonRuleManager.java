package porker.pp_legendarydungeons.dungeon_rules;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.blocks.entity.DungeonRuleParentBlockEntity;
import porker.pp_legendarydungeons.blocks.entity.DungeonRuleZoneBlockEntity;
import porker.pp_legendarydungeons.dungeon_rules.instance.DungeonInstanceRecord;
import porker.pp_legendarydungeons.dungeon_rules.instance.DungeonRuleSavedData;
import porker.pp_legendarydungeons.dungeon_rules.instance.DungeonZoneRecord;
import porker.pp_legendarydungeons.dungeon_rules.preset.DungeonRulePreset;
import porker.pp_legendarydungeons.dungeon_rules.preset.DungeonRulePresetRegistry;
import porker.pp_legendarydungeons.server.PerformanceDiagnostics;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Runtime coordinator for parent controllers and child box zones.
 *
 * Child block entities persist their definitions into SavedData. The runtime
 * chunk index is rebuilt from those records at server start, so a large rule box
 * does not stop working merely because its invisible anchor chunk unloads.
 */
public final class DungeonRuleManager {
    public static final double DEFAULT_PARENT_LINK_DISTANCE = 512.0D;

    private static final Map<ResourceKey<Level>, DungeonRuleSpatialIndex> INDEXES = new HashMap<>();
    private static final Map<String, DungeonRuleZoneBlockEntity> LOADED_ZONE_SOURCES = new HashMap<>();
    private static final Map<String, DungeonRuleZone> ACTIVE_ZONES = new HashMap<>();
    private static final Map<String, String> RESOLVED_INSTANCE_BY_ZONE = new HashMap<>();

    private static MinecraftServer initializedServer;

    private DungeonRuleManager() {
    }

    public static void bootstrap(MinecraftServer server) {
        long start = PerformanceDiagnostics.start();
        clearRuntimeIndexesOnly();

        for (DungeonZoneRecord record : DungeonRuleSavedData.get(server).allZones()) {
            refreshZoneRecord(server, record);
        }
        initializedServer = server;
        PerformanceDiagnostics.bootstrap(server, start);
    }

    public static String instanceId(ServerLevel level, BlockPos parentPos) {
        return level.dimension().location()
                + "@"
                + parentPos.getX()
                + ","
                + parentPos.getY()
                + ","
                + parentPos.getZ();
    }

    public static String zoneKey(ServerLevel level, BlockPos zonePos) {
        return level.dimension().location() + "@" + zonePos.asLong();
    }

    public static void registerParent(DungeonRuleParentBlockEntity parent) {
        if (!(parent.getLevel() instanceof ServerLevel level)) {
            return;
        }

        long start = PerformanceDiagnostics.start();
        ResourceLocation presetId = parent.getPresetResourceLocation();
        String instanceId = instanceId(level, parent.getBlockPos());

        MinecraftServer server = level.getServer();
        DungeonRuleSavedData data = DungeonRuleSavedData.get(server);
        DungeonInstanceRecord old = data.get(instanceId).orElse(null);
        boolean sameKey = old != null && old.dimensionId().equals(level.dimension().location().toString())
                && old.parentPos().equals(parent.getBlockPos()) && old.presetId().equals(presetId.toString())
                && old.linkChannel() == parent.getLinkChannel();
        boolean unchanged = sameKey && old.enabled() == parent.isEnabled()
                && old.parentOverrides().toPackedInt() == parent.getRuleOverrides().toPackedInt();
        if (!unchanged) {
            PerformanceDiagnostics.configured(true, old == null);
            data.upsertParent(instanceId, level.dimension(), parent.getBlockPos(), presetId,
                    parent.getLinkChannel(), parent.isEnabled(), parent.getRuleOverrides());
        }

        if (initializedServer != server) {
            // Early chunk loads can precede SERVER_STARTED. Never trust persisted links alone.
            refreshCandidates(server, data, instanceId, level, parent);
        } else if (unchanged) {
            PerformanceDiagnostics.skipped(true);
        } else if (sameKey) {
            refreshChildren(server, data, instanceId);
        } else {
            refreshCandidates(server, data, instanceId, level, parent);
        }
        PerformanceDiagnostics.registration(start, true);
    }

    public static void refreshParent(DungeonRuleParentBlockEntity parent) {
        registerParent(parent);
    }

    public static void removeParent(ServerLevel level, BlockPos parentPos) {
        String id = instanceId(level, parentPos);
        MinecraftServer server = level.getServer();
        DungeonRuleSavedData data = DungeonRuleSavedData.get(server);
        var affected = initializedServer == server ? data.children(id) : data.allZones();
        if (data.removeParent(id)) {
            for (DungeonZoneRecord record : affected) refreshZoneRecord(server, record);
        }
    }

    public static void registerZone(DungeonRuleZoneBlockEntity zoneBlockEntity) {
        if (!(zoneBlockEntity.getLevel() instanceof ServerLevel level)) {
            return;
        }

        long start = PerformanceDiagnostics.start();
        String key = zoneKey(level, zoneBlockEntity.getBlockPos());
        LOADED_ZONE_SOURCES.put(key, zoneBlockEntity);

        MinecraftServer server = level.getServer();
        DungeonRuleSavedData data = DungeonRuleSavedData.get(server);
        DungeonZoneRecord record = data.getZone(key).orElse(null);
        boolean unchanged = record != null && record.matches(level.dimension().location().toString(), zoneBlockEntity);
        if (!unchanged) {
            PerformanceDiagnostics.configured(false, record == null);
            record = data.upsertZone(key, level.dimension(), zoneBlockEntity);
        }

        if (unchanged && initializedServer == server && consistent(data, record)) {
            PerformanceDiagnostics.skipped(false);
        } else {
            refreshZoneRecord(server, record);
        }
        PerformanceDiagnostics.registration(start, false);
    }

    /**
     * A block entity becoming removed can mean its chunk unloaded. Keep the
     * persistent/runtime rule zone active and only drop the editable live source.
     */
    public static void unregisterZone(DungeonRuleZoneBlockEntity zoneBlockEntity) {
        if (!(zoneBlockEntity.getLevel() instanceof ServerLevel level)) {
            return;
        }

        LOADED_ZONE_SOURCES.remove(zoneKey(level, zoneBlockEntity.getBlockPos()));
    }

    public static void removeZone(ServerLevel level, BlockPos zonePos) {
        String key = zoneKey(level, zonePos);
        removeActiveZone(level.dimension(), key);
        LOADED_ZONE_SOURCES.remove(key);
        RESOLVED_INSTANCE_BY_ZONE.remove(key);
        DungeonRuleSavedData.get(level.getServer()).removeZone(key);
    }

    public static void refreshZone(DungeonRuleZoneBlockEntity zoneBlockEntity) {
        registerZone(zoneBlockEntity);
    }

    private static boolean consistent(DungeonRuleSavedData data, DungeonZoneRecord record) {
        String id = record.resolvedInstanceId();
        String key = record.zoneKey();
        if (!Objects.equals(id, RESOLVED_INSTANCE_BY_ZONE.getOrDefault(key, ""))) return false;
        DungeonRuleZone active = ACTIVE_ZONES.get(key);
        if (id.isEmpty()) return active == null;
        DungeonInstanceRecord parent = data.get(id).orElse(null);
        return parent != null && (parent.rulesAreActive()
                ? active != null && active.instanceId().equals(id) : active == null);
    }

    private static void refreshZoneRecord(
            MinecraftServer server,
            DungeonZoneRecord record
    ) {
        PerformanceDiagnostics.zoneRefresh();
        ResourceKey<Level> dimension = dimensionKey(record.dimensionId());
        removeActiveZone(dimension, record.zoneKey());
        RESOLVED_INSTANCE_BY_ZONE.remove(record.zoneKey());

        Optional<DungeonInstanceRecord> parent = DungeonRuleSavedData
                .get(server)
                .findNearest(
                        dimension,
                        record.anchorPos(),
                        record.presetId(),
                        record.linkChannel(),
                        record.maximumParentDistance()
                );

        if (parent.isEmpty()) {
            DungeonRuleSavedData
                    .get(server)
                    .setZoneResolvedInstance(record.zoneKey(), "");

            LegendaryDungeons.LOGGER.debug(
                    "[Dungeon Rules] Zone at {} is waiting for a {} parent on channel {}.",
                    record.anchorPos(),
                    record.presetId(),
                    record.linkChannel()
            );
            return;
        }

        DungeonInstanceRecord instance = parent.get();
        DungeonRuleSavedData
                .get(server)
                .setZoneResolvedInstance(record.zoneKey(), instance.instanceId());
        RESOLVED_INSTANCE_BY_ZONE.put(record.zoneKey(), instance.instanceId());

        if (!instance.rulesAreActive()) {
            return;
        }

        DungeonRulePreset preset = DungeonRulePresetRegistry.getOrDefault(
                parsePresetId(instance.presetId())
        );

        EnumSet<DungeonRule> parentRules = instance
                .parentOverrides()
                .resolve(preset.defaultRules());

        DungeonRuleSet overrides = record.ruleOverrides();
        EnumSet<DungeonRule> resolvedRules = overrides.resolve(parentRules);
        // Room-only override. Existing rooms inherit their final breaking decision.
        if (overrides.get(DungeonRule.GRAVEL_BREAKING).resolve(resolvedRules.contains(DungeonRule.BLOCK_BREAKING))) {
            resolvedRules.add(DungeonRule.GRAVEL_BREAKING);
        } else {
            resolvedRules.remove(DungeonRule.GRAVEL_BREAKING);
        }

        var bounds = record.bounds();
        DungeonRuleZone runtimeZone = new DungeonRuleZone(
                record.zoneKey(),
                instance.instanceId(),
                dimension,
                record.anchorPos(),
                bounds.minPos(),
                bounds.maxPos(),
                record.priority(),
                resolvedRules
        );

        index(dimension).add(runtimeZone);
        ACTIVE_ZONES.put(record.zoneKey(), runtimeZone);
    }

    public static boolean isRuleEnforced(ServerLevel level, BlockPos pos, DungeonRule rule) {
        List<DungeonRuleZone> candidates = index(level.dimension()).zonesAt(pos);
        int highestPriority = Integer.MIN_VALUE;
        boolean foundAtHighestPriority = false;
        boolean enforced = false;

        for (DungeonRuleZone zone : candidates) {
            if (!zone.contains(pos)) {
                continue;
            }

            if (zone.priority() > highestPriority) {
                highestPriority = zone.priority();
                foundAtHighestPriority = true;
                enforced = zone.enforces(rule);
            } else if (zone.priority() == highestPriority) {
                foundAtHighestPriority = true;
                enforced |= zone.enforces(rule);
            }
        }

        return foundAtHighestPriority && enforced;
    }

    public static Optional<String> findInstanceAt(ServerLevel level, BlockPos pos) {
        List<DungeonRuleZone> candidates = index(level.dimension()).zonesAt(pos);
        DungeonRuleZone selected = null;

        for (DungeonRuleZone zone : candidates) {
            if (!zone.contains(pos)) {
                continue;
            }

            if (selected == null || zone.priority() > selected.priority()) {
                selected = zone;
            }
        }

        return selected == null
                ? Optional.empty()
                : Optional.of(selected.instanceId());
    }

    public static Optional<String> getResolvedInstance(ServerLevel level, BlockPos zonePos) {
        String key = zoneKey(level, zonePos);
        String runtime = RESOLVED_INSTANCE_BY_ZONE.get(key);

        if (runtime != null && !runtime.isBlank()) {
            return Optional.of(runtime);
        }

        return DungeonRuleSavedData
                .get(level.getServer())
                .getZone(key)
                .map(DungeonZoneRecord::resolvedInstanceId)
                .filter(value -> !value.isBlank());
    }

    public static Optional<DungeonRuleZone> getActiveZone(ServerLevel level, BlockPos zonePos) {
        return Optional.ofNullable(ACTIVE_ZONES.get(zoneKey(level, zonePos)));
    }

    public static void onInstanceStateChanged(MinecraftServer server, String instanceId) {
        long start = PerformanceDiagnostics.start();
        refreshChildren(server, DungeonRuleSavedData.get(server), instanceId);
        PerformanceDiagnostics.stateRefresh(start);
    }

    private static void refreshChildren(MinecraftServer server, DungeonRuleSavedData data, String id) {
        var affected = initializedServer == server ? data.children(id) : data.allZones();
        for (DungeonZoneRecord zone : affected) refreshZoneRecord(server, zone);
    }

    // A new or reconfigured key can claim waiting zones or displace a more distant parent.
    // Include former children even when the preset or channel no longer matches.
    private static void refreshCandidates(MinecraftServer server, DungeonRuleSavedData data,
            String id, ServerLevel level, DungeonRuleParentBlockEntity parent) {
        String dimension = level.dimension().location().toString();
        ResourceLocation preset = parent.getPresetResourceLocation();
        var candidates = initializedServer == server ? data.affectedZones(id) : data.allZones();
        for (DungeonZoneRecord zone : candidates) {
            double range = zone.maximumParentDistance();
            if (id.equals(zone.resolvedInstanceId())
                    || (zone.dimensionId().equals(dimension) && zone.linkChannel() == parent.getLinkChannel()
                    && zone.presetId().equals(preset)
                    && parent.getBlockPos().distSqr(zone.anchorPos()) <= range * range)) {
                refreshZoneRecord(server, zone);
            }
        }
    }

    private static ResourceLocation parsePresetId(String presetId) {
        try {
            return ResourceLocation.parse(presetId);
        } catch (Exception ignored) {
            return DungeonRulePresetRegistry.STANDARD_DUNGEON_ID;
        }
    }

    private static ResourceKey<Level> dimensionKey(String dimensionId) {
        ResourceLocation id;

        try {
            id = ResourceLocation.parse(dimensionId);
        } catch (Exception ignored) {
            id = Level.OVERWORLD.location();
        }

        return ResourceKey.create(Registries.DIMENSION, id);
    }

    private static DungeonRuleSpatialIndex index(ResourceKey<Level> dimension) {
        return INDEXES.computeIfAbsent(dimension, ignored -> new DungeonRuleSpatialIndex());
    }

    private static void removeActiveZone(ResourceKey<Level> dimension, String zoneKey) {
        DungeonRuleZone existing = ACTIVE_ZONES.remove(zoneKey);

        if (existing != null) {
            index(dimension).remove(existing);
        }
    }

    private static void clearRuntimeIndexesOnly() {
        for (DungeonRuleSpatialIndex index : INDEXES.values()) {
            index.clear();
        }

        initializedServer = null;
        INDEXES.clear();
        ACTIVE_ZONES.clear();
        RESOLVED_INSTANCE_BY_ZONE.clear();
    }

    public static void clear() {
        clearRuntimeIndexesOnly();
        LOADED_ZONE_SOURCES.clear();
        DungeonRuleFeedback.clear();
    }
}
