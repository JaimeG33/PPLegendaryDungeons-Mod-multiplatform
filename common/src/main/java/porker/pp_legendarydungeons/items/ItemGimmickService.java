package porker.pp_legendarydungeons.items;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import porker.pp_legendarydungeons.items.maps.MapGimmickData;
import porker.pp_legendarydungeons.items.maps.MapLoreGimmick;
import porker.pp_legendarydungeons.items.maps.charting.MapTooltip;
import porker.pp_legendarydungeons.items.maps_findrandom.RandomMapGimmickData;
import porker.pp_legendarydungeons.items.maps_findrandom.RandomMapLoreGimmick;

public final class ItemGimmickService {
    private ItemGimmickService() {
    }

    public static boolean process(ItemGimmickContext context) {
        ItemStack stack = context.stack();
        if (!stack.is(Items.FILLED_MAP)) return false;

        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);

        // Async Locator Refined may temporarily put the origin in a vanilla map's saved center.
        if (customData == null || !customData.contains(MapGimmickData.GIMMICK_KEY)
                || customData.contains("asynclocator.pending")) {
            return false;
        }

        if (customData.contains(MapTooltip.HIDDEN) && !customData.contains(MapTooltip.PENDING)) return false;
        CompoundTag tag = customData.copyTag();

        if (tag.contains(MapTooltip.PENDING)) return MapTooltip.finish(context.player().serverLevel(), stack, tag);

        String gimmick = tag.getString(MapGimmickData.GIMMICK_KEY);

        if (gimmick == null || gimmick.isBlank()) {
            return false;
        }

        return switch (gimmick) {
            case MapGimmickData.MAP_LORE_GIMMICK -> MapLoreGimmick.process(context, tag);
            case RandomMapGimmickData.RANDOM_MAP_LORE_GIMMICK -> RandomMapLoreGimmick.process(context, tag);
            default -> false;
        };
    }
}
