package porker.pp_legendarydungeons.items.maps.charting;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.items.ItemGimmickContext;
import porker.pp_legendarydungeons.items.ItemGimmickService;
import porker.pp_legendarydungeons.items.maps.MapGimmickData;
import porker.pp_legendarydungeons.items.maps.charting.UnchartedMapItem.Request;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionException;

/** Server-thread only. Share computation, never stacks, claims, or saved map IDs. */
public final class ChartingQueue {
    private static final long BUDGET = 2_000_000L;
    private static final int MAX_PROBES = 8;
    private static final int CACHE_SIZE = 64;
    private static final LinkedHashMap<Request, Job> JOBS = new LinkedHashMap<>();
    private static final LinkedHashMap<Request, Result> CACHE = new LinkedHashMap<>(16, 0.75f, true);

    private ChartingQueue() {}

    private record Result(BlockPos target, ResourceLocation structure, byte[] colors) {}

    private record Carrier(ServerPlayer player, ItemStack stack, ChartWork work) {
        // inventoryTick's slot number is local to its compartment (offhand uses 0).
        int slot() {
            if (player.isRemoved() || !player.isAlive()) return -1;
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                if (inventory.getItem(i) == stack) return i;
            }
            return -1;
        }

        void deliver(ServerLevel level, Request request, Result result) {
            int slot = slot();
            if (slot < 0) return;
            BlockPos pos = result.target();
            ItemStack map = MapItem.create(level, pos.getX(), pos.getZ(), request.zoom(), true, true);
            map.applyComponents(stack.getComponentsPatch());
            var saved = MapItem.getSavedData(map, level);
            if (saved == null) throw new IllegalStateException("Missing saved map data");
            System.arraycopy(result.colors(), 0, saved.colors, 0, saved.colors.length);
            saved.setDirty();
            MapItemSavedData.addTargetDecoration(map, pos, "+", MapDecorationTypes.TARGET_X);
            CustomData.update(DataComponents.CUSTOM_DATA, map, data -> {
                data.remove(UnchartedMapItem.REQUEST);
                UnchartedMapItem.clearProgress(data);
                if (work.hidden()) data.putInt(MapTooltip.HIDDEN, map.get(DataComponents.MAP_ID).id());
                data.putString(MapTooltip.STRUCTURE, result.structure().toString());
                data.putInt(MapGimmickData.TARGET_X_KEY, saved.centerX);
                data.putInt(MapGimmickData.TARGET_Z_KEY, saved.centerZ);
                data.putBoolean(MapGimmickData.COORDS_REVEALED_KEY, false);
                data.putBoolean(MapTooltip.PENDING, true);
            });

            // Commit the usable map independently of optional datapack text.
            player.getInventory().setItem(slot, map);
            work.complete(player, null);
            try {
                ItemGimmickService.process(new ItemGimmickContext(player, slot, map));
            } catch (RuntimeException ex) {
                LegendaryDungeons.LOGGER.warn("[Maps] Delivered chart with deferred tooltip", ex);
            }
        }
    }

    private static final class Job {
        final List<Carrier> carriers = new ArrayList<>();
        final int resumeAt;
        DungeonSearch search;
        ChartPreview preview;
        long workNanos;

        Job(int resumeAt) { this.resumeAt = resumeAt; }

        void release() {
            if (search != null) search.release();
        }

        Result advance(ServerLevel level, Request request, long deadline, int steps) {
            Result cached = CACHE.get(request);
            if (cached != null) return cached;
            if (search == null) search = new DungeonSearch(level, request, resumeAt);
            if (preview == null) {
                int before = search.cursor();
                for (int i = 0; i < steps; i++) {
                    int previous = search.cursor();
                    search.step(level);
                    if (search.exhausted()) throw new IllegalStateException("No dungeon within search radius");
                    if (search.cursor() == previous || System.nanoTime() >= deadline) break;
                }
                // Save a conservative checkpoint, never skipping an unverified candidate.
                if (before / 32 != search.cursor() / 32 || search.found() != null) {
                    for (var carrier : carriers) UnchartedMapItem.checkpoint(carrier.stack(), search.cursor());
                }
                if (search.found() != null) preview = new ChartPreview(level, search.found(), request.zoom());
            } else {
                for (int i = 0; i < 4 * steps; i++) {
                    byte[] colors = preview.advance(level);
                    if (colors != null) {
                        Result result = new Result(search.found(), search.structureId(), colors);
                        CACHE.put(request, result);
                        if (CACHE.size() > CACHE_SIZE) CACHE.pollFirstEntry();
                        return result;
                    }
                    if (System.nanoTime() >= deadline) break;
                }
            }
            return null;
        }
    }

    static void observe(Request request, ServerPlayer player, ItemStack stack, int cursor, ChartWork work) {
        if (!work.ready() && CACHE.containsKey(request)) return;
        JOBS.computeIfAbsent(request, ignored -> new Job(cursor)).carriers.add(new Carrier(player, stack, work));
    }

    public static void tick(MinecraftServer server, long startOfTick) {
        try {
            process(server, startOfTick);
        } finally {
            ChartWork.endTick(server);
        }
    }

    private static void process(MinecraftServer server, long startOfTick) {
        if (JOBS.isEmpty()) return;
        // Only stacks actually carried this tick can receive a result. No offline player references.
        JOBS.values().removeIf(job -> {
            if (!job.carriers.isEmpty()) return false;
            job.release();
            return true;
        });
        long now = System.nanoTime();
        boolean busy = now - startOfTick >= 45_000_000L;
        long deadline = now + (busy ? 0 : BUDGET);
        int turns = Math.min(MAX_PROBES, JOBS.size());
        int steps = MAX_PROBES / Math.max(1, turns);
        try {
            // Under sustained load allow one small step per second to avoid starvation.
            if (busy && server.getTickCount() % 20 != 0) return;
            for (int i = 0; i < turns; i++) {
                var next = JOBS.pollFirstEntry();
                if (next == null) break;
                Request request = next.getKey();
                Job job = next.getValue();
                long started = System.nanoTime();
                try {
                    ServerLevel level = server.getLevel(request.dimension());
                    if (level == null) throw new IllegalStateException("Missing original dimension");
                    Result result = job.advance(level, request, deadline, steps);
                    job.workNanos += System.nanoTime() - started;
                    if (result == null) {
                        JOBS.put(request, job);
                    } else {
                        // Any other holders will get a cache hit on their next inventory tick.
                        for (var carrier : job.carriers) {
                            if (carrier.work().ready() && carrier.slot() >= 0) {
                                carrier.deliver(level, request, result);
                                break;
                            }
                        }
                        LegendaryDungeons.LOGGER.debug("[Maps] Charted {} in {} us of server work, cache hit={}",
                                request.destination(), job.workNanos / 1000, job.search == null);
                    }
                } catch (DungeonSearch.Unavailable | CancellationException | CompletionException ex) {
                    LegendaryDungeons.LOGGER.debug("[Maps] Interrupted structure check for {}", request.destination(), ex);
                    for (var carrier : job.carriers) {
                        if (carrier.slot() >= 0) carrier.work().retry(carrier.player(), carrier.stack(),
                                job.search == null ? job.resumeAt : job.search.cursor());
                    }
                } catch (RuntimeException ex) {
                    LegendaryDungeons.LOGGER.warn("[Maps] Charting failed for {}", request.destination(), ex);
                    for (var carrier : job.carriers) {
                        if (carrier.slot() >= 0) carrier.work().fail(carrier.player(), carrier.stack(), "unavailable");
                    }
                } finally {
                    if (!JOBS.containsKey(request)) job.release();
                }
                if (System.nanoTime() >= deadline) break;
            }
        } finally {
            for (var job : JOBS.values()) job.carriers.clear();
            long elapsed = System.nanoTime() - now;
            if (elapsed > BUDGET) LegendaryDungeons.LOGGER.debug("[Maps] Charting tick took {} us", elapsed / 1000);
        }
    }

    public static void clear() {
        JOBS.values().forEach(Job::release);
        JOBS.clear();
        CACHE.clear();
    }

    public static void stop() {
        clear();
        ChartWork.clear();
    }
}
