package porker.pp_legendarydungeons.items.maps;

import porker.pp_legendarydungeons.features.wtraders.json.MapMetadataJsonRegistry;

import java.util.Optional;
import java.util.HashMap;
import java.util.Map;

/**
 * Runtime accessor for datapack-defined dedicated-map descriptions.
 */
public final class MapLoreRegistry {
    private static final Map<String, MapLoreEntry> COMPILED = new HashMap<>();

    public static void clear() { COMPILED.clear(); }

    private MapLoreRegistry() {
    }

    public static Optional<MapLoreEntry> get(String targetId) {
        return MapMetadataJsonRegistry.getTarget(targetId)
                .map(target -> COMPILED.computeIfAbsent(target.id, id -> new MapLoreEntry(
                        target.id,
                        MapDescriptionComponents.fromJson(
                                target.descriptionLinesOrEmpty()
                        )
                )));
    }
}
