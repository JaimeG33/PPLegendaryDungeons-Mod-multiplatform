package porker.pp_legendarydungeons.world_events;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import porker.pp_legendarydungeons.api.worldevents.StructureApi;
import java.util.*;

/** Permanent placements never call the legacy pirate restoration path. */
final class PermanentShips implements StructureApi {
    private IntegrationStore store(ServerLevel level) { return new IntegrationStore(level,"PermanentShips"); }

    @Override public Optional<Placement> find(ServerLevel level, ResourceLocation key) {
        var tag=store(level).read(key.toString());
        if (!tag.getBoolean("Placed")) return Optional.empty();
        int[] b=tag.getIntArray("Bounds");
        var anchors=new ArrayList<BlockPos>();
        for (long pos:tag.getLongArray("Deck")) anchors.add(BlockPos.of(pos));
        return Optional.of(new Placement(key,BlockPos.of(tag.getLong("Origin")),
                Rotation.valueOf(tag.getString("Rotation")),new BoundingBox(b[0],b[1],b[2],b[3],b[4],b[5]),anchors));
    }

    @Override public Result placeOnce(ServerLevel level,Request request) {
        var existing=find(level,request.key());
        if (existing.isPresent()) return new Result(existing,"Already placed");
        var store=store(level);
        if (store.contains(request.key().toString()))
            return new Result(Optional.empty(),"Placement interrupted; inspect the site before recovery");
        if (request.minRange()<0 || request.maxRange()<request.minRange() || request.maxRange()>256)
            throw new IllegalArgumentException("Invalid ocean search range");
        var template=level.getStructureManager().get(request.template());
        if (template.isEmpty()) return new Result(Optional.empty(),"Template unavailable");
        var snapshot=RuntimeTemplate.sanitize(level,template.get());
        var base=request.origin();
        // Deterministic candidates give retries the same search order without loading chunks.
        for (int radius=request.minRange();radius<=request.maxRange();radius+=4) {
            int samples=Math.max(8,(int)Math.ceil(radius*Math.PI/2));
            for (int i=0;i<samples;i++) {
                double angle=2*Math.PI*i/samples;
                var min=new BlockPos(base.getX()+(int)Math.round(radius*Math.cos(angle)),
                        level.getSeaLevel()-3+request.waterlineOffset(),
                        base.getZ()+(int)Math.round(radius*Math.sin(angle)));
                var placement=RuntimeTemplate.resolve(level,snapshot,min,request.rotation(),Mirror.NONE);
                var b=placement.bounds();
                if (request.sourceBounds()!=null && b.intersects(request.sourceBounds())) continue;
                if (!clear(level,b,min.getY()+2) || overlaps(level,b)) continue;
                var bounds=new int[]{b.minX(),b.minY(),b.minZ(),b.maxX(),b.maxY(),b.maxZ()};
                // Record intent before changing blocks. An interrupted placement is never retried automatically.
                store.update(request.key().toString(),t->{
                    t.putLong("Origin",placement.origin().asLong());
                    t.putString("Rotation",request.rotation().name());
                    t.putString("Template",request.template().toString());
                    t.putIntArray("Bounds",bounds);
                });
                placement.apply(level);
                var anchors=deck(level,b);
                store.update(request.key().toString(),t->{
                    t.putLongArray("Deck",anchors.stream().mapToLong(BlockPos::asLong).toArray());
                    t.putBoolean("Placed",true);
                });
                return new Result(find(level,request.key()),anchors.isEmpty()?"Placed; no safe deck":"Placed");
            }
        }
        var pending=new IntegrationStore(level,"PendingShips");
        pending.update(request.key().toString(),t->{
            t.putString("Template",request.template().toString());
            t.putLong("Origin",request.origin().asLong());
            t.putString("Rotation",request.rotation().name());
            t.putInt("Min",request.minRange()); t.putInt("Max",request.maxRange());
            t.putInt("Offset",request.waterlineOffset());
            var b=request.sourceBounds();
            if (b!=null) t.putIntArray("Source",new int[]{b.minX(),b.minY(),b.minZ(),b.maxX(),b.maxY(),b.maxZ()});
        });
        return new Result(Optional.empty(),"No loaded clear ocean footprint; queued for retry");
    }

    void update(ServerLevel level) {
        var root=EventData.get(level).root.getCompound("IntegrationData").getCompound("PendingShips");
        for (String key:List.copyOf(root.getAllKeys())) {
            var t=root.getCompound(key);
            int[] b=t.getIntArray("Source");
            var source=b.length==6?new BoundingBox(b[0],b[1],b[2],b[3],b[4],b[5]):null;
            var request=new Request(ResourceLocation.parse(key),ResourceLocation.parse(t.getString("Template")),
                    BlockPos.of(t.getLong("Origin")),source,t.getInt("Min"),t.getInt("Max"),
                    Rotation.valueOf(t.getString("Rotation")),t.getInt("Offset"));
            try {
                var result=placeOnce(level,request);
                if (result.placement().isPresent() || store(level).contains(key))
                    new IntegrationStore(level,"PendingShips").remove(key);
            } catch (RuntimeException ex) {
                porker.pp_legendarydungeons.LegendaryDungeons.LOGGER.error("Deferred ship placement failed: "+key,ex);
            }
        }
    }

    private boolean clear(ServerLevel level,BoundingBox b,int waterline) {
        var min=new BlockPos(b.minX(),b.minY()-3,b.minZ());
        var max=new BlockPos(b.maxX(),b.maxY()+1,b.maxZ());
        if (!level.hasChunksAt(min.offset(-1,0,-1),max.offset(1,0,1))
                || level.isOutsideBuildHeight(min) || level.isOutsideBuildHeight(max)
                || !level.getWorldBorder().isWithinBounds(min) || !level.getWorldBorder().isWithinBounds(max)
                || !level.players().stream().noneMatch(p->p.getBoundingBox().intersects(AABB.of(b)))) return false;
        for (var pos:BlockPos.betweenClosed(min,max)) {
            var state=level.getBlockState(pos);
            if (state.hasBlockEntity()) return false;
            if (pos.getY()<=waterline ? !state.is(Blocks.WATER) : !state.isAir()) return false;
        }
        return true;
    }

    private boolean overlaps(ServerLevel level,BoundingBox bounds) {
        var root=EventData.get(level).root.getCompound("IntegrationData").getCompound("PermanentShips");
        for (String key:root.getAllKeys()) {
            int[] b=root.getCompound(key).getIntArray("Bounds");
            if (b.length==6 && bounds.intersects(new BoundingBox(b[0],b[1],b[2],b[3],b[4],b[5]))) return true;
        }
        return false;
    }

    private List<BlockPos> deck(ServerLevel level,BoundingBox bounds) {
        var result=new ArrayList<BlockPos>();
        for (var pos:BlockPos.betweenClosed(bounds.minX(),bounds.minY()+1,bounds.minZ(),
                bounds.maxX(),bounds.maxY()-1,bounds.maxZ())) {
            if (safeDeck(level,pos)) result.add(pos.immutable());
        }
        return result;
    }

    static boolean safeDeck(ServerLevel level,BlockPos pos) {
        return level.hasChunkAt(pos) && level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()
                && level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),net.minecraft.core.Direction.UP);
    }
}
