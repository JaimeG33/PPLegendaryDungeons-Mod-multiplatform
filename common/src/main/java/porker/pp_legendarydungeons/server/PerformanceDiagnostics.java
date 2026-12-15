package porker.pp_legendarydungeons.server;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.dungeon_rules.instance.DungeonRuleSavedData;

/** Opt-in measurements. Only the server thread accumulates counters. Reload timings are independent. */
public final class PerformanceDiagnostics {
    public static final boolean ENABLED = Boolean.getBoolean("pp_legendarydungeons.performanceDiagnostics");
    private static Window window = ENABLED ? new Window() : null;

    private PerformanceDiagnostics() {}

    private static final class Window {
        long start = System.nanoTime();
        long traders, filters, entries, traderNanos;
        long searches, anchors, secondary, scanNanos, secondaryNanos;
        long newParents, newZones, changedParents, changedZones;
        long skippedParents, skippedZones, stateChanges, stateNanos;
        long parents, zones, refreshes, comparisons, registrationNanos;
    }

    public static long start() {
        return ENABLED ? System.nanoTime() : 0L;
    }

    private static double ms(long nanos) {
        return nanos / 1_000_000.0;
    }

    public static void loading(String stage, long start) {
        if (ENABLED) LegendaryDungeons.LOGGER.info("[ELD perf] {} took {} ms", stage, ms(System.nanoTime() - start));
    }

    public static void trader(long start) {
        if (!ENABLED) return;
        window.traders++;
        window.traderNanos += System.nanoTime() - start;
    }

    public static void poolFilter(int examined) {
        if (!ENABLED) return;
        window.filters++;
        window.entries += examined;
    }

    public static void featureScan(long start) {
        if (!ENABLED) return;
        window.searches++;
        window.scanNanos += System.nanoTime() - start;
    }

    public static void anchor() {
        if (ENABLED) window.anchors++;
    }

    public static void secondaryScan(long start) {
        if (!ENABLED) return;
        window.secondary++;
        window.secondaryNanos += System.nanoTime() - start;
    }

    public static void registration(long start, boolean parent) {
        if (!ENABLED) return;
        if (parent) window.parents++;
        else window.zones++;
        window.registrationNanos += System.nanoTime() - start;
    }

    public static void configured(boolean parent, boolean created) {
        if (!ENABLED) return;
        if (parent) {
            if (created) window.newParents++;
            else window.changedParents++;
        } else if (created) window.newZones++;
        else window.changedZones++;
    }

    public static void skipped(boolean parent) {
        if (!ENABLED) return;
        if (parent) window.skippedParents++;
        else window.skippedZones++;
    }

    public static void stateRefresh(long start) {
        if (!ENABLED) return;
        window.stateChanges++;
        window.stateNanos += System.nanoTime() - start;
    }

    public static void zoneRefresh() {
        if (ENABLED) window.refreshes++;
    }

    public static void parentSearch(int candidates) {
        if (ENABLED) window.comparisons += candidates;
    }

    public static void digScan(long start, BoundingBox area, int targets) {
        if (ENABLED) LegendaryDungeons.LOGGER.info("[ELD perf] Dig preflight positions={} targets={} ms={}",
                area.getXSpan() * area.getYSpan() * area.getZSpan(), targets, ms(System.nanoTime() - start));
    }

    public static void digConflict(int checks, boolean conflict) {
        if (ENABLED) LegendaryDungeons.LOGGER.info("[ELD perf] Dig ownership checks={} conflict={}", checks, conflict);
    }

    public static void excavation(long start, int transformed) {
        if (ENABLED) LegendaryDungeons.LOGGER.info("[ELD perf] Dig transformed={} ms={}",
                transformed, ms(System.nanoTime() - start));
    }

    public static void bootstrap(MinecraftServer server, long start) {
        if (!ENABLED) return;
        loading("dungeon rule bootstrap", start);
        report(server, "startup");
    }

    static void tick(MinecraftServer server) {
        if (ENABLED && System.nanoTime() - window.start >= 60_000_000_000L) report(server, "interval");
    }

    private static void report(MinecraftServer server, String phase) {
        Window w = window;
        DungeonRuleSavedData data = DungeonRuleSavedData.get(server);
        LegendaryDungeons.LOGGER.info("[ELD perf] {} profiles={} filterPasses={} entries={} tradeMs={} "
                        + "playerSearches={} scanMs={} anchors={} secondarySearches={} secondaryMs={} "
                        + "savedParents={} savedZones={} parentRegistrations={} zoneRegistrations={} "
                        + "registrationMs={} zoneRefreshes={} parentComparisons={} "
                        + "skippedParents={} skippedZones={} stateChanges={} stateMs={} "
                        + "newParents={} newZones={} changedParents={} changedZones={}",
                phase, w.traders, w.filters, w.entries, ms(w.traderNanos),
                w.searches, ms(w.scanNanos), w.anchors, w.secondary, ms(w.secondaryNanos),
                data.all().size(), data.zoneCount(), w.parents, w.zones,
                ms(w.registrationNanos), w.refreshes, w.comparisons,
                w.skippedParents, w.skippedZones, w.stateChanges, ms(w.stateNanos),
                w.newParents, w.newZones, w.changedParents, w.changedZones);
        reset();
    }

    static void reset() {
        if (ENABLED) window = new Window();
    }
}
