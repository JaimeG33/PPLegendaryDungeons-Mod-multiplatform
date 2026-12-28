package porker.pp_legendarydungeons.world_events;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import porker.pp_legendarydungeons.api.worldevents.CaravanApi;
import porker.pp_legendarydungeons.api.worldevents.WorldEventTypes.Location;
import porker.pp_legendarydungeons.api.worldevents.WorldEventTypes.Subscription;
import java.util.*;
import java.util.function.Consumer;

final class CaravanIntegration implements CaravanApi {
    private final Map<ResourceLocation,DestinationProvider> providers=new TreeMap<>();
    private final IntegrationListeners<Result> listeners=new IntegrationListeners<>();
    private static IntegrationStore store(ServerLevel level) { return new IntegrationStore(level,"CaravanRequests"); }

    @Override public Subscription registerProvider(ResourceLocation id,DestinationProvider provider) {
        Objects.requireNonNull(provider);
        if (providers.putIfAbsent(id,provider)!=null) throw new IllegalArgumentException("Duplicate provider "+id);
        return () -> providers.remove(id,provider);
    }

    double chance(ServerLevel level,Destination destination,double base) {
        double result=base;
        for (var provider:List.copyOf(providers.values())) {
            try {
                double value=provider.chance(level,destination,result);
                if (Double.isFinite(value) && value>=0 && value<=1) result=value;
            } catch (RuntimeException ex) {
                porker.pp_legendarydungeons.LegendaryDungeons.LOGGER.error("Caravan chance provider failed",ex);
            }
        }
        return result;
    }

    List<Destination> nearby(ServerLevel level,BlockPos pos,int radius) {
        var found=new ArrayList<Destination>();
        for (var provider:List.copyOf(providers.values())) {
            try {
                for (var destination:provider.nearby(level,pos,radius))
                    if (destination.location().dimension().equals(level.dimension())
                            && destination.location().position().distSqr(pos)<=(double)radius*radius) found.add(destination);
            } catch (RuntimeException ex) {
                porker.pp_legendarydungeons.LegendaryDungeons.LOGGER.error("Caravan destination provider failed",ex);
            }
        }
        return found;
    }

    @Override public Result inspect(ServerLevel level,Destination destination) {
        var pos=destination.location().position();
        if (!level.dimension().equals(destination.location().dimension())) return new Result(null,Status.MISSING_DESTINATION,"Wrong dimension",null);
        var config=WorldEvents.definitions.get("pp_legendarydungeons:caravan");
        if (config==null || !level.hasChunkAt(pos)) return new Result(null,Status.BLOCKED,"Destination not loaded",null);
        double chance=chance(level,destination,config.chance());
        if (!WorldEvents.near(level,pos,config.radius())) return new Result(null,Status.BLOCKED,"No nearby player",null,chance);
        var visits=EventData.get(level).root.getCompound("Visits");
        for (String key:visits.getAllKeys()) {
            var visit=visits.getCompound(key);
            if (BlockPos.of(visit.getLong("Pos")).distSqr(pos)>(double)config.spacing()*config.spacing()) continue;
            if (visit.contains("Members")) return new Result(null,Status.BLOCKED,"Active caravan nearby",null,chance);
            if (WorldEvents.day(level)<visit.getLong("Next")) return new Result(null,Status.BLOCKED,"Regional cooldown",null,chance);
        }
        return new Result(null,Status.PENDING,"Ready for placement attempt",null,chance);
    }

