package porker.pp_legendarydungeons.world_events;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import porker.pp_legendarydungeons.dungeon_rules.DungeonRuleManager;
import porker.pp_legendarydungeons.features.dungeon_combat.DungeonCombatSpawns;
import porker.pp_legendarydungeons.features.dungeon_pokemon.DungeonPokemonSpawner;
import java.util.*;

public final class EventGroups {
    record Member(String type,String profile,String behavior,int[] offset,Boolean required,boolean capture) {}
    record Group(List<Member> members,boolean assist,int defeats) {}
    record Buff(String id,int ticks,int amplifier) {}
    record MobProfile(String entity,String name,Map<String,String> equipment,Map<String,Float> drop_chances,
                      Map<String,Double> attributes,List<Buff> effects) {}
    record Slot(int[] offset,String rotation,String mirror,String template,String encounter,String socket,int search) {}
    record Layout(List<Slot> slots,String placement_policy,String initialization) {}

    static <T> T read(String path,Class<T> type) {
        return Objects.requireNonNull(AddonEvents.JSON.fromJson(AddonEvents.profiles.get(path),type),path);
    }

    static void spawn(ServerLevel level,BlockPos pos,String id,CompoundTag state) {
        spawn(level,pos,id,state,Rotation.NONE,Mirror.NONE);
    }

