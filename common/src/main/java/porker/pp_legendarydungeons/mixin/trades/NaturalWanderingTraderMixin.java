package porker.pp_legendarydungeons.mixin.trades;

import net.minecraft.world.entity.npc.WanderingTrader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import porker.pp_legendarydungeons.features.wtraders.natural.NaturalWanderingTraderService;

/**
 * Runs after vanilla has assembled a wandering trader's normal offers.
 *
 * <p>The service verifies that this entity is the UUID currently tracked by
 * vanilla's natural wandering-trader spawner. The explicit caravan command
 * opts into the same selection. Other spawns are ignored in production.</p>
 */
@Mixin(WanderingTrader.class)
public abstract class NaturalWanderingTraderMixin {
    @Inject(method = "aiStep", at = @At("HEAD"))
    private void ppLegendaryDungeons$expireVisit(CallbackInfo callback) {
        WanderingTrader trader = (WanderingTrader)(Object)this;
        if (!(trader.level() instanceof net.minecraft.server.level.ServerLevel level)
                || trader.isTrading() || trader.tickCount % 20 != 0) return;
        for (String tag : trader.getTags()) {
            if (!tag.startsWith("pp_visit_end_")) continue;
            try {
                long end = Long.parseLong(tag.substring("pp_visit_end_".length()));
                if (level.getServer().overworld().getDayTime()/24000L >= end) trader.setDespawnDelay(1);
            } catch (NumberFormatException ignored) {
                // Unrelated command-authored tag.
            }
        }
    }

    @Inject(
            method = "updateTrades",
            at = @At("TAIL")
    )
    private void ppLegendaryDungeons$applyNaturalTraderSelection(
            CallbackInfo callbackInfo
    ) {
        NaturalWanderingTraderService.applyAfterVanillaOffers(
                (WanderingTrader) (Object) this
        );
    }
}
