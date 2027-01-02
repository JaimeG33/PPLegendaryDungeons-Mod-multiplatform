package porker.pp_legendarydungeons.setup;

import dev.architectury.registry.CreativeTabRegistry;
import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.DyeColor;
import porker.pp_legendarydungeons.items.CaravanSaddleItem;
import porker.pp_legendarydungeons.LegendaryDungeons;

/**
 * Shared Architectury registration for the mod's creative-mode tab.
 */
public final class ModCreativeTabs {
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(
                    LegendaryDungeons.MOD_ID,
                    Registries.CREATIVE_MODE_TAB
            );

    public static final RegistrySupplier<CreativeModeTab> MAIN =
            TABS.register(
                    "main",
                    () -> CreativeTabRegistry.create(builder -> {
                        builder.title(Component.translatable(
                                "itemGroup.pp_legendarydungeons.main"
                        ));
                        builder.icon(() -> new ItemStack(
                                ModBlocks.CRYSTAL_HEART_ITEM.get()
                        ));
                        builder.displayItems((parameters, output) -> {
                            output.accept(ModBlocks.CRYSTAL_HEART_ITEM.get());
                            output.accept(ModBlocks.TIDAL_CRYSTAL_ITEM.get());
                            output.accept(ModBlocks.INVERTED_TIDAL_CRYSTAL_ITEM.get());
                            output.accept(ModGeodes.COMMON.get());
                            output.accept(ModGeodes.RARE.get());
                            output.accept(ModGeodes.SECRET.get());
                            output.accept(ModGeodes.ROYAL.get());
                            output.accept(PillagerPirates.SPAWN_EGG.get());
                            output.accept(PillagerPirates.STAND.get());
                            for (var color : DyeColor.values()) output.accept(CaravanSaddleItem.stack(color));
                            output.accept(ModBlocks.DUNGEON_RULE_PARENT_ITEM.get());
                            output.accept(ModBlocks.CRYSTAL_RUBBLE.item().get());
                            output.accept(ModBlocks.DEPLETED_RUBBLE_ITEM.get());
                            output.accept(ModBlocks.LOOSE_RUBBLE_ITEM.get());
                            output.accept(ModBlocks.MOVE_CONTROLLER_ITEM.get());
                            output.accept(ModBlocks.POST_ITEM.get());
                            output.accept(ModBlocks.SUSPICIOUS_STONE_ITEM.get());
                            output.accept(ModBlocks.DUNGEON_RULE_ZONE_ITEM.get());
                        });
                    })
            );

    private static boolean registered = false;

    private ModCreativeTabs() {
    }

    public static void register() {
        if (registered) {
            return;
        }

        registered = true;
        TABS.register();
    }
}
