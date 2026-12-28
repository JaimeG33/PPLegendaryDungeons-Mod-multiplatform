package porker.pp_legendarydungeons.api.worldevents;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import porker.pp_legendarydungeons.api.worldevents.WorldEventTypes.Location;
import porker.pp_legendarydungeons.api.worldevents.WorldEventTypes.Subscription;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/** Server-thread contract for destination providers and durable caravan requests. */
public interface CaravanApi {
    record Destination(ResourceLocation id, Location location, BlockPos villageStart, BoundingBox villageBounds) {
        public Destination {
            villageStart = villageStart == null ? null : villageStart.immutable();
            villageBounds = villageBounds == null ? null : new BoundingBox(villageBounds.minX(), villageBounds.minY(),
                    villageBounds.minZ(), villageBounds.maxX(), villageBounds.maxY(), villageBounds.maxZ());
        }
        @Override public BoundingBox villageBounds() {
            return villageBounds == null ? null : new BoundingBox(villageBounds.minX(), villageBounds.minY(),
                    villageBounds.minZ(), villageBounds.maxX(), villageBounds.maxY(), villageBounds.maxZ());
        }
    }
    interface DestinationProvider {
        Iterable<Destination> nearby(ServerLevel level, BlockPos playerPosition, int radius);
        double chance(ServerLevel level, Destination destination, double baseChance);
    }
    enum Status { PENDING, BLOCKED, SPAWNED, CANCELLED, MISSING_DESTINATION, INVALID_PROFILE }
    record Request(UUID id, Destination destination, ResourceLocation profile) {}
    record Result(UUID id, Status status, String reason, BlockPos arrival, Double chance) {
        public Result(UUID id, Status status, String reason, BlockPos arrival) { this(id,status,reason,arrival,null); }
        public Result { arrival = arrival == null ? null : arrival.immutable(); }
    }
    Subscription registerProvider(ResourceLocation id, DestinationProvider provider);
    Result inspect(ServerLevel level, Destination destination);
    Result request(ServerLevel level, Request request);
    Optional<Result> result(ServerLevel level, UUID requestId);
    Optional<Result> cancel(ServerLevel level, UUID requestId);
    Subscription onResult(Consumer<Result> listener);
}
