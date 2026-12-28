package porker.pp_legendarydungeons.world_events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

final class EventData extends SavedData {
    final CompoundTag root;
    private EventData(CompoundTag tag) {
        root = tag;
        if (!tag.contains("EventDataVersion")) {
            tag.putInt("EventDataVersion",2);
            setDirty();
        }
    }

    static EventData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(() -> new EventData(new CompoundTag()),
                (tag, registries) -> new EventData(tag), null), "pp_legendarydungeons_world_events");
    }

    /** Isolated storage for integrations. Existing event keys remain untouched. */
    CompoundTag integrationStore(String namespace) {
        if (!root.contains("IntegrationData", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            root.put("IntegrationData", new CompoundTag());
            setDirty();
        }
        var stores = root.getCompound("IntegrationData");
        if (!stores.contains(namespace, net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            stores.put(namespace, new CompoundTag());
            setDirty();
        }
        return stores.getCompound(namespace);
    }

    CompoundTag site(String id, BlockPos pos) {
        String key = id + "/" + pos.asLong();
        if (!root.contains(key)) {
            CompoundTag entry = new CompoundTag();
            entry.putLong("Pos", pos.asLong());
            entry.putString("Definition", id);
            root.put(key, entry);
            setDirty();
        }
        return root.getCompound(key);
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        return tag.merge(root);
    }
}
