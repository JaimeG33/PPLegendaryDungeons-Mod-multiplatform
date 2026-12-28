package porker.pp_legendarydungeons.world_events;

import com.cobblemon.mod.common.api.fishing.SpawnBait;
import com.cobblemon.mod.common.api.spawning.detail.*;
import com.cobblemon.mod.common.api.spawning.influence.*;
import com.cobblemon.mod.common.api.spawning.influence.detector.SpawningInfluenceDetector;
import com.cobblemon.mod.common.api.spawning.position.SpawnablePosition;
import com.cobblemon.mod.common.api.spawning.spawner.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;

final class EventInfluences implements SpawningInfluenceDetector {
    record Area(String type,int radius,String biome,int height,String structure) {}
    record Rule(String species,String bucket,float weight,boolean insert,int minLevel,int maxLevel) {}
    record Group(List<Rule> entries) {}
    record Effect(String type,String subcategory,double chance,double value) {}
    record Profile(Area area,AddonEvents.Schedule duration,int priority,String species_group,List<Effect> effects) {}
    record Active(BlockPos center,Profile profile,long end,Map<String,Rule> rules,SpawnBaitInfluence bait) {
        boolean matches(SpawnablePosition p) {
            var a=profile.area;
            if ("radius".equals(a.type) && center.distSqr(p.getPosition())>(double)a.radius*a.radius) return false;
            if ("box".equals(a.type) && (Math.abs(center.getX()-p.getPosition().getX())>a.radius
                    || Math.abs(center.getZ()-p.getPosition().getZ())>a.radius
                    || Math.abs(center.getY()-p.getPosition().getY())>a.height)) return false;
            if (a.biome!=null && !(a.biome.startsWith("#") ?
                    p.getBiomeHolder().is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BIOME,
                            ResourceLocation.parse(a.biome.substring(1)))) : p.getBiomeName().toString().equals(a.biome))) return false;
            if (a.structure!=null) {
                var chunk=p.getWorld().getChunkSource().getChunkNow(p.getPosition().getX()>>4,p.getPosition().getZ()>>4);
                if (chunk==null) return false;
                var structure=p.getWorld().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                        .get(ResourceLocation.parse(a.structure));
                if (structure==null) return false;
                boolean inside=false;
                for (long key:chunk.getReferencesForStructure(structure)) {
                    var startChunk=p.getWorld().getChunkSource().getChunkNow(net.minecraft.world.level.ChunkPos.getX(key),
                            net.minecraft.world.level.ChunkPos.getZ(key));
                    if (startChunk==null) continue;
                    var start=startChunk.getStartForStructure(structure);
                    if (start!=null && start.isValid() && start.getBoundingBox().isInside(p.getPosition())) { inside=true; break; }
                }
                if (!inside) return false;
            }
            return true;
        }
    }
    record Snapshot(List<Active> effects, AreaIndex<Active> index) {}
    static final Map<ServerLevel,Snapshot> cache=new java.util.concurrent.ConcurrentHashMap<>();
    static List<Active> active(ServerLevel level) {
        var snapshot=cache.get(level);
        return snapshot==null ? List.of() : snapshot.effects;
    }
    record Trace(java.util.UUID viewer,BlockPos pos,long until,Set<String> samples) {}
    static final Map<ServerLevel,Trace> traces=new IdentityHashMap<>();
    static final List<String> order=List.of("common","uncommon","rare","ultra-rare");

    static CompoundTag store(ServerLevel level) {
        var root=EventData.get(level).root;
        if (!root.contains("Influences")) root.put("Influences",new CompoundTag());
        return root.getCompound("Influences");
    }

    static Active compile(String id,BlockPos pos) {
        var profile=Objects.requireNonNull(AddonEvents.JSON.fromJson(AddonEvents.profiles.get("spawn_influences/"+id),Profile.class));
        if (profile.area==null || profile.duration==null || !Set.of("radius","dimension","box").contains(profile.area.type))
            throw new IllegalArgumentException("Invalid influence area or duration");
        var area=profile.area;
        if (area.radius<0 || area.height<0) throw new IllegalArgumentException("Negative influence size");
        if (area.biome!=null) ResourceLocation.parse(area.biome.startsWith("#")?area.biome.substring(1):area.biome);
        if (area.structure!=null) ResourceLocation.parse(area.structure);
        var rules=new LinkedHashMap<String,Rule>();
        if (profile.species_group!=null) {
            var group=AddonEvents.JSON.fromJson(AddonEvents.profiles.get("species_groups/"+profile.species_group),Group.class);
            for (var rule:group.entries) {
                if (!order.contains(rule.bucket) || rule.weight<0 || rule.insert && (rule.minLevel<1 || rule.maxLevel<rule.minLevel)) throw new IllegalArgumentException(rule.species);
                rules.put(path(rule.species),rule);
            }
        }
        var effects=new ArrayList<SpawnBait.Effect>();
        if (profile.effects!=null) for (var effect:profile.effects) effects.add(new SpawnBait.Effect(
                ResourceLocation.parse(effect.type),effect.subcategory==null ? (ResourceLocation)null :
                ResourceLocation.parse(effect.subcategory),effect.chance,effect.value));
        return new Active(pos,profile,0,rules,new SpawnBaitInfluence(effects,(n,p)->kotlin.Unit.INSTANCE));
    }

    static String path(String id) { return id==null ? "" : id.startsWith("cobblemon:") ? id.substring(10) : id; }

    static void start(ServerLevel level,BlockPos pos,String id) {
        var active=compile(id,pos);
        var duration=active.profile.duration;
        var entry=new CompoundTag();
        entry.putString("Id",id);
        entry.putLong("Pos",pos.asLong());
        entry.putLong("End",duration.clock(level)+("moon_phase".equals(duration.unit())?1:Math.max(1,duration.value())));
        store(level).put(id+"/"+pos.asLong(),entry);
        EventData.get(level).setDirty();
        cache.remove(level);
        refresh(level);
    }

    static void refresh(ServerLevel level) {
        var list=cache.get(level);
        if (list!=null && list.effects.stream().noneMatch(a->a.profile.duration.clock(level)>=a.end)) return;
        var saved=store(level);
        var result=new ArrayList<Active>();
        for (String key: new TreeSet<>(saved.getAllKeys())) {
            var entry=saved.getCompound(key);
            try {
                var active=compile(entry.getString("Id"),BlockPos.of(entry.getLong("Pos")));
                long end=entry.getLong("End");
                if (active.profile.duration.clock(level)>=end) {
                    saved.remove(key);
                    EventData.get(level).setDirty();
                } else result.add(new Active(active.center,active.profile,end,active.rules,active.bait));
            } catch (RuntimeException ex) {
                porker.pp_legendarydungeons.LegendaryDungeons.LOGGER.warn("Inactive spawn influence {}",key,ex);
            }
        }
        result.sort(Comparator.comparingInt((Active a)->a.profile.priority).reversed());
        cache.put(level,new Snapshot(List.copyOf(result),new AreaIndex<>(result,Active::center,
                effect->"dimension".equals(effect.profile.area.type) ? -1 : effect.profile.area.radius)));
    }

    @Override public List<SpawningZoneInfluence> detectFromBlock(ServerLevel l, BlockPos p, BlockState b) {
        return List.of();
    }

    @Override public List<SpawningZoneInfluence> detectFromInput(Spawner spawner, SpawningZoneInput input) {
        var effects=cache.get(input.getWorld());
        if (!(spawner instanceof PlayerSpawner) || effects==null || effects.effects.isEmpty()) return List.of();
        return List.of(new Zone(spawner,effects.index));
    }

    record Zone(Spawner spawner,AreaIndex<Active> effects) implements ConditionalSpawningZoneInfluence, SpawningInfluence {
        @Override public SpawningInfluence getInfluence() { return this; }
        @Override public boolean appliesTo(SpawnablePosition p) {
            for (var effect:effects.at(p.getPosition())) if (effect.matches(p)) return true;
            return false;
        }
        @Override public void affectSpawnablePosition(SpawnablePosition p) {
            for (var effect:effects.at(p.getPosition())) if (effect.matches(p)) {
                p.getInfluences().add(new Local(effect,spawner,p));
                break;
            }
        }
    }

    static final class Local implements SpawningInfluence {
        final Active active;
        final Spawner spawner;
        final Map<String,PokemonSpawnDetail> originals=new HashMap<>();
        final Map<String,PokemonSpawnDetail> extras=new HashMap<>();
        final Set<SpawnDetail> removed=new HashSet<>();
        boolean prepared;
        Local(Active active,Spawner spawner,SpawnablePosition p) {
            this.active=active;
            this.spawner=spawner;
        }

        void prepare(SpawnablePosition p) {
            if (prepared) return;
            prepared=true;
            var type=SpawnablePosition.Companion.getByClass(p);
            if (type==null || active.rules.isEmpty()) return;
            for (String bucket:order) if (spawner.getBuckets().containsKey(bucket)) for (var detail:spawner.getSpawnPool().retrieve(bucket,p)) {
                if (!(detail instanceof PokemonSpawnDetail mon) || mon.getSpawnablePositionType()!=type) continue;
                String key=path(mon.getPokemon().getSpecies());
                if (!active.rules.containsKey(key)) continue;
                var candidate=originals.get(key);
                if (candidate!=null && (!candidate.getBucket().equals(mon.getBucket())
                        || candidate.getWeight()>=mon.getWeight())) continue;
                if (!mon.isSatisfiedBy(p)) continue;
                // Prefer the most common eligible bucket, then the highest base weight.
                originals.put(key,mon);
            }
            for (var entry:active.rules.entrySet()) {
                var key=entry.getKey();
                var rule=entry.getValue();
                var base=originals.get(key);
                if (base!=null) {
                    int index=order.indexOf(base.getBucket());
                    if (index<=order.indexOf(rule.bucket)) continue;
                    extras.put(key,base);
                    removed.add(base);
                } else if (rule.insert && type.getName().equals("grounded")) {
                    var added=new PokemonSpawnDetail();
                    if (com.cobblemon.mod.common.api.pokemon.PokemonSpecies.getByIdentifier(
                            ResourceLocation.parse(key.contains(":")?key:"cobblemon:"+key))==null) continue;
                    added.setId("eld_"+key);
                    added.getPokemon().setSpecies(key);
                    added.setBucket(rule.bucket);
                    added.setWeight(rule.weight);
                    added.setSpawnablePositionType(type);
                    added.setLevelRange(new kotlin.ranges.IntRange(Math.max(1,rule.minLevel),Math.max(1,rule.maxLevel)));
                    added.autoLabel();
                    if (added.isSatisfiedBy(p)) extras.put(key,added);
                }
            }
        }

        @Override public boolean affectSpawnable(SpawnDetail detail,SpawnablePosition p) {
            prepare(p);
            return !removed.contains(detail);
        }

        @Override public List<SpawnDetail> injectSpawns(String bucket,SpawnablePosition p) {
            prepare(p);
            var result=new ArrayList<SpawnDetail>();
            for (var detail:extras.values()) {
                var to=removed.contains(detail) ? order.get(order.indexOf(detail.getBucket())-1) : detail.getBucket();
                if (to.equals(bucket)) result.add(detail);
            }
            return result;
        }

        @Override public float affectWeight(SpawnDetail detail,SpawnablePosition p,float weight) {
            if (!(detail instanceof PokemonSpawnDetail mon)) return weight;
            String key=path(mon.getPokemon().getSpecies());
            var rule=active.rules.get(key);
            if (rule==null && !active.rules.isEmpty()) return weight;
            if (rule!=null && originals.get(key)==mon) {
                if (removed.contains(detail)) weight=(weight+rule.weight)/2;
                else if (rule.bucket.equals(detail.getBucket())) weight+=rule.weight;
            }
            float adjusted=active.bait.affectWeight(detail,p,weight);
            var trace=traces.get(p.getWorld());
            if (trace!=null && trace.until>p.getWorld().getGameTime() && trace.samples.size()<12
                    && trace.pos.distSqr(p.getPosition())<128*128 && trace.samples.add(key+"/"+detail.getBucket())) {
                String bucket=removed.contains(detail) ? order.get(order.indexOf(detail.getBucket())-1):detail.getBucket();
                String text=key+" at "+p.getPosition().toShortString()+" "+
                        (extras.get(key)==detail && !removed.contains(detail)?"new":detail.getBucket()+" "+detail.getWeight())
                        +" -> "+bucket+" "+adjusted;
                var server=p.getWorld().getServer();
                server.execute(()->{
                    var viewer=server.getPlayerList().getPlayer(trace.viewer);
                    if (viewer!=null) viewer.sendSystemMessage(net.minecraft.network.chat.Component.literal(text));
                });
            }
            return adjusted;
        }

        @Override public void affectSpawn(SpawnAction<?> action,Entity entity) {
            if (entity instanceof PokemonEntity pokemon && (active.rules.isEmpty() ||
                    active.rules.containsKey(path(pokemon.getPokemon().getSpecies().getResourceIdentifier().toString()))))
                active.bait.affectSpawn(action,entity);
        }
    }
}
