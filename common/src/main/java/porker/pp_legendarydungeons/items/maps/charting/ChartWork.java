package porker.pp_legendarydungeons.items.maps.charting;

import dev.architectury.event.EventResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static porker.pp_legendarydungeons.items.maps.charting.UnchartedMapItem.message;

/** One commission per carried map, independent of the shared destination search. */
public final class ChartWork {
    static final String WORK = "pp_chart_work";
    static final String WAITING = "pp_chart_waiting";
    private static final int MINIMUM_TICKS = 60;
    private static final int WALK_TIMEOUT = 600;
    private static final Map<UUID, ChartWork> LIVE = new HashMap<>();
    private static final Map<UUID, UUID> RESERVED = new HashMap<>();

    enum Method {
        TABLE(5), TRADER(10), CARTOGRAPHER(15), LEGACY(5);

        final int levels;
        Method(int levels) { this.levels = levels; }
    }

    private final UUID id;
    private final Method method;
    private final ResourceKey<Level> dimension;
    private final BlockPos table;
    private final UUID expert;
    private final ChartStation station = new ChartStation();
    private boolean detached;
    private int lastSeen = -1;
    private int age;
    private int working;
    private int retryAt;
    private int failures;
    private boolean finished;
    private ChartEffectPayload effect;

    private ChartWork(CompoundTag work) {
        id = work.getUUID("id");
        method = Method.valueOf(work.getString("method"));
        var dimensionId = ResourceLocation.tryParse(work.getString("dimension"));
        if (dimensionId == null) throw new IllegalArgumentException("Invalid charting dimension");
        dimension = ResourceKey.create(Registries.DIMENSION, dimensionId);
        expert = work.hasUUID("expert") ? work.getUUID("expert") : null;
        table = BlockPos.of(work.getLong("table"));
        failures = work.getInt("failures");
    }

