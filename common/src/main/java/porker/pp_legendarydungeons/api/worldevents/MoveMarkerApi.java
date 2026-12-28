package porker.pp_legendarydungeons.api.worldevents;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import porker.pp_legendarydungeons.api.worldevents.WorldEventTypes.Location;
import porker.pp_legendarydungeons.api.worldevents.WorldEventTypes.Subscription;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

public interface MoveMarkerApi {
    record Marker(UUID instance, UUID owner, ResourceLocation event, Location location) {}
    record Activation(UUID instance, UUID player, UUID pokemon, String move, Location location) {}
    Marker create(ServerLevel level, Marker marker);
    Optional<Marker> find(ServerLevel level, UUID instance);
    boolean remove(ServerLevel level, UUID instance);
    Subscription onActivation(Consumer<Activation> listener);
}
