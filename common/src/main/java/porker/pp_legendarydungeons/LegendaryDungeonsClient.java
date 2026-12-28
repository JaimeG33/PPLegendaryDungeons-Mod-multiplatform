package porker.pp_legendarydungeons;

import porker.pp_legendarydungeons.tidal.TidalClient;

import dev.architectury.registry.client.rendering.RenderTypeRegistry;
import net.minecraft.client.renderer.RenderType;
import porker.pp_legendarydungeons.setup.ModBlocks;
import porker.pp_legendarydungeons.client.animated_blocks.AnimatedBlockEntityRenderers;
import porker.pp_legendarydungeons.dungeon_rules.client.DungeonRuleClientNetworking;
import porker.pp_legendarydungeons.client.maps.ChartEffects;
import porker.pp_legendarydungeons.client.CaravanSaddleWheel;

/**
 * Loader-neutral client initialization boundary.
 *
 * <p>Fabric and the NeoForge client bootstrap both call {@link #init()}.
 * This class must never be referenced from dedicated-server initialization.</p>
 */
public final class LegendaryDungeonsClient {
    private static boolean initialized = false;

    private LegendaryDungeonsClient() {
    }

    public static void init() {
        if (initialized) {
            return;
        }

        initialized = true;
        ModBlocks.RUBBLE_PILES.forEach(pile -> RenderTypeRegistry.register(RenderType.cutout(), pile.block().get()));
        RenderTypeRegistry.register(RenderType.cutout(), ModBlocks.DEPLETED_RUBBLE.get());
        AnimatedBlockEntityRenderers.register();
        DungeonRuleClientNetworking.register();
        CaravanSaddleWheel.register();
        porker.pp_legendarydungeons.client.EventMoveWheel.register();
        TidalClient.register();
        ChartEffects.register();
    }
}
