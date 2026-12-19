package porker.pp_legendarydungeons.mixin.trades;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.npc.WanderingTraderSpawner;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.features.wtraders.CopperajahTrader;

@Mixin(WanderingTraderSpawner.class)
abstract class TraderSpawnerMixin {
    // Offers can be generated much later. Roll after vanilla sets the UUID and spawns the llamas.
    @Inject(method = "spawn", at = @At("RETURN"))
    private void ppLegendaryDungeons$rollMount(ServerLevel level, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() || !(level.getLevelData() instanceof ServerLevelData data)) return;
        var id = data.getWanderingTraderId();
        if (id != null && level.getEntity(id) instanceof WanderingTrader trader && trader.tickCount == 0) {
            CopperajahTrader.roll(level, trader);
        }
    }
}
