package porker.pp_legendarydungeons.mixin.pirate;

import net.minecraft.world.entity.monster.Vex;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import porker.pp_legendarydungeons.features.dungeon_combat.CombatStateHolder;

@Mixin(Vex.class)
abstract class PirateVexMixin {
    @Unique private long eld$expiry = -1;

    // Vanilla saves remaining life but not the owner. Only the Pirate selects these Vexes' targets.
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void eld$checkSummon(CallbackInfo callback) {
        Vex vex = (Vex)(Object)this;
        if (vex.level().isClientSide) return;
        if (eld$expiry == -1) {
            eld$expiry = 0;
            String prefix = "eld_pirate_expiry=";
            for (String tag : vex.getTags()) {
                if (!tag.startsWith(prefix)) continue;
                try {
                    eld$expiry = Long.parseLong(tag.substring(prefix.length()));
                } catch (NumberFormatException ignored) {
                    continue;
                }
                ((CombatStateHolder)vex).ppLegendaryDungeons$getTargetSelector().removeAllGoals(goal -> true);
                break;
            }
        }
        if (eld$expiry > 0 && vex.level().getGameTime() >= eld$expiry) {
            vex.discard();
            callback.cancel();
        }
    }
}