    static void spawn(ServerLevel level,BlockPos pos,String id,CompoundTag state,Rotation rotation,Mirror mirror) {
        var group=read("encounter_groups/"+id,Group.class);
        if (state.contains("Encounter")) throw new IllegalStateException("Encounter already active");
        String key="Group/"+UUID.randomUUID();
        var data=EventData.get(level);
        var encounter=new CompoundTag();
        var members=new CompoundTag();
        var spawned=new ArrayList<Mob>();
        boolean complete=false;
        try {
            for (var m:group.members) {
                var offset=new BlockPos(m.offset[0],m.offset[1],m.offset[2]);
                var feet=pos.offset(net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate
                        .transform(offset,mirror,rotation,BlockPos.ZERO));
                if (!level.hasChunkAt(feet) || !level.getWorldBorder().isWithinBounds(feet)
                        || level.isOutsideBuildHeight(feet) || !level.getBlockState(feet).isAir())
                    throw new IllegalArgumentException("Blocked encounter position "+feet);
                boolean pokemon="pokemon".equals(m.type);
                String team=DungeonRuleManager.findInstanceAt(level,feet).isPresent() ? "" : key.substring(6);
                var role=m.behavior==null ? null : DungeonCombatSpawns.enrollment(level,feet,
                        ResourceLocation.parse(m.behavior),team,false,pokemon);
                var at=Vec3.atBottomCenterOf(feet);
                Mob entity;
                MobProfile profile=null;
                if (pokemon) {
                    entity=DungeonPokemonSpawner.spawn(level,at,0,0,null,ResourceLocation.parse(m.profile),role);
                } else {
                    profile=read("event_mob_profiles/"+m.profile,MobProfile.class);
                    var type=ResourceLocation.parse(profile.entity);
                    if (role!=null) entity=DungeonCombatSpawns.spawnMob(level,at,0,0,type,role);
                    else {
                        var created=BuiltInRegistries.ENTITY_TYPE.getOptional(type).orElseThrow().create(level);
                        if (!(created instanceof Mob mob) || mob instanceof PokemonEntity)
                            throw new IllegalArgumentException("Expected native mob");
                        mob.moveTo(at.x,at.y,at.z,0,0);
                        mob.finalizeSpawn(level,level.getCurrentDifficultyAt(feet),MobSpawnType.EVENT,null);
                        mob.setPersistenceRequired();
                        if (!level.addFreshEntity(mob)) throw new IllegalStateException("Spawn cancelled");
                        entity=mob;
                    }
                }
                spawned.add(Objects.requireNonNull(entity));
                if (profile!=null) {
                    if (profile.attributes!=null) {
                        profile.attributes.forEach((attribute,value) -> {
                            var holder=BuiltInRegistries.ATTRIBUTE.getHolder(ResourceLocation.parse(attribute)).orElseThrow();
                            Objects.requireNonNull(entity.getAttribute(holder)).setBaseValue(value);
                        });
                        entity.setHealth(entity.getMaxHealth());
                    }
                    if (profile.effects!=null) for (var buff:profile.effects) {
                        var holder=BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(buff.id)).orElseThrow();
                        entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(holder,buff.ticks,buff.amplifier));
                    }
                    if (profile.drop_chances!=null) profile.drop_chances.forEach((slot,chance)->
                            entity.setDropChance(EquipmentSlot.valueOf(slot.toUpperCase(Locale.ROOT)),chance));
                    if (profile.name!=null) entity.setCustomName(net.minecraft.network.chat.Component.literal(profile.name));
                    if (profile.equipment!=null) profile.equipment.forEach((slot,item) -> entity.setItemSlot(
                            EquipmentSlot.valueOf(slot.toUpperCase(Locale.ROOT)),
                            new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(item)).orElseThrow())));
                }
                if (group.assist && role!=null) {
                    entity.addTag("eld_assist");
                    entity.addTag("eld_team_"+key.substring(6));
                }
                if (!Boolean.FALSE.equals(m.required)) {
                    UUID uuid=entity instanceof PokemonEntity p ? p.getPokemon().getUuid() : entity.getUUID();
                    members.putBoolean(uuid.toString(),m.capture);
                }
            }
            if (members.isEmpty() || group.defeats>members.size()) throw new IllegalArgumentException("Invalid required members");
            encounter.put("Members",members);
            encounter.putInt("Remaining",group.defeats>0 ? group.defeats : members.size());
            encounter.put("Credit",new CompoundTag());
            for (String uuid:members.getAllKeys()) data.root.putString("Member/"+uuid,key);
            data.root.put(key,encounter);
            state.putString("Encounter",key);
            data.setDirty();
            complete=true;
        } finally {
            if (!complete) spawned.forEach(Entity::discard);
        }
    }

    public static void credit(ServerLevel level,LivingEntity victim,UUID player) {
        var data=EventData.get(level);
        var id=victim instanceof PokemonEntity p ? p.getPokemon().getUuid() : victim.getUUID();
        String key=data.root.getString("Member/"+id);
        if (key.isEmpty()) return;
        data.root.getCompound(key).getCompound("Credit").putBoolean(player.toString(),true);
        data.setDirty();
    }

    static void battleVictory(ServerLevel level,UUID target,UUID player) {
        var data=EventData.get(level);
        String key=data.root.getString("Member/"+target);
        if (key.isEmpty()) key=data.root.getString("Fainted/"+target);
        if (key.isEmpty() || !data.root.contains(key)) return;
        data.root.getCompound(key).getCompound("Credit").putBoolean(player.toString(),true);
        data.setDirty();
        defeat(level,target,false);
    }

    static void defeat(ServerLevel level,UUID id,boolean capture) {
        var data=EventData.get(level);
        String key=data.root.getString("Member/"+id);
        if (key.isEmpty()) return;
        var record=data.root.getCompound(key);
        var members=record.getCompound("Members");
        if (capture && !members.getBoolean(id.toString())) return;
        data.root.putString("Fainted/"+id,key);
        var finished=record.getCompound("Finished");
        finished.putBoolean(id.toString(),true);
        record.put("Finished",finished);
        members.remove(id.toString());
        data.root.remove("Member/"+id);
        record.putInt("Remaining",record.getInt("Remaining")-1);
        data.setDirty();
    }

    static boolean waiting(ServerLevel level,CompoundTag state) {
        if (!state.contains("Encounter")) return false;
        var data=EventData.get(level);
        var key=state.getString("Encounter");
        var record=data.root.getCompound(key);
        if (!record.contains("Remaining") || record.getInt("Remaining")>0) return true;
        for (String id:record.getCompound("Members").getAllKeys()) data.root.remove("Member/"+id);
        for (String id:record.getCompound("Finished").getAllKeys()) data.root.remove("Fainted/"+id);
        state.put("Contributors",record.getCompound("Credit"));
        state.remove("Encounter");
        data.root.remove(key);
        data.setDirty();
        return false;
    }

    static void place(ServerLevel level,BlockPos anchor,String id,CompoundTag state,boolean restore) {
        var layout=read("structure_events/"+id,Layout.class);
        if (layout.slots.isEmpty() || layout.slots.size()>16) throw new IllegalArgumentException("Expected 1 to 16 slots");
        var data=EventData.get(level);
        if (!data.root.contains("Reservations")) data.root.put("Reservations",new CompoundTag());
        var reservations=data.root.getCompound("Reservations");
        if (!state.contains("ReservationId")) state.putString("ReservationId",UUID.randomUUID().toString());
        var pending=state.copy();
        var claims=new CompoundTag();
        for (int i=0;i<layout.slots.size();i++) {
            RuntimeTemplate placement=resolve(level,anchor,id,pending,layout,i,restore && i==0);
            var box=placement.bounds();
            String owner=state.getString("ReservationId")+"/"+i;
            for (var previous:List.of(reservations,claims)) for (var name:previous.getAllKeys()) {
                var saved=previous.getIntArray(name);
                if (saved.length!=6) throw new IllegalStateException("Invalid reservation");
                var old=new net.minecraft.world.level.levelgen.structure.BoundingBox(saved[0],saved[1],saved[2],saved[3],saved[4],saved[5]);
                if (name.equals(owner)) {
                    if (!box.equals(old)) throw new IllegalStateException("Placement bounds changed");
                } else if (box.intersects(old)) throw new Deferred();
            }
            claims.putIntArray(owner,new int[]{box.minX(),box.minY(),box.minZ(),box.maxX(),box.maxY(),box.maxZ()});
        }
        int index=restore ? 0 : state.getInt("Slot");
        var selected=layout.slots.get(index);
        var template=resolve(level,anchor,id,pending,layout,index,restore);
        boolean existing=!restore && index==0 && !state.contains("Layout/"+id+"/0")
                && "existing_structure".equals(layout.initialization);
        var rotation=template.settings().getRotation();
        var mirror=template.settings().getMirror();
        var bounds=template.bounds();
        var min=new BlockPos(bounds.minX(),bounds.minY(),bounds.minZ());
        var max=new BlockPos(bounds.maxX(),bounds.maxY(),bounds.maxZ());
        if (!level.hasChunksAt(min.offset(-1,0,-1),max.offset(1,0,1))) throw new Deferred();
        if (!existing) preflight(level,layout,bounds,min,max);
        else {
            if (rotation!=Rotation.NONE || mirror!=Mirror.NONE)
                throw new IllegalArgumentException("Prebuilt snapshot requires untransformed world-space bounds");
            var original=new net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate();
            original.fillFromWorld(level,min,template.template().getSize(),false,Blocks.STRUCTURE_VOID);
            pending.put("Layout/"+id+"/0",RuntimeTemplate.sanitize(level,original));
        }
        reservations.merge(claims);
        state.merge(pending);
        data.setDirty();
        if (!existing) template.apply(level);
        if (!restore) {
            if (selected.encounter!=null) spawn(level,template.origin(),selected.encounter,state,rotation,mirror);
            state.putInt("Slot",index+1<layout.slots.size()?index+1:layout.slots.size()>1?1:0);
        }
    }

    private static RuntimeTemplate resolve(ServerLevel level,BlockPos anchor,String id,CompoundTag state,Layout layout,
                                           int index,boolean restore) {
        var slot=layout.slots.get(index);
        var origin=anchor.offset(slot.offset[0],slot.offset[1],slot.offset[2]);
        String location="Origin/"+id+"/"+index;
        if (state.contains(location)) origin=BlockPos.of(state.getLong(location));
        else if (slot.socket!=null) {
            var socket=WorldEvents.loaded.stream().filter(a->a.getLevel()==level && !a.isRemoved()
                    && a.id().equals("socket/"+slot.socket) && a.getBlockPos().distSqr(anchor)<=128*128)
                    .min(Comparator.comparingDouble(a->a.getBlockPos().distSqr(anchor))).orElseThrow(Deferred::new);
            origin=socket.getBlockPos().offset(slot.offset[0],slot.offset[1],slot.offset[2]);
        }
        var rotation=slot.rotation==null ? Rotation.NONE : Rotation.valueOf(slot.rotation.toUpperCase(Locale.ROOT));
        var mirror=slot.mirror==null ? Mirror.NONE : Mirror.valueOf(slot.mirror.toUpperCase(Locale.ROOT));
        String key="Layout/"+id+"/"+index;
        if (restore && !state.contains(key)) throw new IllegalArgumentException("No saved layout");
        var snapshot=state.contains(key) ? state.getCompound(key) : RuntimeTemplate.snapshot(level,slot.template);
        var template=RuntimeTemplate.resolve(level,snapshot,origin,rotation,mirror);
        if (slot.search>0 && !state.contains(location)) {
            BlockPos chosen=null;
            int range=Math.min(64,slot.search);
            var size=template.template().getSize(rotation);
            for (int n=0;n<24;n++) {
                var candidate=origin.offset(level.random.nextInt(2*range+1)-range,0,level.random.nextInt(2*range+1)-range);
                if (!level.hasChunksAt(candidate,candidate.offset(size))) continue;
                var ground=level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,candidate);
                if (!level.getBlockState(ground.below()).isSolid()) continue;
                if (!level.noCollision(new AABB(ground.getX(),ground.getY(),ground.getZ(),
                        ground.getX()+size.getX(),ground.getY()+size.getY(),ground.getZ()+size.getZ()))) continue;
                chosen=ground;
                break;
            }
            if (chosen==null) throw new Deferred();
            origin=chosen;
            template=RuntimeTemplate.resolve(level,snapshot,origin,rotation,mirror);
        }
        state.putLong(location,origin.asLong());
        state.put(key,snapshot);
        return template;
    }

    private static void preflight(ServerLevel level,Layout layout,net.minecraft.world.level.levelgen.structure.BoundingBox bounds,
                                  BlockPos min,BlockPos max) {
            if (level.players().stream().anyMatch(p -> p.getBoundingBox().intersects(AABB.of(bounds)))) throw new Deferred();
            for (var at:BlockPos.betweenClosed(min,max)) {
                var old=level.getBlockState(at);
                boolean emptyChest = old.is(Blocks.CHEST) && old.getValue(ChestBlock.TYPE)==net.minecraft.world.level.block.state.properties.ChestType.SINGLE
                        && level.getBlockEntity(at) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity chest
                        && chest.getLootTable()==null && chest.isEmpty();
                if (old.hasBlockEntity() && !emptyChest || old.getDestroySpeed(level,at)<0
                        || !"overwrite".equals(layout.placement_policy) && !old.canBeReplaced()) throw new Deferred();
            }
    }
    static final class Deferred extends RuntimeException {}
}
