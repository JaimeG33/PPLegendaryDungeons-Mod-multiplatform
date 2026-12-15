package porker.pp_legendarydungeons.compat.lootr;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootTable;
import porker.pp_legendarydungeons.LegendaryDungeons;

import java.util.Set;

/** Implemented only by Lootr's brushable entity, if present. */
public interface RubbleAppearance {
    String UPDATE_KEY = "pp_legendarydungeons:crystal_rubble";
    Set<String> TABLES = Set.of(
            "dungeons/crystal_caves/dig_standard_rubble",
            "dungeons/crystal_caves/dig_standard_rubble2",
            "dungeons/crystal_caves/dig_secret_rubble",
            "dungeons/crystal_caves/dig_royal_rubble"
    );

    // Lootr 1.21.1 provides this public method. Older implementations can opt out.
    default ResourceKey<LootTable> getInfoLootTable() {
        return null;
    }

    default boolean ppLegendaryDungeons$isRubbleTable() {
        ResourceKey<LootTable> table = getInfoLootTable();
        return table != null && LegendaryDungeons.MOD_ID.equals(table.location().getNamespace())
                && TABLES.contains(table.location().getPath());
    }

    boolean ppLegendaryDungeons$showRubble();
    void ppLegendaryDungeons$showRubble(boolean value);
}
