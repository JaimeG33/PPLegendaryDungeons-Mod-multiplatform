package porker.pp_legendarydungeons.api.worldevents;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import porker.pp_legendarydungeons.api.worldevents.WorldEventTypes.Subscription;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

public interface EncounterApi {
    enum Stage { QUEUED, BLOCKED, CAPTAIN_READY, COMBAT, COMPLETED, DISMISSED, CANCELLED, FAILED }
    record Request(UUID instance, ResourceLocation ship, ResourceLocation captainProfile, ResourceLocation crewProfile) {}
    record State(UUID instance, Stage stage, UUID captain, List<UUID> members, String reason) {
        public State { members = List.copyOf(members); }
    }
    record Defeat(UUID instance, UUID member, boolean complete) {}
    State prepare(ServerLevel level, Request request);
    Optional<State> inspect(ServerLevel level, UUID instance);
    Optional<State> activateCombat(ServerLevel level, UUID instance);
    Optional<State> dismiss(ServerLevel level, UUID instance);
    Optional<State> cancel(ServerLevel level, UUID instance);
    Optional<State> recover(ServerLevel level, UUID instance);
    Subscription onDefeat(Consumer<Defeat> listener);
}
