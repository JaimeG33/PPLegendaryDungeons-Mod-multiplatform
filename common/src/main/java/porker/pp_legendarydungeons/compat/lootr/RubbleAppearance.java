package porker.pp_legendarydungeons.compat.lootr;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.loot.LootTable;
import porker.pp_legendarydungeons.setup.ModBlocks;

/** Implemented only by Lootr's brushable entity, if present. */
public interface RubbleAppearance {
    // Inherited from Lootr IClientOpeners, including its team-sharing rules.
    boolean hasClientOpened(Player player);

    String UPDATE_KEY = "pp_legendarydungeons:crystal_rubble";
    // Lootr 1.21.1 provides this public method. Older implementations can opt out.
    default ResourceKey<LootTable> getInfoLootTable() {
        return null;
    }

    default String ppLegendaryDungeons$rubbleId() {
        ResourceKey<LootTable> table = getInfoLootTable();
        if (table == null) return "";
        String name = table.location().toString();
        for (var pile : ModBlocks.RUBBLE_PILES) {
            if (pile.table().equals(name)) return pile.id();
        }
        return "";
    }

    ModBlocks.RubblePile ppLegendaryDungeons$rubblePile();
    void ppLegendaryDungeons$setRubblePile(ModBlocks.RubblePile pile);
}