    private Result decode(UUID id,CompoundTag tag) {
        return new Result(id,Status.valueOf(tag.getString("Status")),tag.getString("Reason"),
                tag.contains("Arrival")?BlockPos.of(tag.getLong("Arrival")):null);
    }
    private void save(ServerLevel level,Result result) {
        store(level).update(result.id().toString(),tag->{
            tag.putString("Status",result.status().name());
            tag.putString("Reason",result.reason());
            if (result.arrival()!=null) tag.putLong("Arrival",result.arrival().asLong());
        });
    }
    @Override public Optional<Result> result(ServerLevel level,UUID id) {
        var store=store(level);
        return store.contains(id.toString())?Optional.of(decode(id,store.read(id.toString()))):Optional.empty();
    }
    @Override public Result request(ServerLevel level,Request request) {
        var old=result(level,request.id());
        if (old.isPresent()) return old.get();
        var dest=request.destination();
        if (!level.dimension().equals(dest.location().dimension())) throw new IllegalArgumentException("Wrong dimension");
        var data=EventData.get(level);
        long sequence=data.root.getLong("CaravanRequestSequence")+1;
        data.root.putLong("CaravanRequestSequence",sequence);
        data.setDirty();
        store(level).update(request.id().toString(),tag->{
            tag.putString("Destination",dest.id().toString());
            tag.putLong("Pos",dest.location().position().asLong());
            if (dest.villageStart()!=null) tag.putLong("Village",dest.villageStart().asLong());
            if (dest.villageBounds()!=null) {
                var b=dest.villageBounds();
                tag.putIntArray("Bounds",new int[]{b.minX(),b.minY(),b.minZ(),b.maxX(),b.maxY(),b.maxZ()});
            }
            if (request.profile()!=null) tag.putString("Profile",request.profile().toString());
            tag.putLong("Sequence",sequence);
            tag.putString("Status",Status.PENDING.name());
            tag.putString("Reason","Queued");
        });
        update(level);
        return result(level,request.id()).orElseThrow();
    }
    @Override public Optional<Result> cancel(ServerLevel level,UUID id) {
        var current=result(level,id);
        if (current.isEmpty() || current.get().status()==Status.SPAWNED || current.get().status()==Status.CANCELLED) return current;
        var cancelled=new Result(id,Status.CANCELLED,"Cancelled",null);
        save(level,cancelled);
        listeners.publish(cancelled);
        return Optional.of(cancelled);
    }
    @Override public Subscription onResult(Consumer<Result> listener) { return listeners.subscribe(listener); }

    void update(ServerLevel level) {
        var root=EventData.get(level).root.getCompound("IntegrationData").getCompound("CaravanRequests");
        var keys=new ArrayList<>(root.getAllKeys());
        keys.sort(Comparator.comparingLong(k->root.getCompound(k).getLong("Sequence")));
        var blocked=new HashSet<String>();
        for (String key:keys) {
            var tag=root.getCompound(key);
            var status=Status.valueOf(tag.getString("Status"));
            if (status==Status.SPAWNED || status==Status.CANCELLED) continue;
            String destination=tag.getString("Destination");
            if (!blocked.add(destination)) continue;
            UUID id=UUID.fromString(key);
            var pos=BlockPos.of(tag.getLong("Pos"));
            var config=WorldEvents.definitions.get("pp_legendarydungeons:caravan");
            String profile=tag.contains("Profile")?tag.getString("Profile"):null;
            Result next;
            if (config==null) next=new Result(id,Status.MISSING_DESTINATION,"Caravan definition unavailable",null);
            else if (profile!=null && !AddonEvents.profiles.containsKey("caravan_profiles/"+profile))
                next=new Result(id,Status.INVALID_PROFILE,"Unknown caravan profile",null);
            else if (!level.hasChunkAt(pos) || !WorldEvents.near(level,pos,config.radius()))
                next=new Result(id,Status.BLOCKED,"Waiting for nearby player and loaded terrain",null);
            else {
                var result=CaravanVisits.attempt(level,EventData.get(level),pos,config,WorldEvents.day(level),true,false,profile);
                var visit=EventData.get(level).root.getCompound("Visits").getCompound(Long.toString(pos.asLong()));
                next=result==CaravanVisits.Result.SPAWNED
                        ? new Result(id,Status.SPAWNED,result.message,BlockPos.of(visit.getLong("Arrival")))
                        : new Result(id,Status.BLOCKED,result.message,null);
            }
            var previous=decode(id,tag);
            if (!next.equals(previous)) {
                save(level,next);
                listeners.publish(next);
            }
        }
    }
    void clear() { providers.clear(); listeners.clear(); }
}
