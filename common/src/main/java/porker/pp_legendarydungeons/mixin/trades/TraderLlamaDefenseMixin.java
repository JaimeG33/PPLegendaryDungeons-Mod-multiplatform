package porker.pp_legendarydungeons.mixin.trades;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.Llama;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import porker.pp_legendarydungeons.features.wtraders.CopperajahTrader;

@Mixin(targets = "net.minecraft.world.entity.animal.horse.TraderLlama$TraderLlamaDefendWanderingTraderGoal")
abstract class TraderLlamaDefenseMixin {
    @Redirect(method = {"canUse", "start"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/animal/horse/Llama;getLeashHolder()Lnet/minecraft/world/entity/Entity;"))
    private Entity ppLegendaryDungeons$defendRider(Llama llama) {
        return CopperajahTrader.traderForLlama(llama.getLeashHolder());
    }
}
