package porker.pp_legendarydungeons.items.maps_findrandom;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.items.ItemGimmickContext;
import porker.pp_legendarydungeons.items.maps.MapCoordinateHelper;
import porker.pp_legendarydungeons.items.maps.MapCoordinates;
import porker.pp_legendarydungeons.items.maps.MapLoreGimmick;
import porker.pp_legendarydungeons.items.maps.MapResolutionRetry;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Adds post-purchase lore to broad random maps.
 *
 * <p>Failed target resolution is retried twice at six-second intervals. The
 * second and third attempts use one saturated doubling of the locate radius.</p>
 */
public final class RandomMapLoreGimmick {
    private RandomMapLoreGimmick() {
    }

    public static boolean process(ItemGimmickContext context, CustomData data) {
        return process(context, data.copyTag());
    }

    public static boolean process(ItemGimmickContext context, CompoundTag tag) {
        ItemStack stack = context.stack();

        if (!stack.is(Items.FILLED_MAP)) {
            return false;
        }

        if (tag.getBoolean(RandomMapGimmickData.COORDS_REVEALED_KEY)) {
            return false;
        }

        String groupId = tag.getString(RandomMapGimmickData.GROUP_KEY);

        if (groupId == null || groupId.isBlank()) {
            return false;
        }

        Optional<RandomMapGroup> group = RandomMapRegistry.getGroup(groupId);

        if (group.isEmpty()) {
            return false;
        }

        long gameTime = context.player().serverLevel().getGameTime();

        if (MapResolutionRetry.isWaiting(tag, gameTime)) {
            return false;
        }

        int attempt = MapResolutionRetry.nextAttempt(tag);
        Optional<MapCoordinates> coordinates = MapCoordinateHelper.getStoredCoordinates(tag)
                .or(() -> MapCoordinateHelper.getMapCenter(
                        stack,
                        context.player().serverLevel()
                ));

        Optional<RandomMapTarget> resolvedTarget = resolveTarget(
                context,
                tag,
                group.get(),
                coordinates,
                attempt
        );

        boolean fullyResolved = coordinates.isPresent() && resolvedTarget.isPresent();

        if (!fullyResolved && MapResolutionRetry.hasAnotherAttempt(attempt)) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, updatedTag -> {
                coordinates.ifPresent(coords -> {
                    updatedTag.putInt(RandomMapGimmickData.TARGET_X_KEY, coords.x());
                    updatedTag.putInt(RandomMapGimmickData.TARGET_Z_KEY, coords.z());
                });

                if (resolvedTarget.isPresent()) {
                    updatedTag.putBoolean(RandomMapGimmickData.RESOLVED_KEY, true);
                    updatedTag.putString(
                            RandomMapGimmickData.RESOLVED_TARGET_KEY,
                            resolvedTarget.get().id()
                    );
                } else {
                    updatedTag.putBoolean(RandomMapGimmickData.RESOLVED_KEY, false);
                    updatedTag.remove(RandomMapGimmickData.RESOLVED_TARGET_KEY);
                }

                MapResolutionRetry.markPending(updatedTag, attempt, gameTime);
            });

