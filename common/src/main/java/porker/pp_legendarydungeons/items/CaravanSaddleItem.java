package porker.pp_legendarydungeons.items;

import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import porker.pp_legendarydungeons.LegendaryDungeons;

import java.util.List;

public final class CaravanSaddleItem extends Item {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(LegendaryDungeons.MOD_ID, Registries.ITEM);
    public static final RegistrySupplier<CaravanSaddleItem> SADDLE = ITEMS.register("poke_caravan_saddle", CaravanSaddleItem::new);

    private CaravanSaddleItem() {
        super(new Properties().stacksTo(1).component(DataComponents.BASE_COLOR, DyeColor.BLUE));
    }

    public static void register() {
        ITEMS.register();
    }

    public static ItemStack stack(DyeColor color) {
        ItemStack stack = new ItemStack(SADDLE.get());
        stack.set(DataComponents.BASE_COLOR, color);
        return stack;
    }

    public static DyeColor color(ItemStack stack) {
        return stack.getOrDefault(DataComponents.BASE_COLOR, DyeColor.BLUE);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.pp_legendarydungeons.poke_caravan_saddle.color",
                Component.translatable("color.minecraft." + color(stack).getName())).withStyle(ChatFormatting.GRAY));
    }
}
