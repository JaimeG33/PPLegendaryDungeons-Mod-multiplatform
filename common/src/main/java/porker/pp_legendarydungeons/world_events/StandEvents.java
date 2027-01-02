package porker.pp_legendarydungeons.world_events;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.*;
import porker.pp_sas.api.SasApi;
import java.util.*;

public final class StandEvents {
    static final String NS="pp_legendarydungeons:";
    static final String GROUP="eld_group=";
    static final String SIGNAL="eld_signal_ready";

    static CompoundTag sites(ServerLevel level) {
        return EventData.get(level).integrationStore("StandSites");
    }

    static void register() {
        SasApi.registerAction(ResourceLocation.parse(NS+"activate_group"), (ctx,json) -> {
            var site=group(ctx);
            if (site.isEmpty()) return SasApi.Result.MISSING;
            site.putBoolean("Awake",true);
            if (ctx.player()!=null) site.putUUID("Player",ctx.player().getUUID());
            SignalSequence.queue(ctx.level(),site);
            return SasApi.Result.SUCCESS;
        });
        SasApi.registerNpcInitializer(ResourceLocation.parse(NS+"dungeon_enemy"), (ctx,entity,json) -> {
            if (!(entity instanceof Mob mob)) return false;
            var site=group(ctx);
            var config=configure(mob,json.get("profile").getAsString());
            if (json.has("signal")) {
                if (site.isEmpty()) return false;
                var payload=new CompoundTag();
                payload.putString("Site",site.getString("Id"));
                payload.putString("Signal",json.get("signal").getAsString());
                config.put("payload",payload);
                var overrides=new CompoundTag();
                overrides.putString("patch",json.get("patch").getAsString());
                config.put("overrides",overrides);
                site.putUUID("Source",mob.getUUID());
                EventData.get(ctx.level()).setDirty();
            }
            SasApi.setUponDeathStandEvent(mob,config);
            return true;
        });
        SasApi.registerAction(ResourceLocation.parse(NS+"signal_world_event"), (ctx,json) -> {
            ctx.host().addTag(SIGNAL);
            return SasApi.Result.SUCCESS;
        });
        SasApi.listen((ctx,status) -> {
            if (status!=SasApi.Status.COMPLETED || !ctx.event().getCompound("payload").contains("Site")) return;
            var payload=ctx.event().getCompound("payload");
            var site=sites(ctx.level()).getCompound(payload.getString("Site"));
            if (!site.hasUUID("Source") || !ctx.event().hasUUID("victim")
                    || !site.getUUID("Source").equals(ctx.event().getUUID("victim"))) return;
            if (ctx.host().getTags().contains(SIGNAL)) {
                SignalSequence.start(ctx.level(),site,payload.getString("Signal"));
            } else {
                site.putBoolean("Done",true);
                site.remove("Hull");
                EventData.get(ctx.level()).setDirty();
            }
        });
    }

    private static CompoundTag group(SasApi.MotionContext ctx) {
        for (String tag:ctx.host().getTags()) if (tag.startsWith(GROUP))
            return sites(ctx.level()).getCompound(tag.substring(GROUP.length()));
        return new CompoundTag();
    }

    private static CompoundTag configure(Mob mob,String id) {
        var profile=EventGroups.read("event_mob_profiles/"+id,EventGroups.MobProfile.class);
        if (!BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString().equals(profile.entity()))
            throw new IllegalArgumentException("Mismatched mob "+id);
        mob.setPersistenceRequired();
        if (profile.name()!=null) mob.setCustomName(Component.literal(profile.name()));
        if (profile.effects()!=null) profile.effects().forEach(effect->effect.apply(mob));
        var config=new CompoundTag();
        config.putString("sequence","pp_sas:final_stand");
        return config;
    }

