package porker.pp_legendarydungeons.mixin.trades;

import com.cobblemon.mod.common.client.render.models.blockbench.LocatorBone;
import com.cobblemon.mod.common.client.render.models.blockbench.TexturedModel;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.features.wtraders.CopperajahTrader;

import java.util.HashMap;
import java.util.List;

/** Add only a locator during baking, keeping the installed model, poses and textures. */
@Mixin(value = TexturedModel.class, remap = false)
abstract class CopperajahSeatMixin {
    @Inject(method = "createWithUvOverride", at = @At("HEAD"))
    private void ppLegendaryDungeons$seat(int u, int v, Integer width, Integer height,
                                         CallbackInfoReturnable<LayerDefinition> callback) {
        var geometry = ((TexturedModel) (Object) this).getGeometry();
        if (geometry == null || geometry.isEmpty()) return;
        var model = geometry.getFirst();
        if (model.getBones() == null || model.getBones().isEmpty()
                || !"copperajah".equals(model.getBones().getFirst().getName())
                || !"geometry.copperajah".equals(model.getDescription().getIdentifier())) return;
        for (var bone : model.getBones()) {
            if (!"torso".equals(bone.getName())) continue;
            var locators = new HashMap<String, LocatorBone>();
            if (bone.getLocators() != null) locators.putAll(bone.getLocators());
            locators.putIfAbsent(CopperajahTrader.SEAT, new LocatorBone(
                    List.of(0F, CopperajahTrader.SEAT_Y, CopperajahTrader.SEAT_Z), List.of(0F, 0F, 0F)));
            bone.setLocators(locators);
            break;
        }
    }
}