            return true;
        }

        addLore(stack, group.get(), resolvedTarget, coordinates);

        CustomData.update(DataComponents.CUSTOM_DATA, stack, updatedTag -> {
            updatedTag.putBoolean(RandomMapGimmickData.COORDS_REVEALED_KEY, true);

            coordinates.ifPresent(coords -> {
                updatedTag.putInt(RandomMapGimmickData.TARGET_X_KEY, coords.x());
                updatedTag.putInt(RandomMapGimmickData.TARGET_Z_KEY, coords.z());
            });

            if (resolvedTarget.isPresent()) {
                updatedTag.putBoolean(RandomMapGimmickData.RESOLVED_KEY, true);
                updatedTag.putString(
                        RandomMapGimmickData.RESOLVED_TARGET_KEY,
                        resolvedTarget.get().id()
                );
            } else {
                updatedTag.putBoolean(RandomMapGimmickData.RESOLVED_KEY, false);
                updatedTag.remove(RandomMapGimmickData.RESOLVED_TARGET_KEY);
            }

            MapResolutionRetry.clear(updatedTag);
        });

        if (resolvedTarget.isEmpty()) {
            LegendaryDungeons.LOGGER.warn(
                    "[Random Map] Could not identify a target for group {} after {} attempts. Map center: {}. Final locate radius: {} chunks. Checked tags: {}.",
                    group.get().id(),
                    attempt,
                    coordinates.map(coords -> "X=" + coords.x() + ", Z=" + coords.z())
                            .orElse("unknown"),
                    RandomMapResolver.locateRadiusForAttempt(attempt),
                    group.get().targets().stream()
                            .map(RandomMapTarget::structureTagId)
                            .toList()
            );
        }

        return true;
    }

    private static Optional<RandomMapTarget> resolveTarget(
            ItemGimmickContext context,
            CompoundTag tag,
            RandomMapGroup group,
            Optional<MapCoordinates> coordinates,
            int attempt
    ) {
        if (tag.contains(RandomMapGimmickData.RESOLVED_TARGET_KEY)) {
            String resolvedTargetId = tag.getString(
                    RandomMapGimmickData.RESOLVED_TARGET_KEY
            );

            Optional<RandomMapTarget> existingTarget = group.getTarget(
                    resolvedTargetId
            );

            if (existingTarget.isPresent()) {
                return existingTarget;
            }
        }

        if (coordinates.isEmpty()) {
            return Optional.empty();
        }

        MapCoordinates coords = coordinates.get();
        var current = context.player().serverLevel();
        var saved = MapItem.getSavedData(context.stack(), current);
        var level = saved == null ? current : current.getServer().getLevel(saved.dimension);
        if (level == null) return Optional.empty();
        BlockPos mapCenter = new BlockPos(coords.x(), 0, coords.z());

        return RandomMapResolver.resolve(
                        level,
                        mapCenter,
                        group,
                        attempt
                )
                .map(RandomMapResolution::target);
    }

    private static void addLore(
            ItemStack stack,
            RandomMapGroup group,
            Optional<RandomMapTarget> resolvedTarget,
            Optional<MapCoordinates> coordinates
    ) {
        List<Component> lines = new ArrayList<>();

        ItemLore existingLore = stack.get(DataComponents.LORE);

        if (existingLore != null) {
            lines.addAll(existingLore.lines());
        }

        if (!lines.isEmpty()) {
            lines.add(Component.empty());
        }

        appendLines(lines, group, resolvedTarget, coordinates);
        if (lines.size() <= ItemLore.MAX_LINES) stack.set(DataComponents.LORE, new ItemLore(lines));
    }

    public static void appendLines(List<Component> lines, RandomMapGroup group,
                                   Optional<RandomMapTarget> resolvedTarget, Optional<MapCoordinates> coordinates) {
        appendDescription(lines, group, resolvedTarget);
        MapLoreGimmick.appendCoordinates(lines, coordinates);
    }

    public static void appendDescription(List<Component> lines, RandomMapGroup group,
                                         Optional<RandomMapTarget> resolvedTarget) {
        lines.add(Component.literal(group.displayName())
                .withStyle(ChatFormatting.GOLD));
        lines.addAll(group.fallbackDescriptionLines());

        if (resolvedTarget.isPresent()) {
            RandomMapTarget target = resolvedTarget.get();

            lines.add(Component.empty());
            lines.add(Component.literal("Identified destination:")
                    .withStyle(ChatFormatting.DARK_AQUA));
            lines.add(Component.literal(target.displayName())
                    .withStyle(ChatFormatting.AQUA));
            lines.addAll(target.descriptionLines());
        } else {
            lines.add(Component.empty());
            lines.add(Component.literal("Specific destination could not be identified.")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
