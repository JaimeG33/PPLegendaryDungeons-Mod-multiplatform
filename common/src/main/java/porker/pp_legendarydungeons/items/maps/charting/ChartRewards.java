package porker.pp_legendarydungeons.items.maps.charting;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.Set;

/** A vanilla map can be copied indefinitely. Grant one expert top-up per original chart. */
final class ChartRewards extends SavedData {
    private static final Factory<ChartRewards> FACTORY =
            new Factory<>(ChartRewards::new, ChartRewards::load, null);
    private final Set<Integer> upgraded = new HashSet<>();

    static int award(ServerPlayer player, int levels, Integer originalId) {
        if (originalId != null) {
            ChartRewards data = player.serverLevel().getServer().overworld().getDataStorage()
                    .computeIfAbsent(FACTORY, "pp_legendarydungeons_chart_rewards");
            if (!data.upgraded.add(originalId)) return 0;
            data.setDirty();
            levels -= ChartWork.Method.TABLE.levels;
        }
        player.giveExperienceLevels(levels);
        return levels;
    }

    private static ChartRewards load(CompoundTag tag, HolderLookup.Provider registries) {
        ChartRewards data = new ChartRewards();
        for (int id : tag.getIntArray("upgraded")) data.upgraded.add(id);
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putIntArray("upgraded", upgraded.stream().mapToInt(Integer::intValue).toArray());
        return tag;
    }
}
