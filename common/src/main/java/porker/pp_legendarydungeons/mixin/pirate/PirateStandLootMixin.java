package porker.pp_legendarydungeons.mixin.pirate;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import porker.pp_legendarydungeons.items.PillagerPirateStandItem;
import porker.pp_sas.stand.CorpseLoot;

@Mixin(value = CorpseLoot.class, remap = false)
abstract class PirateStandLootMixin {
    // Both the normal stand drop and Silk Touch recovery go through this consumer.
    @ModifyArg(method = "roll", at = @At(value = "INVOKE",
            target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V"), index = 0)
    private static Object ppLegendaryDungeons$recoverPirate(Object drop, @Local(argsOnly = true) ArmorStand stand) {
        if (drop instanceof ItemStack stack && stack.is(Items.ARMOR_STAND) && PillagerPirateStandItem.matches(stand)) {
            return PillagerPirateStandItem.recover(stack);
        }
        return drop;
    }
}
