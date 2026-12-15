package porker.pp_legendarydungeons.mixin.maps;

import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.concurrent.CompletableFuture;

/** The public getChunkFuture waits on the main thread. Schedule only, then poll on later ticks. */
@Mixin(ServerChunkCache.class)
public interface ChartChunkAccess {
    @Accessor("distanceManager")
    DistanceManager ppLegendaryDungeons$distanceManager();

    @Invoker("getChunkFutureMainThread")
    CompletableFuture<ChunkResult<ChunkAccess>> ppLegendaryDungeons$requestChunk(
            int x, int z, ChunkStatus status, boolean create);
}
