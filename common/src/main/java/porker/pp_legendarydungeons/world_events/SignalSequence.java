package porker.pp_legendarydungeons.world_events;

import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.setup.ModTags;
import porker.pp_legendarydungeons.features.dungeon_pokemon.DungeonPokemonSpawner;
import java.util.*;

/** A persisted action cursor for signals from an instance, independent of player presence. */
record SignalSequence(int radius,List<JsonObject> actions) {
    static final Map<String,SignalSequence> events=new HashMap<>();

    static void read(ResourceLocation id,JsonObject json) {
        int radius=json.getAsJsonObject("trigger").get("radius").getAsInt();
        var actions=new ArrayList<JsonObject>();
        for (var element:json.getAsJsonArray("actions")) {
            var action=element.getAsJsonObject();
            switch (action.get("type").getAsString()) {
                case "wait" -> {
                    if (number(action,"ticks")<1) throw new IllegalArgumentException("Expected positive wait");
                }
                case "sound","particle" -> {
                    EventEffects.validate(AddonEvents.JSON.fromJson(action,WorldEvents.Action.class));
                    if (action.has("duration") && (!"particle".equals(action.get("type").getAsString())
                            || number(action,"duration")<1 || number(action,"duration")>1200
                            || number(action,"interval")<1))
                        throw new IllegalArgumentException("Expected particle duration 1-1200 and positive interval");
                }
                case "lightning" -> { }
                case "thunderstorm" -> {
                    if (number(action,"ticks")<1) throw new IllegalArgumentException("Expected storm duration");
                }
                case "message" -> action.get("id").getAsString();
                case "place_overlay" -> {
                    ResourceLocation.parse(action.get("id").getAsString());
                    rotation(action);
                }
                case "dungeon_pokemon" -> {
                    ResourceLocation.parse(action.get("id").getAsString());
                    if (number(action,"radius")<0 || number(action,"radius")>64)
                        throw new IllegalArgumentException("Invalid search radius");
                }
                default -> throw new IllegalArgumentException("Unknown signal action "+action);
            }
            actions.add(action);
        }
        if (actions.isEmpty() || radius<1 || radius>192) throw new IllegalArgumentException("Invalid signal");
        events.put(id.toString(),new SignalSequence(radius,List.copyOf(actions)));
    }

    private static int number(JsonObject action,String field) {
        return action.has(field)?action.get(field).getAsInt():0;
    }

    private static Rotation rotation(JsonObject action) {
        return action.has("rotation")?Rotation.valueOf(action.get("rotation").getAsString()):Rotation.NONE;
    }

    static void queue(ServerLevel level,CompoundTag site) {
        var data=EventData.get(level);
        data.integrationStore("ActiveSignals").putBoolean(site.getString("Id"),true);
        data.setDirty();
    }

    static void start(ServerLevel level,CompoundTag site,String id) {
        if (site.contains("Event") || site.getBoolean("Done")) return;
        site.putString("Event",id);
        site.putLong("Last",level.getGameTime());
        var event=events.get(id);
        if (event!=null) site.putInt("Revision",event.hashCode());
        queue(level,site);
    }

    static void tick(ServerLevel level,EventData data) {
        var active=data.integrationStore("ActiveSignals");
        if (active.isEmpty()) return;
        for (String key:List.copyOf(active.getAllKeys())) {
            var site=StandEvents.sites(level).getCompound(key);
            try {
                if (site.getBoolean("Awake")) StandEvents.wake(level,site);
                if (site.hasUUID("Flight")) CaptainRevival.watchFlight(level,site);
                if (site.contains("Event") && !site.getBoolean("Done")) {
                    var event=events.get(site.getString("Event"));
                    if (event==null || event.hashCode()!=site.getInt("Revision"))
                        throw new IllegalStateException("Missing or changed signal definition");
                    event.advance(level,site);
                    if (!site.getBoolean("Done")) continue;
                }
                if (!site.getBoolean("Awake") && !site.hasUUID("Flight")) {
                    active.remove(key);
                    data.setDirty();
                }
            } catch (RuntimeException failure) {
                active.remove(key);
                site.putBoolean("Suspended",true);
                data.setDirty();
                LegendaryDungeons.LOGGER.error("Suspended signal site "+key,failure);
            }
        }
    }

