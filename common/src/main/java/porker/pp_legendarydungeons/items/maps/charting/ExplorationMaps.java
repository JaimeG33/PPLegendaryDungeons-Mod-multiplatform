package porker.pp_legendarydungeons.items.maps.charting;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.InteractionEvent;
import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.items.maps.MapGimmickData;

import java.util.Set;

/** ELD loot tables opt in explicitly. Leave vanilla maps and other packs alone. */
public final class ExplorationMaps {
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(LegendaryDungeons.MOD_ID, Registries.ITEM);
    private static final DeferredRegister<LootItemFunctionType<?>> FUNCTIONS =
            DeferredRegister.create(LegendaryDungeons.MOD_ID, Registries.LOOT_FUNCTION_TYPE);
    public static final RegistrySupplier<UnchartedMapItem> CHART =
            ITEMS.register("uncharted_dungeon_map", UnchartedMapItem::new);
    private static final RegistrySupplier<LootItemFunctionType<Prepare>> PREPARE =
            FUNCTIONS.register("prepare_map", () -> new LootItemFunctionType<>(Prepare.CODEC));

    private ExplorationMaps() {}

    public static void register() {
        ITEMS.register();
        FUNCTIONS.register();
        ChartEffectPayload.registerServer();
        InteractionEvent.RIGHT_CLICK_BLOCK.register((player, hand, pos, face) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || !stack.is(CHART.get())
                    || !player.level().getBlockState(pos).is(Blocks.CARTOGRAPHY_TABLE)) {
                return EventResult.pass();
            }
            if (player instanceof ServerPlayer serverPlayer) {
                ChartWork.atTable(serverPlayer, stack, pos);
            }
            return EventResult.interruptTrue();
        });
    }

    /** Runs last so set_components cannot overwrite the origin or the selected structure. */
    public record Prepare(ResourceLocation destination, boolean dungeon, boolean skipExisting,
                          int radius, int zoom) implements LootItemFunction {
        static final MapCodec<Prepare> CODEC = RecordCodecBuilder.<Prepare>mapCodec(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("destination").forGetter(Prepare::destination),
                Codec.BOOL.fieldOf("dungeon").forGetter(Prepare::dungeon),
                Codec.BOOL.fieldOf("skip_existing_chunks").forGetter(Prepare::skipExisting),
                Codec.intRange(0, 100).optionalFieldOf("search_radius", 50).forGetter(Prepare::radius),
                Codec.intRange(0, 4).optionalFieldOf("zoom", 2).forGetter(Prepare::zoom)
        ).apply(instance, Prepare::new)).validate(settings -> settings.dungeon && settings.skipExisting
                ? DataResult.error(() -> "Dungeon maps require skip_existing_chunks=false")
                : DataResult.success(settings));

        @Override public LootItemFunctionType<?> getType() { return PREPARE.get(); }

        @Override public Set<LootContextParam<?>> getReferencedContextParams() {
            return Set.of(LootContextParams.ORIGIN);
        }

        @Override
        public ItemStack apply(ItemStack stack, LootContext context) {
            var origin = context.getParamOrNull(LootContextParams.ORIGIN);
            if (origin == null || !stack.is(Items.MAP)) return stack;
            ServerLevel level = context.getLevel();
            BlockPos source = BlockPos.containing(origin);
            if (dungeon) {
                // These destinations can be revisited. Never reserve a structure during a loot roll.
                return UnchartedMapItem.prepare(stack, level, source, this);
            }

            // Equivalent to ServerLevel.findNearestMapStructure, keeping both halves of the result.
            if (!level.getServer().getWorldData().worldGenOptions().generateStructures()) return stack;
            var targets = level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                    .getTag(TagKey.create(Registries.STRUCTURE, destination));
            if (targets.isEmpty()) return stack;
            long start = System.nanoTime();
            var hit = level.getChunkSource().getGenerator().findNearestMapStructure(
                    level, targets.get(), source, radius, skipExisting);
            if (hit == null) return stack;
            BlockPos pos = hit.getFirst();
            ItemStack map = MapItem.create(level, pos.getX(), pos.getZ(), (byte) zoom, true, true);
            map.applyComponents(stack.getComponentsPatch());
            MapItem.renderBiomePreviewMap(level, map);
            MapItemSavedData.addTargetDecoration(map, pos, "+", MapDecorationTypes.TARGET_X);

            var saved = MapItem.getSavedData(map, level);
            if (saved != null) {
                hit.getSecond().unwrapKey().ifPresent(key ->
                        CustomData.update(DataComponents.CUSTOM_DATA, map, tag -> {
                            tag.putString(MapTooltip.STRUCTURE, key.location().toString());
                            tag.putInt(MapGimmickData.TARGET_X_KEY, saved.centerX);
                            tag.putInt(MapGimmickData.TARGET_Z_KEY, saved.centerZ);
                            tag.putBoolean(MapTooltip.PENDING, true);
                        }));
            }
            LegendaryDungeons.LOGGER.debug("[Maps] Generated {} in {} us", destination, (System.nanoTime() - start) / 1000);
            return map;
        }
    }
}
