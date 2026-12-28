package porker.pp_legendarydungeons.world_events;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import java.util.*;

/** Server thread only. Rebuild at most once on demand after registration changes. */
final class NearbySites {
    private static final Map<ServerLevel,NearbySites> levels=new IdentityHashMap<>();
    private final AreaIndex<EventSite> all,fast,wheel;

    private NearbySites(ServerLevel level) {
        var sites=WorldEvents.loaded.stream().filter(site->site.getLevel()==level && !site.isRemoved()
                && AddonEvents.events.containsKey(site.id())).toList();
        all=index(sites);
        fast=index(sites.stream().filter(site->{
            var spec=AddonEvents.events.get(site.id());
            return "interval".equals(spec.trigger().type()) || spec.after_completion()!=null &&
                    spec.after_completion().stream().anyMatch(f->"ticks".equals(f.schedule().unit()));
        }).toList());
        wheel=index(sites.stream().filter(site->EventWheel.enabled(AddonEvents.events.get(site.id()).trigger())).toList());
    }

    private static AreaIndex<EventSite> index(List<EventSite> sites) {
        return new AreaIndex<>(sites,EventSite::getBlockPos,
                site->AddonEvents.events.get(site.id()).trigger().radius());
    }

    static void changed(ServerLevel level) { levels.remove(level); }
    static void clear() { levels.clear(); }

    static AreaIndex<EventSite> wheel(ServerLevel level) {
        return levels.computeIfAbsent(level,NearbySites::new).wheel;
    }

    static void tick(ServerLevel level,boolean dawn,boolean full) {
        if (level.players().isEmpty()) return;
        var sites=levels.computeIfAbsent(level,NearbySites::new);
        var index=full ? sites.all : sites.fast;
        // Functions can teleport players or remove controllers while evaluating.
        for (ServerPlayer player:List.copyOf(level.players())) {
            if (!player.isAlive() || player.isSpectator()) continue;
            for (var site:index.at(player.blockPosition())) {
                if (player.level()!=level || player.isRemoved()) break;
                if (site.isRemoved()) continue;
                var spec=AddonEvents.events.get(site.id());
                if (spec==null) continue;
                int radius=spec.trigger().radius();
                if (site instanceof EventSite.Marker marker && marker.owner()!=null && marker.permits(player)
                        && site.getBlockPos().distToCenterSqr(player.position())<=radius*radius && full) {
                    var pos=site.getBlockPos();
                    level.sendParticles(player,net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,true,
                            pos.getX()+0.5,pos.getY()+0.6,pos.getZ()+0.5,2,0.2,0.15,0.2,0);
                }
                if (site.getBlockPos().distToCenterSqr(player.position())<=radius*radius)
                    AddonEvents.evaluate(site,spec,null,dawn,false,null,player);
            }
        }
    }
}
