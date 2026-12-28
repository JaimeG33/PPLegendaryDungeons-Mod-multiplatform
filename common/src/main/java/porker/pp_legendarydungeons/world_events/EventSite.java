package porker.pp_legendarydungeons.world_events;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.level.Level;

/** Progress belongs to the definition and block coordinate, regardless of carrier. */
public interface EventSite {
    String id();
    Level getLevel();
    BlockPos getBlockPos();
    boolean isRemoved();

    static EventSite find(ServerLevel level,BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof EventBlock.Anchor anchor) return anchor;
        for (var site:WorldEvents.loaded)
            if (site.getLevel()==level && !site.isRemoved() && site.getBlockPos().equals(pos)) return site;
        return null;
    }

    record Marker(Interaction entity,BlockPos getBlockPos,String id) implements EventSite {
        public Level getLevel() { return entity.level(); }
        public boolean isRemoved() {
            return entity.isRemoved() || !entity.blockPosition().equals(getBlockPos)
                    || !entity.getTags().contains("eld_event="+id);
        }
    }

    static Marker track(Interaction entity,Marker previous) {
        if (previous!=null && !previous.isRemoved()) return previous;
        if (previous!=null) { WorldEvents.loaded.remove(previous); NearbySites.changed((ServerLevel)entity.level()); }
        if (entity.isRemoved()) return null;
        for (String tag:entity.getTags()) {
            if (!tag.startsWith("eld_event=") || tag.length()==10) continue;
            var marker=new Marker(entity,entity.blockPosition().immutable(),tag.substring(10));
            WorldEvents.loaded.add(marker);
            NearbySites.changed((ServerLevel)entity.level());
            return marker;
        }
        return null;
    }

    static void interact(Marker marker,ServerPlayer player) {
        if (marker==null || marker.isRemoved() || marker.getLevel()!=player.level()) return;
        var spec=AddonEvents.events.get(marker.id());
        if (spec!=null) AddonEvents.evaluate(marker,spec,player,false,false);
    }
}
