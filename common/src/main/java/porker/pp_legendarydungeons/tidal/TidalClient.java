package porker.pp_legendarydungeons.tidal;

import dev.architectury.event.events.client.ClientPlayerEvent;
import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.networking.NetworkManager;
import dev.architectury.registry.client.rendering.ColorHandlerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;
import porker.pp_legendarydungeons.setup.ModBlocks;

public final class TidalClient {
    private static final int INACTIVE_TINT = 0xFF986981;
    private static Currents.Snapshot active;
    private static long expires;

    private TidalClient() {}

    public static void registerColors() {
        // Only the inactive cube has tinted faces. Keep the active texture unchanged.
        ColorHandlerRegistry.registerBlockColors((state, level, pos, index) -> INACTIVE_TINT,
                ModBlocks.TIDAL_CRYSTAL, ModBlocks.INVERTED_TIDAL_CRYSTAL);
        ColorHandlerRegistry.registerItemColors((stack, index) -> INACTIVE_TINT,
                ModBlocks.INVERTED_TIDAL_CRYSTAL_ITEM);
    }

    public static void register() {
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, Currents.Snapshot.TYPE, Currents.Snapshot.CODEC,
                (snapshot, context) -> context.queue(() -> {
                    ClientLevel level = Minecraft.getInstance().level;
                    if (level != null && level.dimension().location().equals(snapshot.dimension())) {
                        active = snapshot.paths().isEmpty() ? null : snapshot;
                        expires = level.getGameTime() + 100;
                    }
                }));
        ClientPlayerEvent.CLIENT_PLAYER_QUIT.register(player -> active = null);
        ClientTickEvent.CLIENT_LEVEL_POST.register(TidalClient::tick);
    }

    private static void tick(ClientLevel level) {
        var player = Minecraft.getInstance().player;
        if (active == null || player == null) return;
        if (!level.dimension().location().equals(active.dimension()) || level.getGameTime() > expires) {
            active = null;
            return;
        }
        Entity target = player.getVehicle() instanceof Boat boat && boat.getControllingPassenger() == player
                ? boat : player;
        Current.Motion motion = new Current.Motion();
        boolean sound = level.random.nextInt(60) == 0;
        for (Current path : active.paths()) {
            if (path.bounds().intersects(target.getBoundingBox())) motion.include(path, target);
            var face = path.face();
            var flow = path.flow();
            int center = (int) player.position().subtract(path.source().getCenter()).dot(Vec3.atLowerCornerOf(face.getNormal()));
            for (int i = Math.max(1, center - 24); i <= Math.min(path.length(), center + 24); i++) {
                var pos = path.source().relative(face, i);
                if (!pos.closerToCenterThan(player.position(), 24) || !level.hasChunkAt(pos)) continue;
                if (sound && pos.closerToCenterThan(player.position(), 10)) {
                    level.playLocalSound(pos, path.pull() ? SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT
                            : SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundSource.BLOCKS, 0.4f, 1, false);
                    sound = false;
                }
                if (level.random.nextInt(6) != 0) continue;
                Vec3 p = pos.getCenter().offsetRandom(level.random, 0.8f);
                level.addParticle(ParticleTypes.BUBBLE, p.x, p.y, p.z,
                        flow.getStepX() * 0.9, flow.getStepY() * 0.9, flow.getStepZ() * 0.9);
                if (flow == Direction.UP && level.getBlockState(pos.above()).isAir())
                    level.addParticle(ParticleTypes.SPLASH, p.x, pos.getY() + 1, p.z, 0, 0.1, 0);
            }
        }
        if (Current.eligible(target)) motion.apply(target);
    }
}