    public static boolean spawnMarker(ServerLevel level,ArmorStand marker,String id) {
        var type=BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("minecraft:"+id.substring(7)));
        if (!(type.create(level) instanceof Mob mob)) return false;
        mob.moveTo(marker.getX(),marker.getY(),marker.getZ(),marker.getYRot(),0);
        mob.finalizeSpawn(level,level.getCurrentDifficultyAt(marker.blockPosition()),
                net.minecraft.world.entity.MobSpawnType.EVENT,null);
        SasApi.setUponDeathStandEvent(mob,configure(mob,NS+id));
        return level.addFreshEntity(mob);
    }

    // Start idle members outside the leader's SAS callback. Unloaded members remain pending.
    static void wake(ServerLevel level,CompoundTag site) {
        var pending=site.getCompound("Crew");
        var player=site.hasUUID("Player")?level.getServer().getPlayerList().getPlayer(site.getUUID("Player")):null;
        for (String key:List.copyOf(pending.getAllKeys())) {
            if (level.getEntity(UUID.fromString(key)) instanceof ArmorStand stand
                    && stand.getTags().contains(GROUP+site.getString("Id"))
                    && SasApi.MotionController.start(stand,player)) {
                pending.remove(key);
                EventData.get(level).setDirty();
            }
        }
        if (pending.isEmpty()) site.remove("Awake");
    }

    static int status(CommandSourceStack source,UUID id) {
        var site=sites(source.getLevel()).getCompound(id.toString()).copy();
        if (site.isEmpty()) {
            source.sendFailure(Component.literal("Unknown site in this dimension"));
            return 0;
        }
        site.remove("Hull");
        site.putInt("PendingCrew",site.getCompound("Crew").size());
        site.remove("Crew");
        source.sendSuccess(()->Component.literal(site.toString()),false);
        return 1;
    }

    static int place(CommandSourceStack source,String layoutId) {
        var level=source.getLevel();
        var layout=AddonEvents.profiles.get("structure_events/"+layoutId);
        if (layout==null || !layout.has("template") || !layout.has("waterline")) {
            source.sendFailure(Component.literal("Missing ocean layout "+layoutId));
            return 0;
        }
        var rotation=layout.has("rotation")?Rotation.valueOf(layout.get("rotation").getAsString()):Rotation.NONE;
        var template=level.getStructureManager().get(ResourceLocation.parse(layout.get("template").getAsString())).orElseThrow();
        var snapshot=template.save(new CompoundTag());
        var actors=snapshot.getList("entities",Tag.TAG_COMPOUND);
        snapshot.remove("entities");
        for (Tag entry:actors) {
            var tag=((CompoundTag)entry).getCompound("nbt");
            if (!"minecraft:armor_stand".equals(tag.getString("id")) || tag.contains("Passengers")
                    || !tag.contains("pp_stopmotion")) throw new IllegalArgumentException("Expected SAS stand");
        }
        for (Tag entry:snapshot.getList("blocks",Tag.TAG_COMPOUND)) {
            var block=(CompoundTag)entry;
            if (!block.contains("nbt")) continue;
            var nbt=block.getCompound("nbt");
            if (!Set.of("minecraft:barrel","minecraft:chest").contains(nbt.getString("id")))
                throw new IllegalArgumentException("Unsupported ship container");
            nbt.getAllKeys().removeIf(key->!Set.of("id","LootTable").contains(key));
        }
        var base=BlockPos.containing(source.getPosition());
        int sea=level.getSeaLevel()-1;
        for (int distance=40;distance<=64;distance+=4) for (int i=0;i<32;i++) {
            double angle=i*Math.PI/16;
            var min=new BlockPos(base.getX()+(int)Math.round(distance*Math.cos(angle)),
                    sea-layout.get("waterline").getAsInt(),base.getZ()+(int)Math.round(distance*Math.sin(angle)));
            var ship=RuntimeTemplate.resolve(level,snapshot,min,rotation,Mirror.NONE);
            var box=ship.bounds();
            var max=new BlockPos(box.maxX(),box.maxY(),box.maxZ());
            if (!clear(level,min,max,sea)) continue;
            String id=UUID.randomUUID().toString();
            var site=new CompoundTag();
            site.putString("Id",id);
            site.putLong("Origin",ship.origin().asLong());
            site.putString("Rotation",rotation.name());
            var crew=new CompoundTag();
            var stands=new ArrayList<ArmorStand>();
            for (Tag entry:actors) {
                var actor=(CompoundTag)entry;
                var pos=actor.getList("pos",Tag.TAG_DOUBLE);
                var point=StructureTemplate.transform(new Vec3(pos.getDouble(0),pos.getDouble(1),pos.getDouble(2)),
                        Mirror.NONE,rotation,BlockPos.ZERO).add(Vec3.atLowerCornerOf(ship.origin()));
                var stand=new ArmorStand(level,point.x,point.y,point.z);
                var tag=actor.getCompound("nbt").copy();
                tag.remove("UUID");
                stand.load(tag);
                stand.moveTo(point.x,point.y,point.z,stand.rotate(rotation),0);
                stand.addTag(GROUP+id);
                stands.add(stand);
                if (!tag.getCompound("pp_stopmotion").contains("checker"))
                    crew.putBoolean(stand.getUUID().toString(),true);
            }
            ship.apply(level);
            var hull=new CompoundTag();
            for (var p:BlockPos.betweenClosed(min,max)) {
                var state=level.getBlockState(p);
                if (!state.isAir() && !state.is(Blocks.WATER) && !state.hasBlockEntity())
                    hull.putString(Long.toString(p.asLong()),BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
            }
            site.put("Hull",hull);
            site.put("Crew",crew);
            sites(level).put(id,site);
            EventData.get(level).setDirty();
            for (var stand:stands) if (!level.addFreshEntity(stand)) {
                source.sendFailure(Component.literal("Ship placed but crew incomplete at "+min.toShortString()));
                return 0;
            }
            source.sendSuccess(()->Component.literal(layoutId+" "+id+" at "+min.toShortString()),true);
            return 1;
        }
        source.sendFailure(Component.literal("No clear loaded ocean footprint 40-64 blocks away."));
        return 0;
    }

    private static boolean clear(ServerLevel level,BlockPos min,BlockPos max,int sea) {
        if (!level.hasChunksAt(min.offset(-1,-3,-1),max.offset(1,1,1))
                || !level.getWorldBorder().isWithinBounds(min) || !level.getWorldBorder().isWithinBounds(max)
                || level.isOutsideBuildHeight(min.below(3)) || level.isOutsideBuildHeight(max.above())
                || level.players().stream().anyMatch(p->p.getBoundingBox().intersects(new AABB(Vec3.atLowerCornerOf(min),Vec3.atLowerCornerOf(max.offset(1,1,1)))))) return false;
        for (var p:BlockPos.betweenClosed(min.below(3),max.above())) {
            var state=level.getBlockState(p);
            if (p.getY()<=sea ? !state.is(Blocks.WATER) : !state.isAir()) return false;
        }
        return true;
    }
}
