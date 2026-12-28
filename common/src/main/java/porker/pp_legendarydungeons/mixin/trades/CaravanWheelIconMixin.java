package porker.pp_legendarydungeons.mixin.trades;

import com.cobblemon.mod.common.client.gui.interact.wheel.InteractWheelButton;
import com.cobblemon.mod.common.client.gui.interact.wheel.Orientation;
import kotlin.Pair;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import porker.pp_legendarydungeons.client.CaravanSaddleWheel;

@Mixin(InteractWheelButton.class)
abstract class CaravanWheelIconMixin {
    @Shadow(remap = false) @Final private ResourceLocation iconResource;
    @Shadow(remap = false) @Final private Orientation orientation;

    @Invoker(value = "getIconPosition", remap = false)
    protected abstract Pair<Float, Float> pp$getIconPosition(Orientation orientation);

    // Keep the button background and tooltip. Replace only our icon with the live item model.
    @Inject(method = "renderWidget", cancellable = true, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/cobblemon/mod/common/client/gui/interact/wheel/InteractWheelButton;getIconPosition(" +
                    "Lcom/cobblemon/mod/common/client/gui/interact/wheel/Orientation;)Lkotlin/Pair;",
            remap = false))
    private void pp$drawChest(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        var pos = pp$getIconPosition(orientation);
        if (porker.pp_legendarydungeons.client.EventMoveWheel.draw(iconResource,graphics,
                pos.getFirst()*InteractWheelButton.ICON_SCALE,pos.getSecond()*InteractWheelButton.ICON_SCALE)) {
            ci.cancel();
            return;
        }
        if (!CaravanSaddleWheel.CHEST_ICON.equals(iconResource)) return;
        graphics.renderItem(Items.CHEST.getDefaultInstance(),
                Math.round(pos.getFirst() * InteractWheelButton.ICON_SCALE),
                Math.round(pos.getSecond() * InteractWheelButton.ICON_SCALE));
        ci.cancel();
    }
}
