package porker.pp_legendarydungeons.items.maps.charting;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import java.util.List;

/** The stack is the save record. Trading, dropping and storing it require no owner database. */
public final class UnchartedMapItem extends Item {
    static final String REQUEST = "pp_dungeon_chart";
    static final String ACTIVE = "pp_charting";
    private static final String FAILED = "pp_chart_failed";
    private static final String CURSOR = "pp_chart_cursor";

    public UnchartedMapItem() {
        super(new Properties().stacksTo(1));
    }

    record Request(ResourceKey<Level> dimension, BlockPos origin, ResourceLocation destination,
                   String selected, int radius, byte zoom) {
        static Request read(CompoundTag data) {
            CompoundTag chart = data.getCompound(REQUEST);
            var dimension = ResourceLocation.tryParse(chart.getString("dimension"));
            var destination = ResourceLocation.tryParse(chart.getString("destination"));
            int radius = chart.getInt("radius");
            int zoom = chart.getInt("zoom");
            if (dimension == null || destination == null || !chart.contains("origin", Tag.TAG_LONG)
                    || !chart.contains("radius", Tag.TAG_INT) || !chart.contains("zoom", Tag.TAG_INT)
                    || radius < 0 || radius > 100 || zoom < 0 || zoom > 4) return null;
            return new Request(ResourceKey.create(Registries.DIMENSION, dimension),
                    BlockPos.of(chart.getLong("origin")), destination, chart.getString("selected"), radius, (byte) zoom);
        }
    }

    static ItemStack prepare(ItemStack blank, ServerLevel level, BlockPos source, ExplorationMaps.Prepare settings) {
        ItemStack chart = blank.transmuteCopy(ExplorationMaps.CHART.get(), 1);
        CustomData.update(DataComponents.CUSTOM_DATA, chart, data -> {
            CompoundTag request = new CompoundTag();
            request.putLong("origin", source.asLong());
            request.putString("dimension", level.dimension().location().toString());
            request.putString("destination", settings.destination().toString());
            // Resolve the tag only, never the location. A reload must not reroll this item.
            level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                    .getTag(TagKey.create(Registries.STRUCTURE, settings.destination()))
                    .filter(tag -> tag.size() == 1).flatMap(tag -> tag.get(0).unwrapKey())
                    .ifPresent(key -> request.putString("selected", key.location().toString()));
            request.putInt("radius", settings.radius());
            request.putInt("zoom", settings.zoom());
            data.put(REQUEST, request);
            clearProgress(data);
        });
        return chart;
    }

    public static boolean isPrepared(ItemStack stack) {
        return stack.is(ExplorationMaps.CHART.get())
                && Request.read(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()) != null;
    }

    static void activate(ServerPlayer player, ItemStack stack) {
        if (!isPrepared(stack)) {
            player.displayClientMessage(message("invalid"), true);
            return;
        }
        if (stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(ACTIVE)) {
            player.displayClientMessage(message("active"), true);
            return;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
            data.remove(FAILED);
            data.putBoolean(ACTIVE, true);
        });
        player.displayClientMessage(message("active"), true);
    }

    static Component message(String key) {
        return Component.translatable("item.pp_legendarydungeons.uncharted_dungeon_map." + key);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        CustomData data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        String status = data.contains(ACTIVE) ? "active" : data.contains(FAILED) ? "failed" : "hint";
        lines.add(message(status).copy().withStyle(ChatFormatting.YELLOW));
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!(entity instanceof ServerPlayer player)) return;
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(ACTIVE)) return;
        CompoundTag tag = data.copyTag();
        Request request = Request.read(tag);
        if (request == null) {
            fail(player, stack);
            return;
        }
        ChartingQueue.observe(request, player, stack, Math.max(0, tag.getInt(CURSOR)));
    }

    static void checkpoint(ItemStack stack, int cursor) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> data.putInt(CURSOR, cursor));
    }

    static void clearProgress(CompoundTag data) {
        data.remove(CURSOR);
        data.remove(ACTIVE);
        data.remove(FAILED);
    }

    static void fail(ServerPlayer player, ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
            clearProgress(data);
            data.putBoolean(FAILED, true);
        });
        player.displayClientMessage(message("failed"), true);
    }
}
