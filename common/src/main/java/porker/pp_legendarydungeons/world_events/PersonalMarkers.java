package porker.pp_legendarydungeons.world_events;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Interaction;
import net.minecraft.resources.ResourceLocation;
import porker.pp_legendarydungeons.api.worldevents.MoveMarkerApi;
import porker.pp_legendarydungeons.api.worldevents.WorldEventTypes.Location;
import porker.pp_legendarydungeons.api.worldevents.WorldEventTypes.Subscription;
import java.util.*;
import java.util.function.Consumer;

final class PersonalMarkers implements MoveMarkerApi {
    private final IntegrationListeners<Activation> listeners = new IntegrationListeners<>();
    private static IntegrationStore store(ServerLevel level) { return new IntegrationStore(level,"PersonalMarkers"); }

    static boolean removed(ServerLevel level, UUID id) {
        return store(level).read(id.toString()).getBoolean("Removed");
    }

    @Override public Marker create(ServerLevel level, Marker marker) {
        if (!level.dimension().equals(marker.location().dimension())) throw new IllegalArgumentException("Wrong dimension");
        var spec=AddonEvents.events.get(marker.event().toString());
        if (spec==null || !"move".equals(spec.trigger().type()) || "world".equals(spec.scope()))
            throw new IllegalArgumentException("Personal markers require a dimension-local move event");
        Objects.requireNonNull(marker.owner());
        var store=store(level);
        if (store.contains(marker.instance().toString())) {
            var existing=find(level,marker.instance()).orElseThrow(() -> new IllegalStateException("Marker retired"));
            if (!existing.equals(marker)) throw new IllegalArgumentException("Instance already used");
            return existing;
        }
        var pos=marker.location().position();
        if (!level.hasChunkAt(pos) || level.getEntity(marker.instance())!=null)
            throw new IllegalStateException("Marker location unavailable");
        Interaction entity=EntityType.INTERACTION.create(level);
        if (entity==null) throw new IllegalStateException("Cannot create marker");
        entity.setUUID(marker.instance());
        entity.setPos(pos.getX()+0.5,pos.getY(),pos.getZ()+0.5);
        entity.addTag("eld_event="+marker.event());
        entity.addTag("eld_owner="+marker.owner());
        if (!level.addFreshEntity(entity)) throw new IllegalStateException("Marker spawn rejected");
        store.update(marker.instance().toString(),tag->{
            tag.putUUID("Owner",marker.owner());
            tag.putString("Event",marker.event().toString());
            tag.putLong("Pos",pos.asLong());
        });
        return marker;
    }

    @Override public Optional<Marker> find(ServerLevel level, UUID instance) {
        var tag=store(level).read(instance.toString());
        if (!tag.hasUUID("Owner") || tag.getBoolean("Removed")) return Optional.empty();
        return Optional.of(new Marker(instance,tag.getUUID("Owner"),ResourceLocation.parse(tag.getString("Event")),
                new Location(level.dimension(),net.minecraft.core.BlockPos.of(tag.getLong("Pos")))));
    }

    @Override public boolean remove(ServerLevel level, UUID instance) {
        if (find(level,instance).isEmpty()) return false;
        store(level).update(instance.toString(),tag->tag.putBoolean("Removed",true));
        if (level.getEntity(instance) instanceof Interaction entity) entity.discard();
        return true;
    }

    static void activated(EventSite site, net.minecraft.server.level.ServerPlayer player,
                   com.cobblemon.mod.common.entity.pokemon.PokemonEntity pokemon,String move) {
        if (!(site instanceof EventSite.Marker marker) || marker.owner()==null || pokemon==null) return;
        WorldEvents.personalMarkers.listeners.publish(new Activation(marker.entity().getUUID(),player.getUUID(),
                pokemon.getPokemon().getUuid(),move,new Location(player.serverLevel().dimension(),marker.getBlockPos())));
    }

    @Override public Subscription onActivation(Consumer<Activation> listener) { return listeners.subscribe(listener); }
    void clear() { listeners.clear(); }
}
