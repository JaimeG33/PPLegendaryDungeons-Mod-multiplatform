package porker.pp_legendarydungeons.api.worldevents;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.Objects;

/** Values safe to retain across callbacks. Operations must run on the server thread. */
public final class WorldEventTypes {
    private WorldEventTypes() {}

    public record Location(ResourceKey<Level> dimension, BlockPos position) {
        public Location {
            Objects.requireNonNull(dimension);
            position = Objects.requireNonNull(position).immutable();
        }
    }

    /** Closing a subscription removes the listener. */
    @FunctionalInterface
    public interface Subscription extends AutoCloseable {
        @Override void close();
    }
}