    private void advance(ServerLevel level,CompoundTag site) {
        var origin=BlockPos.of(site.getLong("Origin"));
        var facing=Rotation.valueOf(site.getString("Rotation"));
        long now=level.getGameTime();
        long elapsed=Math.clamp(now-site.getLong("Last"),0L,1L);
        site.putLong("Last",now);
        if (!level.hasChunkAt(origin)) return;
        if (elapsed>0 && site.contains("Emissions")) pulse(level,site);
        int remaining=site.getInt("Remaining")-(int)elapsed;
        EventData.get(level).setDirty();
        if (remaining>0) {
            site.putInt("Remaining",remaining);
            return;
        }
        site.remove("Remaining");
        for (int index=site.getInt("Index");index<actions.size();index++) {
            var a=actions.get(index);
            var local=new BlockPos(number(a,"x"),number(a,"y"),number(a,"z"));
            var at=origin.offset(local.rotate(facing));
            String id=a.has("id")?a.get("id").getAsString():"";
            switch (a.get("type").getAsString()) {
                case "wait" -> {
                    int delay=number(a,"ticks")-(index==0?(int)elapsed:0);
                    site.putInt("Index",index+1);
                    if (delay>0) {
                        site.putInt("Remaining",delay);
                        return;
                    }
                }
                case "place_overlay" -> {
                    if (!overlay(level,site,a,at,facing,id)) {
                        site.putInt("Remaining",10);
                        return;
                    }
                }
                case "dungeon_pokemon" -> {
                    var mob=spawn(level,at,number(a,"radius"),id);
                    if (mob==null) {
                        site.putInt("Remaining",20);
                        return;
                    }
                    site.putLong("Spawn",mob.blockPosition().asLong());
                }
                case "lightning" -> {
                    var center=site.contains("Spawn")?BlockPos.of(site.getLong("Spawn")):at;
                    if (!level.hasChunkAt(center)) return;
                    var bolt=Objects.requireNonNull(EntityType.LIGHTNING_BOLT.create(level));
                    bolt.setPos(Vec3.atBottomCenterOf(center));
                    bolt.setVisualOnly(true);
                    level.addFreshEntity(bolt);
                }
                case "thunderstorm" -> {
                    if (level.dimensionType().hasSkyLight() && !level.isThundering())
                        level.setWeatherParameters(0,number(a,"ticks"),true,true);
                }
                case "sound","particle" -> {
                    var center=site.contains("Spawn")?BlockPos.of(site.getLong("Spawn")):at;
                    playEffect(level,center,a);
                    if (a.has("duration")) {
                        var emissions=site.getCompound("Emissions");
                        var emitter=new CompoundTag();
                        emitter.putLong("Pos",center.asLong());
                        emissions.put(Integer.toString(index),emitter);
                        site.put("Emissions",emissions);
                    }
                }
                case "message" -> {
                    for (var player:level.players()) if (at.distToCenterSqr(player.position())<=radius*radius)
                        player.displayClientMessage(Component.translatable(id),true);
                }
            }
            site.putInt("Index",index+1);
        }
        if (site.contains("Emissions")) return;
        site.putBoolean("Done",true);
        site.remove("Hull");
    }

    // Independent bursts overlap later stages without extending their waits.
    private void pulse(ServerLevel level,CompoundTag site) {
        var emissions=site.getCompound("Emissions");
        for (String key:List.copyOf(emissions.getAllKeys())) {
            var a=actions.get(Integer.parseInt(key));
            var emitter=emissions.getCompound(key);
            int age=emitter.getInt("Age")+1;
            if (age>=number(a,"duration")) {
                emissions.remove(key);
                continue;
            }
            emitter.putInt("Age",age);
            if (age%number(a,"interval")!=0) continue;
            var pos=BlockPos.of(emitter.getLong("Pos"));
            if (!level.hasChunkAt(pos)) continue;
            playEffect(level,pos,a);
        }
        if (emissions.isEmpty()) site.remove("Emissions");
    }

    private void playEffect(ServerLevel level,BlockPos center,JsonObject action) {
        // Already translated and rotated into world space.
        var effect=action.deepCopy();
        for (String axis:List.of("x","y","z")) effect.remove(axis);
        EventEffects.play(level,center,null,radius,AddonEvents.JSON.fromJson(effect,WorldEvents.Action.class));
    }

