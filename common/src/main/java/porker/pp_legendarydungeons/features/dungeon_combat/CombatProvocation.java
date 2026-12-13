package porker.pp_legendarydungeons.features.dungeon_combat;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import porker.pp_legendarydungeons.dungeon_rules.instance.DungeonRuleSavedData;

import java.lang.ref.WeakReference;
import java.util.LinkedHashMap;
import java.util.UUID;

/** Session-only retaliation. A companion's own timer is independent of later hits by its owner. */
public final class CombatProvocation {
    private static final LinkedHashMap<Threat, Window> EXPIRIES = new LinkedHashMap<>();
    private static final int PRUNE_LIMIT = 64;

    private CombatProvocation() {}

    static void record(ServerLevel level, CombatActor victim, CombatProfiles.Role role,
                       UUID player, LivingEntity companion) {
        Scope scope = scope(level, victim, role.faction());
        long expiry = level.getGameTime() + role.retaliationTicks();
        EXPIRIES.putLast(new Threat(scope, player, null), new Window(expiry, null));
        if (companion != null) {
            EXPIRIES.putLast(new Threat(scope, player, companion.getUUID()),
                    new Window(expiry, new WeakReference<>(companion)));
        }
    }

    static long remaining(ServerLevel level, CombatActor defender, ResourceLocation faction,
                          UUID player, LivingEntity companion) {
        if (EXPIRIES.isEmpty() || player == null || defender == null) return 0;
        Threat threat = new Threat(scope(level, defender, faction), player,
                companion == null ? null : companion.getUUID());
        Window window = EXPIRIES.get(threat);
        if (window == null) return 0;
        long remaining = window.expiresAt() - level.getGameTime();
        if (remaining <= 0 || (companion != null && window.companion().get() != companion)) {
            EXPIRIES.remove(threat);
            return 0;
        }
        return companion == null ? remaining : Math.min(remaining, remaining(level, defender, faction, player, null));
    }

    public static void tick(MinecraftServer server, long tick) {
        if (tick % 20 != 0 || EXPIRIES.isEmpty()) return;
        int count = Math.min(EXPIRIES.size(), PRUNE_LIMIT);
        for (int i = 0; i < count; i++) {
            var entry = EXPIRIES.pollFirstEntry();
            Scope scope = entry.getKey().scope();
            ServerLevel level = server.getLevel(scope.dimension());
            if (level != null && level.getGameTime() < entry.getValue().expiresAt()
                    && companionStillAvailable(level, entry.getKey(), entry.getValue())
                    && (scope.instance().isEmpty()
                        || DungeonRuleSavedData.get(server).get(scope.instance()).isPresent())) {
                EXPIRIES.putLast(entry.getKey(), entry.getValue());
            }
        }
    }

    private static boolean companionStillAvailable(ServerLevel level, Threat threat, Window window) {
        if (window.companion() == null) return true;
        LivingEntity companion = window.companion().get();
        return companion != null && companion.level() == level && companion.isAlive() && !companion.isRemoved()
                && threat.player().equals(EncounterDamage.playerOwner(level, companion));
    }

    public static void clear() {
        EXPIRIES.clear();
    }

    private static Scope scope(ServerLevel level, CombatActor actor, ResourceLocation faction) {
        return new Scope(level.dimension(), actor.instance(), actor.assignment().group(),
                actor.assignment().isolatedId(), faction);
    }

    private record Scope(ResourceKey<Level> dimension, String instance, String group, UUID isolated,
                         ResourceLocation faction) {}

    private record Window(long expiresAt, WeakReference<LivingEntity> companion) {}

    private record Threat(Scope scope, UUID player, UUID companion) {}
}
