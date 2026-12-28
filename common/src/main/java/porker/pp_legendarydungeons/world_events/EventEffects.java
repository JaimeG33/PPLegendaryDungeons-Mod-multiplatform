package porker.pp_legendarydungeons.world_events;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.ParticleArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import porker.pp_legendarydungeons.LegendaryDungeons;

import java.util.Set;

final class EventEffects {
    static void validate(WorldEvents.Action a) {
        if (a.id()==null || a.id().isBlank() || a.target()!=null &&
                !Set.of("event","triggering_player","nearby_players").contains(a.target()))
            throw new IllegalArgumentException("Invalid event effect or target");
        if ("sound".equals(a.type())) ResourceLocation.parse(a.id());
        range(a.radius(),1,192);
        range(a.count(),1,512);
        range(a.speed(),0,10);
        range(a.spread(),0,32);
        range(a.volume(),0,16);
        range(a.pitch(),0.5,2);
        range(a.x(),-192,192);
        range(a.y(),-192,192);
        range(a.z(),-192,192);
    }

    private static void range(Number n,double low,double high) {
        if (n!=null && !(n.doubleValue()>=low && n.doubleValue()<=high))
            throw new IllegalArgumentException("Invalid event effect parameter "+n);
    }

    static void play(ServerLevel level,BlockPos center,ServerPlayer user,int radius,WorldEvents.Action a) {
        ParticleOptions particle=null;
        if ("particle".equals(a.type())) {
            try {
                particle=ParticleArgument.readParticle(new StringReader(a.id()),level.registryAccess());
            } catch (CommandSyntaxException ex) {
                LegendaryDungeons.LOGGER.warn("Skipping invalid event particle {}",a.id(),ex);
                return;
            }
        }
        if ("nearby_players".equals(a.target())) {
            int distance=a.radius()==null ? radius : a.radius();
            for (var player:level.players()) {
                if (player.isAlive() && !player.isSpectator() &&
                        center.distToCenterSqr(player.position())<=distance*distance)
                    emit(level,player.position(),a,particle);
            }
        } else if ("triggering_player".equals(a.target())) {
            if (user!=null) emit(level,user.position(),a,particle);
        } else emit(level,center.getCenter(),a,particle);
    }

    private static void emit(ServerLevel level,Vec3 origin,WorldEvents.Action a,ParticleOptions particle) {
        var p=origin.add(a.x(),a.y(),a.z());
        if (particle!=null) {
            double spread=a.spread()==null ? 0.35 : a.spread();
            level.sendParticles(particle,p.x,p.y,p.z,a.count()==null ? 12 : a.count(),
                    spread,spread,spread,a.speed()==null ? 0.02 : a.speed());
        } else {
            level.playSound(null,p.x,p.y,p.z,SoundEvent.createVariableRangeEvent(ResourceLocation.parse(a.id())),
                    SoundSource.BLOCKS,a.volume()==null ? 1f : a.volume(),a.pitch()==null ? 1f : a.pitch());
        }
    }
}
