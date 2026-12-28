package porker.pp_legendarydungeons.api.worldevents;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import porker.pp_legendarydungeons.api.worldevents.WorldEventTypes.Location;
import porker.pp_legendarydungeons.api.worldevents.WorldEventTypes.Subscription;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

public interface FishingInfluenceApi {
    record Activation(UUID instance, UUID player, ResourceLocation profile, Location origin) {}
    record Session(Activation activation, int captures, int remaining, UUID unresolvedPokemon, boolean active) {}
    record Capture(UUID instance, UUID player, UUID pokemon, ResourceLocation species, String pattern,
                   boolean shiny, Map<String,Integer> ivs, int ordinal, int remaining) {
        public Capture { ivs = Map.copyOf(ivs); }
    }
    Session activate(ServerLevel level, Activation activation);
    Optional<Session> inspect(ServerLevel level, UUID instance);
    boolean revoke(ServerLevel level, UUID instance);
    Subscription onCapture(Consumer<Capture> listener);
}