    private static boolean overlay(ServerLevel level,CompoundTag site,JsonObject action,BlockPos at,
                                   Rotation facing,String id) {
        var snapshot=RuntimeTemplate.snapshot(level,id);
        var size=snapshot.getList("size",Tag.TAG_INT);
        int x=size.getInt(0)-1,z=size.getInt(2)-1;
        var local=rotation(action);
        if (local==Rotation.CLOCKWISE_90 || local==Rotation.COUNTERCLOCKWISE_90) {
            int swap=x; x=z; z=swap;
        }
        var opposite=at.offset(new BlockPos(x,0,z).rotate(facing));
        var min=new BlockPos(Math.min(at.getX(),opposite.getX()),at.getY(),Math.min(at.getZ(),opposite.getZ()));
        var turn=facing.getRotated(local);
        var placement=RuntimeTemplate.resolve(level,snapshot,min,turn,Mirror.NONE);
        var box=placement.bounds();
        if (!level.hasChunksAt(min.offset(-1,0,-1),new BlockPos(box.maxX()+1,box.maxY(),box.maxZ()+1))) return false;
        var hull=site.getCompound("Hull");
        boolean damage=action.has("damage") && action.get("damage").getAsBoolean();
        var palette=snapshot.getList("palette",Tag.TAG_COMPOUND);
        // Only Kyogre's spikes may carve through terrain and unrecorded ship blocks.
        boolean spike=site.getString("Event").equals(StandEvents.NS+"pirate_kyogre")
                && id.equals(StandEvents.NS+"pillager_pirates/ice_spike_1");
        var blocks=snapshot.getList("blocks",Tag.TAG_COMPOUND);
        int originalSize=blocks.size();
        for (int i=originalSize-1;i>=0;i--) {
            var block=blocks.getCompound(i);
            var coords=block.getList("pos",Tag.TAG_INT);
            var pos=placement.origin().offset(new BlockPos(coords.getInt(0),coords.getInt(1),coords.getInt(2)).rotate(turn));
            var state=level.getBlockState(pos);
            if (palette.getCompound(block.getInt("state")).getString("Name").equals("minecraft:air"))
                throw new IllegalArgumentException("Overlays must omit air");
            boolean replaceable;
            if (spike) {
                replaceable=!state.is(ModTags.KYOGRE_SPIKE_PROTECTED)
                        && !(state.hasBlockEntity() && level.getBlockEntity(pos) instanceof Container);
            } else {
                replaceable=!state.hasBlockEntity() && (state.isAir() || state.is(Blocks.WATER) || (damage &&
                        hull.getString(Long.toString(pos.asLong())).equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString())));
            }
            if (!replaceable || state.getDestroySpeed(level,pos)<0 ||
                    !level.getEntitiesOfClass(LivingEntity.class,new AABB(pos),e->!e.isSpectator()).isEmpty()) {
                if (!spike) return false;
                blocks.remove(i);
            }
        }
        if (spike && blocks.isEmpty()) return true;
        if (blocks.size()!=originalSize) placement=RuntimeTemplate.resolve(level,snapshot,min,turn,Mirror.NONE);
        placement.apply(level);
        return true;
    }

    private static Mob spawn(ServerLevel level,BlockPos at,int radius,String profile) {
        return DungeonPokemonSpawner.spawnChecked(level,Vec3.atBottomCenterOf(at),0,0,null,
                ResourceLocation.parse(profile),null,mob->{
                    for (var p:BlockPos.spiralAround(at,radius,net.minecraft.core.Direction.EAST,net.minecraft.core.Direction.SOUTH)) {
                        if (p.distSqr(at)>radius*radius || !level.hasChunkAt(p) || !level.getBlockState(p).is(Blocks.WATER)) continue;
                        mob.moveTo(p.getX()+0.5,p.getY(),p.getZ()+0.5,0,0);
                        var box=mob.getBoundingBox().inflate(0.25);
                        var min=BlockPos.containing(box.minX,box.minY,box.minZ);
                        var max=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
                        if (!level.hasChunksAt(min,max) || !level.getWorldBorder().isWithinBounds(min)
                                || !level.getWorldBorder().isWithinBounds(max) || !level.noCollision(mob,box)
                                || !level.getEntities(mob,box,e->!e.isSpectator()).isEmpty()) continue;
                        if (BlockPos.betweenClosedStream(min,new BlockPos(max.getX(),p.getY(),max.getZ()))
                                .allMatch(q->level.getBlockState(q).is(Blocks.WATER))) return true;
                    }
                    return false;
                });
    }
}
