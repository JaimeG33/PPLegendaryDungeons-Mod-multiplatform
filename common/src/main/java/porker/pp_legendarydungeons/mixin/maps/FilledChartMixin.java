package porker.pp_legendarydungeons.mixin.maps;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import porker.pp_legendarydungeons.items.maps.charting.ChartWork;

/** Coordinate improvements use the same carried-stack lifecycle as the uncharted item. */
@Mixin(MapItem.class)
abstract class FilledChartMixin {
    @Inject(method = "inventoryTick", at = @At("HEAD"))
    private void ppLegendaryDungeons$improve(ItemStack stack, Level level, Entity entity,
                                             int slot, boolean selected, CallbackInfo callback) {
        if (entity instanceof ServerPlayer player) ChartWork.observe(player, stack);
    }
}
