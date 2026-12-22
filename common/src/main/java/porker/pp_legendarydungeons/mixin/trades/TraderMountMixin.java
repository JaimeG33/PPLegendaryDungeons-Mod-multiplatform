package porker.pp_legendarydungeons.mixin.trades;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.entity.pokemon.PokemonServerDelegate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.WanderingTrader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import porker.pp_legendarydungeons.features.wtraders.CaravanMount;
import porker.pp_legendarydungeons.features.wtraders.CaravanTrader;
import porker.pp_legendarydungeons.pokemon.equipment.PokemonChest;

@Mixin(value = PokemonServerDelegate.class, remap = false)
abstract class TraderMountMixin {
    // Restore Cobblemon's normal idle, walk, sleep and swim pose selection for NPC riders.
    @Redirect(method = "updatePoseType", at = @At(value = "INVOKE",
            target = "Ljava/util/Collection;isEmpty()Z", ordinal = 0))
    private boolean ppLegendaryDungeons$nativePoses(java.util.Collection<?> passengers) {
        return passengers.isEmpty() || CaravanTrader.seatedTrader(
                ((PokemonServerDelegate) (Object) this).getEntity()) != null;
    }

    @Inject(method = "tick(Lcom/cobblemon/mod/common/entity/pokemon/PokemonEntity;)V", at = @At("TAIL"))
    private void ppLegendaryDungeons$updateTrader(PokemonEntity mount, CallbackInfo callback) {
        CaravanTrader.tick(mount);
    }

    // A player sends offsets from the animated locator. An NPC has no client to send them.
    @Inject(method = "positionRider", at = @At("HEAD"), cancellable = true)
    private void ppLegendaryDungeons$positionTrader(Entity rider, Entity.MoveFunction move, CallbackInfo callback) {
        if (!(rider instanceof WanderingTrader) || !(rider.getVehicle() instanceof PokemonEntity mount)
                || !CaravanTrader.isSeat(mount, rider)) return;
        double angle = Math.toRadians(mount.yBodyRot);
        var type = CaravanMount.of(mount);
        double scale = type.modelScale(mount);
        double rear = type.seatZ / 16.0 * scale;
        move.accept(rider, mount.getX() + Math.sin(angle) * rear,
                mount.getY() + type.seatY / 16.0 * scale - 0.35,
                mount.getZ() - Math.cos(angle) * rear);
        callback.cancel();
    }

    @Inject(method = "updatePostDeath", at = @At("HEAD"))
    private void ppLegendaryDungeons$dropChest(CallbackInfo callback) {
        var mount = ((PokemonServerDelegate) (Object) this).getEntity();
        PokemonChest.dropWild(mount);
    }
}
