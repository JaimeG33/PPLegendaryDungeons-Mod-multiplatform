package porker.pp_legendarydungeons.dungeon_rules.instance;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Derived from one save's records. Never reads chunks or persists its own data. */
final class DungeonLinkIndex {
    private record Cell(String dimension, String preset, int channel, int x, int z) {}

    private final Map<Cell, Set<DungeonInstanceRecord>> cells = new HashMap<>();
    private final Map<String, Long> order = new HashMap<>();
    private final Map<String, Set<DungeonZoneRecord>> linked = new HashMap<>();
    private final Map<Cell, Set<DungeonZoneRecord>> anchors = new HashMap<>();
    private final Set<DungeonZoneRecord> extended = new LinkedHashSet<>();
    private final Map<String, Long> zoneOrder = new HashMap<>();
    private long next;

    private static Cell cell(DungeonZoneRecord zone) {
        BlockPos pos = zone.anchorPos();
        return new Cell(zone.dimensionId(), zone.presetId().toString(), zone.linkChannel(),
                pos.getX() >> 9, pos.getZ() >> 9);
    }

    void addZone(DungeonZoneRecord zone) {
        zoneOrder.computeIfAbsent(zone.zoneKey(), ignored -> next++);
        // Long-range custom zones are checked separately, without allocating a grid per range.
        if (zone.maximumParentDistance() > 512) extended.add(zone);
        else anchors.computeIfAbsent(cell(zone), ignored -> new LinkedHashSet<>()).add(zone);
    }

    void removeZone(DungeonZoneRecord zone, boolean deleted) {
        Cell key = cell(zone);
        var bucket = anchors.get(key);
        if (bucket != null && bucket.remove(zone) && bucket.isEmpty()) anchors.remove(key);
        extended.remove(zone);
        if (deleted) zoneOrder.remove(zone.zoneKey());
    }

    Collection<DungeonZoneRecord> affected(DungeonInstanceRecord parent, Collection<DungeonZoneRecord> all) {
        if (zoneOrder.size() != all.size()) return new ArrayList<>(all);
        Cell center = cell(parent);
        Set<DungeonZoneRecord> result = new LinkedHashSet<>(children(parent.instanceId()));
        result.addAll(extended);
        for (int x = center.x() - 1; x <= center.x() + 1; x++) {
            for (int z = center.z() - 1; z <= center.z() + 1; z++) {
                var bucket = anchors.get(new Cell(center.dimension(), center.preset(), center.channel(), x, z));
                if (bucket != null) result.addAll(bucket);
            }
        }
        return ordered(result);
    }

    private List<DungeonZoneRecord> ordered(Collection<DungeonZoneRecord> zones) {
        var snapshot = new ArrayList<>(zones);
        snapshot.sort(Comparator.comparingLong(zone -> zoneOrder.get(zone.zoneKey())));
        return snapshot;
    }

    private static Cell cell(DungeonInstanceRecord parent) {
        BlockPos pos = parent.parentPos();
        return new Cell(parent.dimensionId(), parent.presetId(), parent.linkChannel(),
                pos.getX() >> 9, pos.getZ() >> 9);
    }

    void add(DungeonInstanceRecord parent) {
        order.computeIfAbsent(parent.instanceId(), ignored -> next++);
        cells.computeIfAbsent(cell(parent), ignored -> new LinkedHashSet<>()).add(parent);
    }

    void remove(DungeonInstanceRecord parent, boolean deleted) {
        Cell key = cell(parent);
        Set<DungeonInstanceRecord> bucket = cells.get(key);
        if (bucket != null && bucket.remove(parent) && bucket.isEmpty()) cells.remove(key);
        if (deleted) order.remove(parent.instanceId());
    }

    Collection<DungeonInstanceRecord> candidates(String dimension, String preset, int channel,
            BlockPos origin, double range, Collection<DungeonInstanceRecord> fallback) {
        // Bound enumeration even for unusually large legacy distances.
        if (!(range >= 0 && range <= 4096) || order.size() != fallback.size()) return fallback;
        int radius = (int) Math.ceil(range);
        List<DungeonInstanceRecord> result = new ArrayList<>();
        for (int x = (origin.getX() - radius) >> 9; x <= (origin.getX() + radius) >> 9; x++) {
            for (int z = (origin.getZ() - radius) >> 9; z <= (origin.getZ() + radius) >> 9; z++) {
                var bucket = cells.get(new Cell(dimension, preset, channel, x, z));
                if (bucket != null) result.addAll(bucket);
            }
        }
        // Equal distances must still choose the first record in saved insertion order.
        result.sort(Comparator.comparingLong(parent -> order.get(parent.instanceId())));
        return result;
    }

    void link(DungeonZoneRecord zone) {
        String id = zone.resolvedInstanceId();
        if (!id.isEmpty()) linked.computeIfAbsent(id, ignored -> new LinkedHashSet<>()).add(zone);
    }

    void unlink(DungeonZoneRecord zone) {
        String id = zone.resolvedInstanceId();
        var bucket = linked.get(id);
        if (bucket != null && bucket.remove(zone) && bucket.isEmpty()) linked.remove(id);
    }

    List<DungeonZoneRecord> children(String id) {
        var bucket = linked.get(id);
        return bucket == null ? List.of() : ordered(bucket);
    }
}
