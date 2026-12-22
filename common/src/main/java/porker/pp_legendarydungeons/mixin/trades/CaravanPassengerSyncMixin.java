package porker.pp_legendarydungeons.mixin.trades;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.datafixers.util.Pair;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.world.entity.npc.WanderingTrader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import porker.pp_legendarydungeons.features.wtraders.CaravanMount;

import java.util.HashMap;
import java.util.Map;

/** Cobblemon's custom spawn packet can finish after vanilla has discarded a passenger update. */
@Mixin(ClientPacketListener.class)
abstract class CaravanPassengerSyncMixin {
    @Shadow private ClientLevel level;
    // Vehicle ID -> (passenger ID, expiration tick). Only wait for one second of client ticks.
    @Unique private final Map<Integer, Pair<Integer, Integer>> pp$pendingTraders = new HashMap<>();
    @Unique private ClientLevel pp$pendingLevel;
    @Unique private int pp$retryTick;

    @Unique
    private void pp$checkLevel() {
        if (pp$pendingLevel != level) {
            pp$pendingTraders.clear();
            pp$pendingLevel = level;
        }
    }

    @Inject(method = "handleSetEntityPassengersPacket", at = @At("RETURN"))
    private void pp$rememberMissingRide(ClientboundSetPassengersPacket packet, CallbackInfo ci) {
        pp$checkLevel();
        int vehicleId = packet.getVehicle();
        // A later update (including dismount) always supersedes an earlier one.
        pp$pendingTraders.remove(vehicleId);
        if (packet.getPassengers().length != 1) return;
        int riderId = packet.getPassengers()[0];
        var vehicle = level.getEntity(vehicleId);
        var rider = level.getEntity(riderId);
        if (vehicle != null && rider != null) return;
        if (rider != null && !(rider instanceof WanderingTrader)) return;
        if (vehicle != null && !(vehicle instanceof PokemonEntity)) return;
        pp$pendingTraders.put(vehicleId, Pair.of(riderId, pp$retryTick + 20));
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void pp$restoreMissingRide(CallbackInfo ci) {
        pp$checkLevel();
        if (pp$pendingTraders.isEmpty()) return;
        pp$retryTick++;
        var iterator = pp$pendingTraders.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            int vehicleId = entry.getKey();
            var vehicle = level.getEntity(vehicleId);
            var rider = level.getEntity(entry.getValue().getFirst());
            if ((vehicle == null || rider == null) && pp$retryTick < entry.getValue().getSecond()) continue;
            iterator.remove();
            if (vehicle instanceof PokemonEntity mount && rider instanceof WanderingTrader trader
                    && mount.isAlive() && trader.isAlive() && !mount.isVehicle() && !trader.isPassenger()
                    && CaravanMount.of(mount) != null && trader.startRiding(mount, true)) {
                mount.positionRider(trader);
            }
        }
    }
}
