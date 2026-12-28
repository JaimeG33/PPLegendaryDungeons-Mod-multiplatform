package porker.pp_legendarydungeons.world_events;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

import java.util.function.Consumer;

/**
 * Internal per-dimension integration storage. Call on the server thread.
 * Reads return copies so callers cannot mutate saved data without marking it dirty.
 */
final class IntegrationStore {
    private final EventData data;
    private final String namespace;

    IntegrationStore(ServerLevel level, String namespace) {
        this.data = EventData.get(level);
        this.namespace = namespace;
    }

    CompoundTag read(String key) {
        var stores = data.root.getCompound("IntegrationData");
        return stores.getCompound(namespace).getCompound(key).copy();
    }

    boolean contains(String key) {
        return data.root.getCompound("IntegrationData").getCompound(namespace)
                .contains(key, net.minecraft.nbt.Tag.TAG_COMPOUND);
    }

    void update(String key, Consumer<CompoundTag> change) {
        var entry = read(key);
        change.accept(entry);
        data.integrationStore(namespace).put(key, entry);
        data.setDirty();
    }

    void remove(String key) {
        var stores = data.root.getCompound("IntegrationData").getCompound(namespace);
        if (stores.contains(key)) {
            stores.remove(key);
            data.setDirty();
        }
    }
}