    public static EventResult interact(Player player, Entity entity, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !(entity instanceof AbstractVillager expert)
                || !ChartStation.accepts(expert)) return EventResult.pass();
        ItemStack stack = player.getItemInHand(hand);
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        boolean improve = stack.is(Items.FILLED_MAP) && data.contains(MapTooltip.HIDDEN);
        if (!improve && !stack.is(ExplorationMaps.CHART.get())) return EventResult.pass();
        if (player instanceof ServerPlayer serverPlayer && serverPlayer.canInteractWithEntity(entity, 1.0)) {
            if (data.contains(UnchartedMapItem.ACTIVE)) {
                player.displayClientMessage(message(data.contains(WAITING) ? "waiting" : "active"), true);
            } else if (!ChartStation.available(expert) || RESERVED.containsKey(expert.getUUID())) {
                player.displayClientMessage(message("busy"), true);
            } else if (expert instanceof Villager villager) {
                BlockPos pos = ChartStation.claimedTable(serverPlayer.serverLevel(), villager);
                if (pos == null) player.displayClientMessage(message("no_table"), true);
                else begin(serverPlayer, stack, Method.CARTOGRAPHER, pos, expert);
            } else {
                begin(serverPlayer, stack, Method.TRADER, expert.blockPosition(), expert);
            }
        }
        return EventResult.interruptTrue();
    }

    static void atTable(ServerPlayer player, ItemStack stack, BlockPos pos) {
        begin(player, stack, Method.TABLE, pos, null);
    }

    private static void begin(ServerPlayer player, ItemStack stack, Method method,
                              BlockPos pos, AbstractVillager expert) {
        if (stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(UnchartedMapItem.ACTIVE)) {
            player.displayClientMessage(message("active"), true);
            return;
        }
        boolean improve = stack.is(Items.FILLED_MAP);
        if (improve ? !stack.has(DataComponents.MAP_ID) : !UnchartedMapItem.isPrepared(stack)) {
            player.displayClientMessage(message("invalid"), true);
            return;
        }
        CompoundTag work = newWork(player, method, pos);
        if (expert != null) {
            work.putUUID("expert", expert.getUUID());
            RESERVED.put(expert.getUUID(), work.getUUID("id"));
        }
        boolean waiting = method == Method.CARTOGRAPHER;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
            UnchartedMapItem.clearProgress(data);
            data.put(WORK, work);
            data.putBoolean(UnchartedMapItem.ACTIVE, true);
            if (waiting) data.putBoolean(WAITING, true);
        });
        player.displayClientMessage(message(waiting ? "waiting" : improve ? "refining" : "active"), true);
    }

    private static CompoundTag newWork(ServerPlayer player, Method method, BlockPos pos) {
        CompoundTag work = new CompoundTag();
        work.putUUID("id", UUID.randomUUID());
        work.putString("method", method.name());
        work.putString("dimension", player.level().dimension().location().toString());
        work.putLong("table", pos.asLong());
        return work;
    }

    public static void observe(ServerPlayer player, ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(UnchartedMapItem.ACTIVE) || !player.isAlive()) return;
        CompoundTag tag = data.copyTag();
        if (!tag.contains(WORK) && stack.is(ExplorationMaps.CHART.get())) {
            // A chart already underway before the upgrade keeps its promised coordinates.
            tag.put(WORK, newWork(player, Method.LEGACY, player.blockPosition()));
            CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.put(WORK, tag.getCompound(WORK)));
        }
        CompoundTag work = tag.getCompound(WORK);
        if (!work.hasUUID("id")) {
            UnchartedMapItem.fail(player, stack, "invalid");
            return;
        }
        ChartWork session;
        try {
            session = LIVE.computeIfAbsent(work.getUUID("id"), ignored -> new ChartWork(work));
        } catch (IllegalArgumentException ex) {
            UnchartedMapItem.fail(player, stack, "invalid");
            return;
        }
        int now = player.serverLevel().getServer().getTickCount();
        if (session.lastSeen == now || session.finished) return;
        session.lastSeen = now;
        session.advance(player, stack, tag, now);
    }

    private void advance(ServerPlayer player, ItemStack stack, CompoundTag data, int now) {
        MinecraftServer server = player.serverLevel().getServer();
        ServerLevel level = server.getLevel(dimension);
        boolean improve = stack.is(Items.FILLED_MAP);
        boolean waiting = data.contains(WAITING);
        AbstractVillager npc = null;
        boolean atStation = false;
        effect = null;
        if (!detached && expert != null && level != null && level.getEntity(expert) instanceof AbstractVillager actor
                && ChartStation.accepts(actor) && ChartStation.available(actor)
                && id.equals(RESERVED.computeIfAbsent(expert, ignored -> id))) {
            if (method == Method.CARTOGRAPHER && actor instanceof Villager villager) {
                if (table.equals(ChartStation.claimedTable(level, villager))) {
                    npc = actor;
                    atStation = station.work(villager, table, age);
                }
            } else if (method == Method.TRADER && !(actor instanceof Villager)) {
                npc = actor;
                atStation = true;
            }
        }
        if (waiting && (npc == null || age >= WALK_TIMEOUT)) {
            fail(player, stack, npc == null ? "interrupted" : "unreachable");
            return;
        }
        if (expert != null && npc == null && !detached) release(server);
        if (waiting && atStation) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.remove(WAITING));
            player.displayClientMessage(message(improve ? "refining" : "active"), true);
            waiting = false;
        }
        age++;
        if (!waiting) working++;
        if (npc != null || method == Method.TABLE && level != null && ChartStation.table(level, table)) {
            String status = waiting ? "waiting" : improve ? "refining" : working <= 30 ? "deciphering" : "searching";
            effect = new ChartEffectPayload(dimension.location(), table, npc == null ? -1 : npc.getId(), status);
            if (!waiting && (working == 1 || !improve && working % 60 == 1) && (npc == null || atStation)) {
                if (npc instanceof Villager villager) villager.playWorkSound();
                else level.playSound(null, npc == null ? table : npc.blockPosition(),
                        SoundEvents.VILLAGER_WORK_CARTOGRAPHER, SoundSource.BLOCKS, 0.65F, 1.0F);
            }
        }
        if (waiting) return;
        if (working % 48 == 24) {
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN,
                    SoundSource.PLAYERS, 0.65F, 1.0F);
        }
        if (improve) {
            if (ready()) {
                if (method != Method.TABLE && MapTooltip.reveal(stack, data)) {
                    complete(player, data.getInt(MapTooltip.HIDDEN));
                } else fail(player, stack, "invalid");
            }
            return;
        }
        if (now < retryAt) return;
        var request = UnchartedMapItem.Request.read(data);
        if (request == null) {
            fail(player, stack, "invalid");
            return;
        }
        ChartingQueue.observe(request, player, stack, Math.max(0, data.getInt(UnchartedMapItem.CURSOR)), this);
    }

    boolean ready() { return working >= MINIMUM_TICKS; }
    boolean hidden() { return method == Method.TABLE; }

    void retry(ServerPlayer player, ItemStack stack, int cursor) {
        if (++failures >= 3) {
            fail(player, stack, "failed");
            return;
        }
        retryAt = lastSeen + failures * 20;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.getCompound(WORK).putInt("failures", failures);
            tag.putInt(UnchartedMapItem.CURSOR, cursor);
        });
        player.displayClientMessage(Component.translatable(
                UnchartedMapItem.translationKey("retry"), failures + 1), true);
    }

    void fail(ServerPlayer player, ItemStack stack, String reason) {
        finished = true;
        release(player.serverLevel().getServer());
        UnchartedMapItem.fail(player, stack, reason);
    }

    void complete(ServerPlayer player, Integer originalId) {
        finished = true;
        var server = player.serverLevel().getServer();
        var level = server.getLevel(dimension);
        if (!detached && level != null && expert != null && level.getEntity(expert) instanceof AbstractVillager actor) {
            level.playSound(null, actor.blockPosition(), actor instanceof Villager
                    ? SoundEvents.VILLAGER_YES : SoundEvents.WANDERING_TRADER_YES, SoundSource.NEUTRAL, 0.7F, 1.0F);
        }
        release(server);
        int xp = ChartRewards.award(player, method.levels, originalId);
        player.getInventory().setChanged();
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT,
                SoundSource.PLAYERS, 0.8F, 1.0F);
        player.displayClientMessage(xp == 0 ? message("complete") :
                Component.translatable(UnchartedMapItem.translationKey("reward"), xp), true);
    }

    private void release(MinecraftServer server) {
        if (expert == null || detached) return;
        detached = true;
        RESERVED.remove(expert, id);
        var level = server.getLevel(dimension);
        if (level != null && level.getEntity(expert) instanceof Villager villager) station.release(villager);
    }

    static void endTick(MinecraftServer server) {
        if (LIVE.isEmpty() && RESERVED.isEmpty()) return;
        LIVE.values().removeIf(work -> {
            if (!work.finished && work.lastSeen == server.getTickCount()) return false;
            work.release(server);
            return true;
        });
        RESERVED.values().removeIf(id -> !LIVE.containsKey(id));
        ChartEffectPayload.sync(server, LIVE.values().stream()
                .map(work -> work.effect).filter(Objects::nonNull).toList());
    }

    static void clear() {
        LIVE.clear();
        RESERVED.clear();
        ChartEffectPayload.clear();
    }
}
