package porker.pp_legendarydungeons.mixin.dungeon_combat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import porker.pp_legendarydungeons.features.dungeon_combat.EncounterProjectile;

@Mixin(Projectile.class)
abstract class EncounterProjectileMixin implements EncounterProjectile {
    @Unique
    private Origin ppLegendaryDungeons$origin;

    @Inject(method = "tick", at = @At("HEAD"))
    private void ppLegendaryDungeons$expireEncounterOrigin(CallbackInfo callback) {
        Projectile projectile = (Projectile) (Object) this;
        if (ppLegendaryDungeons$origin != null && projectile.level() instanceof ServerLevel level
                && level.getGameTime() >= ppLegendaryDungeons$origin.expiresAt()) {
            ppLegendaryDungeons$origin = null;
        }
    }

    @Override
    public Origin ppLegendaryDungeons$getEncounterOrigin() {
        return ppLegendaryDungeons$origin;
    }

    @Override
    public void ppLegendaryDungeons$setEncounterOrigin(Origin origin) {
        ppLegendaryDungeons$origin = origin;
    }
}
