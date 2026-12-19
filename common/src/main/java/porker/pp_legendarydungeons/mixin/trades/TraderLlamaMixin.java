package porker.pp_legendarydungeons.mixin.trades;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.animal.horse.TraderLlama;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import porker.pp_legendarydungeons.features.wtraders.CopperajahTrader;
import porker.pp_legendarydungeons.features.wtraders.DefendCaravanMountGoal;

@Mixin(TraderLlama.class)
abstract class TraderLlamaMixin extends Llama {
    protected TraderLlamaMixin(EntityType<? extends Llama> type, Level level) {
        super(type, level);
    }

    @Inject(method = "registerGoals", at = @At("TAIL"))
    private void ppLegendaryDungeons$defendMount(CallbackInfo callback) {
        targetSelector.addGoal(1, new DefendCaravanMountGoal(this));
    }

    @Override public boolean canAttack(LivingEntity target) {
        return !DefendCaravanMountGoal.isProtected(this, target) && super.canAttack(target);
    }

    // Both the type check and the cast in maybeDespawn must resolve the same trader.
    @Redirect(method = {"isLeashedToWanderingTrader", "maybeDespawn", "doPlayerRide"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/animal/horse/TraderLlama;getLeashHolder()Lnet/minecraft/world/entity/Entity;"))
    private Entity ppLegendaryDungeons$traderForDespawnAndRiding(TraderLlama llama) {
        return CopperajahTrader.traderForLlama(llama.getLeashHolder());
    }
}
