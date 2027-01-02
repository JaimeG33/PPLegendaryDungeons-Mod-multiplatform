package porker.pp_legendarydungeons;

import net.fabricmc.api.ClientModInitializer;
import porker.pp_legendarydungeons.client.PillagerPirateRenderer;
import porker.pp_legendarydungeons.tidal.TidalClient;

/**
 * Thin Fabric client entrypoint.
 */
public final class ProfessorPorkersLegendaryDungeonsClient
        implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        TidalClient.registerColors();
        PillagerPirateRenderer.register();
        LegendaryDungeonsClient.init();
    }
}
