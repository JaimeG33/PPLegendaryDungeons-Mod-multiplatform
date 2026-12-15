package porker.pp_legendarydungeons.setup;

import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.items.GeodeItem;

public final class ModGeodes {
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(LegendaryDungeons.MOD_ID, Registries.ITEM);

    public static final RegistrySupplier<GeodeItem> COMMON =
            geode("common_geode", "standard_rubble_pile1", Rarity.COMMON, 0.85F);
    public static final RegistrySupplier<GeodeItem> RARE =
            geode("rare_geode", "standard_rubble_pile2", Rarity.UNCOMMON, 1.0F);
    public static final RegistrySupplier<GeodeItem> SECRET =
            geode("secret_geode", "secret_rubble_pile", Rarity.RARE, 1.15F);
    public static final RegistrySupplier<GeodeItem> ROYAL =
            geode("royal_geode", "royal_rubble_pile", Rarity.EPIC, 1.3F);

    private ModGeodes() {
    }

    private static RegistrySupplier<GeodeItem> geode(String id, String table, Rarity rarity, float pitch) {
        return ITEMS.register(id, () -> new GeodeItem(new Item.Properties().rarity(rarity), table, pitch));
    }

    public static void register() {
        ITEMS.register();
    }
}
