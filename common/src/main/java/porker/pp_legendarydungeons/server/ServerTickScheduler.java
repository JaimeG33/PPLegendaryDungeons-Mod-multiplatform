package porker.pp_legendarydungeons.server;

import porker.pp_legendarydungeons.tidal.Currents;

import dev.architectury.event.events.common.TickEvent;
import net.minecraft.server.MinecraftServer;
import porker.pp_legendarydungeons.features.FeatureTicker;
import porker.pp_legendarydungeons.features.dungeon_combat.CombatDiagnostics;
import porker.pp_legendarydungeons.features.dungeon_combat.CombatProvocation;
import porker.pp_legendarydungeons.features.dungeon_mobs.DungeonMobManager;
import porker.pp_legendarydungeons.features.dungeon_pokemon.DungeonPokemonManager;
import porker.pp_legendarydungeons.items.ItemGimmickTicker;
import porker.pp_legendarydungeons.items.maps.charting.ChartingQueue;
import porker.pp_legendarydungeons.secrets.SecretTicker;
import porker.pp_legendarydungeons.summon.trigger.EntityLegendarySummonTicker;

/**
 * One shared post-server-tick listener for the mod's interval-driven systems.
 *
 * <p>Each subsystem keeps its own interval and gameplay implementation.
 * Consolidating the event boundary prevents separate loader event
 * registrations and gives the common module one scheduler to own.</p>
 */
public final class ServerTickScheduler {
    private static boolean registered = false;
    private static long tickCount = 0L;
    private static long startOfTick;

    private ServerTickScheduler() {
    }

    public static void register() {
        if (registered) {
            return;
        }

        registered = true;
        Currents.register();
        TickEvent.SERVER_PRE.register(server -> startOfTick = System.nanoTime());
        TickEvent.SERVER_POST.register(ServerTickScheduler::tick);
    }

    private static void tick(MinecraftServer server) {
        tickCount++;

        /*
         * Preserve the existing subsystem order, then update only loaded
         * entities explicitly registered with the dungeon encounter managers.
         */
        Currents.tick(server);
        porker.pp_legendarydungeons.world_events.WorldEvents.tick(server, tickCount);
        EntityLegendarySummonTicker.tick(server, tickCount);
        FeatureTicker.tick(server, tickCount);
        DungeonPokemonManager.tick(server, tickCount);
        DungeonMobManager.tick(server, tickCount);
        CombatDiagnostics.tick(server, tickCount);
        CombatProvocation.tick(server, tickCount);
        ItemGimmickTicker.tick(server, tickCount);
        SecretTicker.tick(server, tickCount);
        ChartingQueue.tick(server, startOfTick);
        if (PerformanceDiagnostics.ENABLED && tickCount % 20 == 0) PerformanceDiagnostics.tick(server);
    }

    /**
     * Resets interval alignment between integrated or dedicated server runs in
     * the same JVM. The Architectury event itself remains registered once.
     */
    public static void reset() {
        tickCount = 0L;
        PerformanceDiagnostics.reset();
        Currents.reset();
        ChartingQueue.stop();
    }
}
