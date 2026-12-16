package porker.pp_legendarydungeons.tidal;

import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import dev.architectury.utils.Env;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import porker.pp_legendarydungeons.LegendaryDungeons;

import java.util.*;

public final class Currents {
    private static final Map<ServerLevel, List<Current>> ACTIVE = new HashMap<>();
    private static final Map<UUID, Snapshot> SENT = new HashMap<>();

    private Currents() {}

    record Snapshot(ResourceLocation dimension, List<Current> paths) implements CustomPacketPayload {
        static final Type<Snapshot> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(
                LegendaryDungeons.MOD_ID, "tidal_currents"));
        static final StreamCodec<RegistryFriendlyByteBuf, Snapshot> CODEC = StreamCodec.of(
                (buf, snapshot) -> {
                    buf.writeResourceLocation(snapshot.dimension);
                    buf.writeCollection(snapshot.paths, (out, path) -> {
                        out.writeBlockPos(path.source());
                        out.writeEnum(path.face());
                        out.writeBoolean(path.pull());
                        out.writeVarInt(path.length());
                    });
                }, buf -> new Snapshot(buf.readResourceLocation(), buf.readList(in ->
                        new Current(in.readBlockPos(), in.readEnum(net.minecraft.core.Direction.class),
                                in.readBoolean(), in.readVarInt()))));

        @Override public Type<Snapshot> type() { return TYPE; }
    }

    public static void register() {
        if (Platform.getEnvironment() == Env.SERVER)
            NetworkManager.registerS2CPayloadType(Snapshot.TYPE, Snapshot.CODEC);
    }

    // Only ticking block entities submit paths. Removal and unload expire them automatically.
    static void submit(ServerLevel level, Current path) {
        ACTIVE.computeIfAbsent(level, key -> new ArrayList<>()).add(path);
    }

    public static void tick(MinecraftServer server) {
        if (ACTIVE.isEmpty() && SENT.isEmpty()) return;
        ACTIVE.forEach((level, paths) -> {
            Map<Entity, Current.Motion> motions = new HashMap<>();
            for (Current path : paths) {
                for (Entity entity : level.getEntities((Entity) null, path.bounds(), Current::eligible)) {
                    motions.computeIfAbsent(entity, key -> new Current.Motion()).include(path, entity);
                }
            }
            motions.forEach((entity, motion) -> motion.apply(entity));
        });
        SENT.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        for (var player : server.getPlayerList().getPlayers()) {
            var nearby = ACTIVE.getOrDefault(player.serverLevel(), List.of()).stream()
                    .filter(path -> path.bounds().inflate(40).contains(player.position())).toList();
            var id = player.getUUID();
            if (nearby.isEmpty() && !SENT.containsKey(id)) continue;
            Snapshot snapshot = new Snapshot(player.level().dimension().location(), nearby);
            if (!snapshot.equals(SENT.get(id)) || server.getTickCount() % 40 == 0)
                NetworkManager.sendToPlayer(player, snapshot);
            if (nearby.isEmpty()) SENT.remove(id);
            else SENT.put(id, snapshot);
        }
        ACTIVE.clear();
    }

    public static void reset() {
        ACTIVE.clear();
        SENT.clear();
    }
}
