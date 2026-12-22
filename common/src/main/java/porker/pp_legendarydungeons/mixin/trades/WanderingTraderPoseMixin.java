package porker.pp_legendarydungeons.mixin.trades;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.WanderingTrader;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VillagerModel.class)
abstract class WanderingTraderPoseMixin {
    @Shadow @Final private ModelPart root;
    @Shadow @Final private ModelPart rightLeg;
    @Shadow @Final private ModelPart leftLeg;

    @Unique private boolean pp$seated;
    @Unique private float pp$originalY;

    // Vanilla rewrites both leg angles each frame, but leaves the shared model's root alone.
    @Inject(method = "setupAnim", at = @At("HEAD"))
    private void pp$restoreHeight(Entity entity, float swing, float amount, float age,
                                  float yaw, float pitch, CallbackInfo ci) {
        if (pp$seated) {
            root.y = pp$originalY;
            pp$seated = false;
        }
    }

    @Inject(method = "setupAnim", at = @At("TAIL"))
    private void pp$seatTrader(Entity entity, float swing, float amount, float age,
                               float yaw, float pitch, CallbackInfo ci) {
        if (!(entity instanceof WanderingTrader) || !(entity.getVehicle() instanceof PokemonEntity)) return;

        pp$originalY = root.y;
        pp$seated = true;
        root.y += 4.0F; // Positive model Y lowers the hips onto the blanket.
        rightLeg.xRot = leftLeg.xRot = (float) Math.toRadians(-85);
        rightLeg.yRot = (float) Math.toRadians(10);
        leftLeg.yRot = -rightLeg.yRot;
    }
}
