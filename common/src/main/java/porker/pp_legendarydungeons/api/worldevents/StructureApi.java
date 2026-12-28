package porker.pp_legendarydungeons.api.worldevents;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import java.util.List;
import java.util.Optional;

public interface StructureApi {
    record Request(ResourceLocation key, ResourceLocation template, BlockPos origin, BoundingBox sourceBounds,
                   int minRange, int maxRange, Rotation rotation, int waterlineOffset) {
        public Request {
            origin = origin.immutable();
            sourceBounds = copy(sourceBounds);
        }
        @Override public BoundingBox sourceBounds() { return copy(sourceBounds); }
    }
    record Placement(ResourceLocation key, BlockPos origin, Rotation rotation, BoundingBox bounds,
                     List<BlockPos> deckAnchors) {
        public Placement {
            origin = origin.immutable();
            bounds = copy(bounds);
            deckAnchors = deckAnchors.stream().map(BlockPos::immutable).toList();
        }
        @Override public BoundingBox bounds() { return copy(bounds); }
    }
    record Result(Optional<Placement> placement, String reason) {}
    Result placeOnce(ServerLevel level, Request request);
    Optional<Placement> find(ServerLevel level, ResourceLocation key);
    private static BoundingBox copy(BoundingBox box) {
        return box == null ? null : new BoundingBox(box.minX(),box.minY(),box.minZ(),box.maxX(),box.maxY(),box.maxZ());
    }
}
