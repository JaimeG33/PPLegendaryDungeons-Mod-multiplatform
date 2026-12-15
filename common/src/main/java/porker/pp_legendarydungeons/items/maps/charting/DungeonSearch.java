package porker.pp_legendarydungeons.items.maps.charting;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import porker.pp_legendarydungeons.mixin.maps.ChartChunkAccess;

import java.util.concurrent.CompletableFuture;
import java.util.UUID;

/**
 * One already-selected dungeon with one random-spread placement and skip_existing_chunks=false.
 * Random dungeon loot chooses a specific destination tag before charting. Never guess which
 * structure to use for a different placement algorithm or a multi-structure tag.
 */
final class DungeonSearch {
    // The vanilla UNKNOWN ticket lasts just one tick. Keep only structure starts available
    // while the future runs. Each independent job must release only its own ticket.
    private static final TicketType<UUID> CHART = TicketType.create("pp_dungeon_chart", UUID::compareTo, 660);
    private static final int START_LEVEL = ChunkLevel.byStatus(ChunkStatus.STRUCTURE_STARTS);
    private final UUID ticketId = UUID.randomUUID();
    private final ChartChunkAccess chunks;
    private ChunkPos retained;
    private final ResourceLocation structureId;
    private final Structure structure;
    private final RandomSpreadStructurePlacement placement;
    private final long seed;
    private final ChunkPos source;
    private final int limit;
    private CompletableFuture<ChunkResult<ChunkAccess>> pending;
    private long pendingSince;
    private int index;
    private BlockPos found;

    DungeonSearch(ServerLevel level, UnchartedMapItem.Request request, int resumeAt) {
        chunks = (ChartChunkAccess) level.getChunkSource();
        if (!level.getServer().getWorldData().worldGenOptions().generateStructures()) {
            throw new IllegalStateException("Structure generation is disabled");
        }
        var tag = TagKey.create(Registries.STRUCTURE, request.destination());
        var targets = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getTag(tag).orElseThrow();
        if (targets.size() != 1) throw new IllegalArgumentException("Expected one dungeon in " + tag);
        var target = targets.get(0);
        structureId = target.unwrapKey().orElseThrow().location();
        if (!request.selected().isEmpty() && !request.selected().equals(structureId.toString())) {
            throw new IllegalStateException("Dungeon tag no longer points to " + request.selected());
        }
        structure = target.value();
        var state = level.getChunkSource().getGeneratorState();
        var placements = state.getPlacementsForStructure(target);
        if (placements.size() != 1 || !(placements.getFirst() instanceof RandomSpreadStructurePlacement spread)) {
            throw new IllegalArgumentException("Expected one random-spread placement for " + tag);
        }
        placement = spread;
        seed = state.getLevelSeed();
        source = new ChunkPos(request.origin());
        int width = 2 * request.radius() + 1;
        limit = width * width;
        index = resumeAt < limit ? resumeAt : 0;
    }

    int cursor() { return index; }
    ResourceLocation structureId() { return structureId; }
    boolean exhausted() { return index >= limit; }
    BlockPos found() { return found; }

    // Vanilla visits square perimeters with X outermost, then Z, including ring zero.
    // Index the perimeter directly so resuming never walks through the interior again.
    private ChunkPos candidate() {
        int ring = ((int) Math.sqrt(index) + 1) / 2;
        int side = 2 * ring;
        int offset = ring == 0 ? 0 : index - (side - 1) * (side - 1);
        int dx;
        int dz;
        if (offset <= side) {
            dx = -ring;
            dz = offset - ring;
        } else if (offset >= 3 * side - 1) {
            dx = ring;
            dz = offset - (3 * side - 1) - ring;
        } else {
            int middle = offset - side - 1;
            dx = 1 - ring + middle / 2;
            dz = (middle & 1) == 0 ? -ring : ring;
        }
        return placement.getPotentialStructureChunk(seed, source.x + dx * placement.spacing(),
                source.z + dz * placement.spacing());
    }

    void release() {
        if (retained != null) {
            chunks.ppLegendaryDungeons$distanceManager().removeTicket(CHART, retained, START_LEVEL, ticketId);
            retained = null;
        }
        pending = null;
    }

    static final class Unavailable extends RuntimeException {
        Unavailable(String reason) { super(reason); }
    }

    /** At most one candidate or one nonblocking completion per call, on the server thread. */
    void step(ServerLevel level) {
        if (pending != null) {
            if (!pending.isDone()) {
                if (level.getGameTime() - pendingSince > 600) {
                    throw new Unavailable("Timed out waiting for structure starts");
                }
                return;
            }
            try {
                ChunkAccess chunk = pending.getNow(null).orElse(null);
                if (chunk == null) throw new Unavailable("Structure start chunk unavailable");
                var start = chunk.getStartForStructure(structure);
                if (start != null && start.isValid()) {
                    found = placement.getLocatePos(start.getChunkPos());
                } else {
                    index++;
                }
            } finally {
                release();
            }
            return;
        }

        ChunkPos pos = candidate();
        switch (level.structureManager().checkStructurePresence(pos, structure, placement, false)) {
            case START_NOT_PRESENT -> index++;
            case START_PRESENT -> found = placement.getLocatePos(pos);
            case CHUNK_LOAD_NEEDED -> {
                pendingSince = level.getGameTime();
                chunks.ppLegendaryDungeons$distanceManager().addTicket(CHART, pos, START_LEVEL, ticketId);
                retained = pos;
                pending = chunks.ppLegendaryDungeons$requestChunk(pos.x, pos.z, ChunkStatus.STRUCTURE_STARTS, true);
            }
        }
    }
}
