package porker.pp_legendarydungeons.world_events;

import net.minecraft.core.BlockPos;
import java.util.*;
import java.util.function.*;

/** Immutable after construction. Input order determines priority, including global entries. */
final class AreaIndex<T> {
    private final Map<Long,List<T>> cells=new HashMap<>();
    private final List<T> global=new ArrayList<>();

    AreaIndex(List<T> ordered,Function<T,BlockPos> center,ToIntFunction<T> radius) {
        for (T item:ordered) {
            int r=radius.applyAsInt(item);
            // Bound memory for dimension-wide or very large areas.
            if (r<0 || r>512) {
                global.add(item);
                continue;
            }
            var pos=center.apply(item);
            for (int x=(pos.getX()-r)>>6;x<=((pos.getX()+r)>>6);x++)
                for (int z=(pos.getZ()-r)>>6;z<=((pos.getZ()+r)>>6);z++)
                    cells.computeIfAbsent(key(x,z),ignored->new ArrayList<>()).add(item);
        }
        if (!global.isEmpty() && !cells.isEmpty()) {
            var rank=new IdentityHashMap<T,Integer>();
            for (int i=0;i<ordered.size();i++) rank.put(ordered.get(i),i);
            for (var list:cells.values()) {
                list.addAll(global);
                list.sort(Comparator.comparingInt(rank::get));
            }
        }
    }

    private static long key(int x,int z) { return ((long)x<<32) | (z & 0xffffffffL); }

    List<T> at(BlockPos pos) {
        return cells.getOrDefault(key(pos.getX()>>6,pos.getZ()>>6),global);
    }
}
