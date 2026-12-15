package porker.pp_legendarydungeons.items.maps.charting;

import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import dev.architectury.utils.Env;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.phys.Vec3;
import porker.pp_legendarydungeons.LegendaryDungeons;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Only send a location and a label. The map item, discovery position and destination stay private. */
public record ChartEffectPayload(ResourceLocation dimension, BlockPos pos, int entityId,
                                 String stage) implements CustomPacketPayload {
    public static final Type<ChartEffectPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(LegendaryDungeons.MOD_ID, "chart_effect"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ChartEffectPayload> CODEC = StreamCodec.of(
            (buffer, value) -> {
                buffer.writeResourceLocation(value.dimension);
                buffer.writeBlockPos(value.pos);
                buffer.writeVarInt(value.entityId);
                buffer.writeUtf(value.stage, 32);
            },
            buffer -> new ChartEffectPayload(buffer.readResourceLocation(), buffer.readBlockPos(),
                    buffer.readVarInt(), buffer.readUtf(32)));

    @Override public Type<ChartEffectPayload> type() { return TYPE; }

    static void registerServer() {
        if (Platform.getEnvironment() == Env.SERVER) NetworkManager.registerS2CPayloadType(TYPE, CODEC);
    }

    public ChartEffectPayload anchor() {
        return new ChartEffectPayload(dimension, pos, entityId, "");
    }

    private static Map<ChartEffectPayload, ChartEffectPayload> visible = Map.of();
    private static final Map<UUID, Map<ChartEffectPayload, ChartEffectPayload>> SENT = new HashMap<>();

    static void sync(MinecraftServer server, List<ChartEffectPayload> effects) {
        Map<ChartEffectPayload, ChartEffectPayload> next = new HashMap<>();
        for (var effect : effects) next.putIfAbsent(effect.anchor(), effect);
        // Check for new spectators twice a second. Changes and removals are immediate.
        if (next.equals(visible) && server.getTickCount() % 10 != 0) return;
        visible = next;
        Map<ChartEffectPayload, Vec3> centers = new HashMap<>();
        for (var effect : next.values()) {
            var level = server.getLevel(ResourceKey.create(Registries.DIMENSION, effect.dimension));
            if (level == null) continue;
            if (effect.entityId < 0) centers.put(effect, effect.pos.getCenter());
            else if (level.getEntity(effect.entityId) instanceof AbstractVillager npc)
                centers.put(effect, npc.position());
        }
        SENT.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        for (ServerPlayer viewer : server.getPlayerList().getPlayers()) {
            var previous = SENT.getOrDefault(viewer.getUUID(), Map.of());
            Map<ChartEffectPayload, ChartEffectPayload> nearby = new HashMap<>();
            centers.forEach((effect, center) -> {
                if (viewer.level().dimension().location().equals(effect.dimension)
                        && viewer.position().distanceToSqr(center) <= 48 * 48) {
                    var key = effect.anchor();
                    nearby.put(key, effect);
                    if (!effect.equals(previous.get(key)) || server.getTickCount() % 40 == 0) {
                        NetworkManager.sendToPlayer(viewer, effect);
                    }
                }
            });
            for (var key : previous.keySet()) {
                if (!nearby.containsKey(key)) NetworkManager.sendToPlayer(viewer, key);
            }
            if (nearby.isEmpty()) SENT.remove(viewer.getUUID());
            else SENT.put(viewer.getUUID(), nearby);
        }
    }

    static void clear() {
        visible = Map.of();
        SENT.clear();
    }
}
