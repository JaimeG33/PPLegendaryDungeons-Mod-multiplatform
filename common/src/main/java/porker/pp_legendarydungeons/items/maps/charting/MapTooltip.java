package porker.pp_legendarydungeons.items.maps.charting;

import net.minecraft.core.component.DataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import porker.pp_legendarydungeons.items.maps.MapCoordinateHelper;
import porker.pp_legendarydungeons.items.maps.MapCoordinates;
import porker.pp_legendarydungeons.items.maps.MapGimmickData;
import porker.pp_legendarydungeons.items.maps.MapLoreEntry;
import porker.pp_legendarydungeons.items.maps.MapLoreGimmick;
import porker.pp_legendarydungeons.items.maps.MapLoreRegistry;
import porker.pp_legendarydungeons.items.maps_findrandom.RandomMapGimmickData;
import porker.pp_legendarydungeons.items.maps_findrandom.RandomMapGroup;
import porker.pp_legendarydungeons.items.maps_findrandom.RandomMapLoreGimmick;
import porker.pp_legendarydungeons.items.maps_findrandom.RandomMapRegistry;
import porker.pp_legendarydungeons.items.maps_findrandom.RandomMapTarget;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** A confirmed destination never needs another locate to recover missing text after a reload. */
public final class MapTooltip {
    public static final String PENDING = "pp_map_text_pending";
    // The original map ID survives vanilla copying and locking. Only newly self-charted
    // dungeon maps carry this marker, so existing completed maps remain unchanged.
    public static final String HIDDEN = "pp_chart_hidden_origin";
    static final String STRUCTURE = "pp_map_structure";
    private static final String START = "pp_chart_text_start";
    private static final String LENGTH = "pp_chart_text_length";

    private MapTooltip() {}

    private static Optional<RandomMapTarget> identify(ServerLevel level, CompoundTag data, RandomMapGroup group) {
        if (!data.contains(STRUCTURE)) {
            return group.getTarget(data.getString(RandomMapGimmickData.RESOLVED_TARGET_KEY));
        }
        var id = ResourceLocation.tryParse(data.getString(STRUCTURE));
        if (id == null) return Optional.empty();
        var holder = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolder(id);
        if (holder.isEmpty()) return Optional.empty();
        var matches = group.targets().stream().filter(t -> holder.get().is(t.structureTag())).toList();
        return matches.size() == 1 ? Optional.of(matches.getFirst()) : Optional.empty();
    }

    private static void appendEstimate(List<Component> lines, Optional<MapCoordinates> coordinates, boolean hidden) {
        if (!hidden) {
            MapLoreGimmick.appendCoordinates(lines, coordinates);
            return;
        }
        lines.add(Component.empty());
        for (String key : List.of("uncertain", "expert_hint")) {
            lines.add(UnchartedMapItem.message(key).copy().withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
    }

    /** Replace only the hint. No locate, map allocation or metadata lookup on an upgrade. */
    static boolean reveal(ItemStack stack, CompoundTag data) {
        var coordinates = MapCoordinateHelper.getStoredCoordinates(data);
        if (!data.contains(HIDDEN) || coordinates.isEmpty()) return false;
        var lines = new ArrayList<>(stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        int first = -1;
        for (int i = 0; i + 1 < lines.size(); i++) {
            if (isHint(lines.get(i), "uncertain") && isHint(lines.get(i + 1), "expert_hint")) {
                first = i;
                break;
            }
        }
        if (first < 0) return false;
        var estimate = new ArrayList<Component>();
        MapLoreGimmick.appendCoordinates(estimate, coordinates);
        // The separator and any provisional text range stay in place.
        lines.set(first, estimate.get(1));
        lines.set(first + 1, estimate.get(2));
        stack.set(DataComponents.LORE, new ItemLore(lines));
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.remove(HIDDEN);
            tag.putBoolean(MapGimmickData.COORDS_REVEALED_KEY, true);
            UnchartedMapItem.clearProgress(tag);
        });
        return true;
    }

    private static boolean isHint(Component line, String key) {
        return line.getContents() instanceof TranslatableContents text
                && text.getKey().equals(UnchartedMapItem.translationKey(key));
    }

    public static boolean finish(ServerLevel level, ItemStack stack, CompoundTag data) {
        var coordinates = MapCoordinateHelper.getStoredCoordinates(data);
        if (coordinates.isEmpty()) return false;

        boolean hidden = data.contains(HIDDEN);
        // Reuse the existing formatters. Replace only our provisional lines on metadata recovery.
        var addition = new ArrayList<Component>();
        boolean complete;
        Optional<RandomMapTarget> target;
        if (RandomMapGimmickData.RANDOM_MAP_LORE_GIMMICK.equals(data.getString(MapGimmickData.GIMMICK_KEY))) {
            var group = RandomMapRegistry.getGroup(data.getString(RandomMapGimmickData.GROUP_KEY));
            target = group.flatMap(g -> identify(level, data, g));
            complete = target.isPresent();
            RandomMapLoreGimmick.appendDescription(addition, group.orElseGet(() -> new RandomMapGroup(
                    "", stack.getHoverName().getString(), List.of(), List.of())), target);
        } else {
            target = Optional.empty();
            var entry = MapLoreRegistry.get(data.getString(MapGimmickData.MAP_TARGET_KEY));
            complete = entry.isPresent();
            addition.addAll(entry.orElseGet(() -> new MapLoreEntry(
                    "", List.of(UnchartedMapItem.message("missing")))).descriptionLines());
        }
        appendEstimate(addition, coordinates, hidden);
        var lines = new ArrayList<Component>(stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        int start = data.contains(START) ? data.getInt(START) : lines.size();
        int previous = data.getInt(LENGTH);
        if (start < 0 || previous < 0 || start > lines.size() || previous > lines.size() - start) return false;
        if (start > 0) addition.addFirst(Component.empty());
        if (lines.size() - previous + addition.size() > ItemLore.MAX_LINES) {
            // An oversized pack description must not cost the player their coordinates.
            addition.clear();
            appendEstimate(addition, coordinates, hidden);
            if (lines.size() - previous + addition.size() > ItemLore.MAX_LINES) return false;
            complete = false;
        }
        if (!complete && lines.subList(start, start + previous).equals(addition)) return false;
        lines.subList(start, start + previous).clear();
        lines.addAll(start, addition);
        stack.set(DataComponents.LORE, new ItemLore(lines));
        boolean resolved = complete;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putBoolean(MapGimmickData.COORDS_REVEALED_KEY, !hidden);
            if (resolved) {
                tag.remove(PENDING);
                target.ifPresent(hit -> {
                    tag.putBoolean(RandomMapGimmickData.RESOLVED_KEY, true);
                    tag.putString(RandomMapGimmickData.RESOLVED_TARGET_KEY, hit.id());
                });
                tag.remove(START);
                tag.remove(LENGTH);
            } else {
                tag.putInt(START, start);
                tag.putInt(LENGTH, addition.size());
            }
        });
        return true;
    }
}
