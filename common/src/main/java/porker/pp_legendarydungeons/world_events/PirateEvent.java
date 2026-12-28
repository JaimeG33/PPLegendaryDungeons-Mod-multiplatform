package porker.pp_legendarydungeons.world_events;

import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import porker.pp_legendarydungeons.features.dungeon_combat.DungeonCombatSpawns;
import java.util.*;


final class PirateEvent {
    static void register() {
        EntityEvent.LIVING_DEATH.register((victim, source) -> {
            if (victim.level() instanceof ServerLevel level && victim.getTags().contains("pp_event_pirate")) {
                level.getServer().tell(new net.minecraft.server.TickTask(level.getServer().getTickCount()+1, () -> {
                    if (victim.isDeadOrDying()) defeated(level,victim.getUUID());
                }));
            }
            return EventResult.pass();
        });
    }

    private static void defeated(ServerLevel level, UUID id) {
        var data = EventData.get(level);
        String key = "Pirate/"+id;
        if (!data.root.contains(key)) return;
        var state = data.root.getCompound(data.root.getString(key));
        data.root.remove(key);
        data.setDirty();
        var crew = state.getCompound("Crew");
        crew.remove(id.toString());
        if (!crew.isEmpty() || state.getBoolean("Suspended")) return;
        state.remove("Crew");
        long now = WorldEvents.day(level);
        state.putLong("Next",now+1+state.getInt("Skip"));
        var pos = BlockPos.of(state.getLong("Pos"));
        for (var p : level.players()) if (pos.distToCenterSqr(p.position())<=96*96)
            p.displayClientMessage(Component.translatable("event.pp_legendarydungeons.defeated"),true);
    }

    static BlockPos slot(BlockPos anchor, int index) {
        return anchor.offset(index==0 ? 12 : index==1 ? -21 : -4,-3,index==2 ? 16 : -8);
    }

    static BlockPos reserved(CompoundTag state, BlockPos anchor, int index) {
        return state.contains("Origin"+index) ? BlockPos.of(state.getLong("Origin"+index)) : slot(anchor,index);
    }

    static boolean update(ServerLevel level, EventData data, CompoundTag state, BlockPos pos,
                          WorldEvents.Definition d, long now, boolean dawn, boolean force) {
        if (state.contains("Crew") || state.getBoolean("Suspended")) return false;
        boolean first = !state.contains("Snapshot");
        if (!force && (first || !dawn || now<state.getLong("Next") || !WorldEvents.roll(level,d))) return false;
        if (level.getDifficulty()==net.minecraft.world.Difficulty.PEACEFUL) return false;
        int selected = 0;
        if (first) {
            int mask = 0;
            for (int i=0;i<3;i++) {
                BlockPos origin = slot(pos,i);
                if (!ShipPlacement.available(level,origin,true) || overlaps(data,origin)) continue;
                mask |= 1<<i;
            }
            if ((mask&1)==0 || mask==1) return false;
            state.putInt("Slots",mask);
            for (int i=0;i<3;i++) state.putLong("Origin"+i,slot(pos,i).asLong());
            state.put("Snapshot",RuntimeTemplate.snapshot(level,d.template()));
            state.putString("Template",d.template());
        } else {
            if (!state.getString("Template").equals(d.template())) return false;
            for (int i : state.getInt("Last")==1 ? new int[]{2,1} : new int[]{1,2}) {
                if ((state.getInt("Slots")&(1<<i))!=0 && ShipPlacement.available(level,reserved(state,pos,i),false)) {
                    selected=i;
                    break;
                }
            }
            if (selected==0) return false;
        }
        state.putBoolean("Suspended",true);
        data.setDirty();
        var origin = reserved(state,pos,selected);
        ShipPlacement.place(level,origin,state.getCompound("Snapshot"));
        var crew = new CompoundTag();
        state.put("Crew",crew);
        String group = "ship_"+UUID.randomUUID();
        for (var offset : d.crew()) {
            var feet = origin.offset(offset.x(),offset.y(),offset.z());
            if (!level.getBlockState(feet).isAir() || !level.getBlockState(feet.above()).isAir()
                    || level.getBlockState(feet.below()).isAir()) throw new IllegalStateException("Blocked deck");
            var role = DungeonCombatSpawns.enrollment(level,feet,
                    ResourceLocation.parse(d.behavior()),group,false,false);
            var mob = DungeonCombatSpawns.spawnMob(level,Vec3.atBottomCenterOf(feet),0,0,
                    ResourceLocation.parse("minecraft:pillager"),role);
            if (mob==null) throw new IllegalStateException("Missing pirate");
            mob.addTag("pp_event_pirate");
            crew.putBoolean(mob.getUUID().toString(),true);
            data.root.putString("Pirate/"+mob.getUUID(),state.getString("Definition")+"/"+pos.asLong());
        }
        state.putInt("Skip",(int)(WorldEvents.next(level,d,0)-1));
        state.putInt("Last",selected);
        state.remove("Suspended");
        return true;
    }

    private static boolean overlaps(EventData data, BlockPos origin) {
        for (String key : data.root.getAllKeys()) {
            var other = data.root.getCompound(key);
            if (!other.contains("Snapshot")) continue;
            for (int i=0;i<3;i++) if ((other.getInt("Slots") & (1<<i))!=0 &&
                    ShipPlacement.bounds(origin).intersects(ShipPlacement.bounds(reserved(other,BlockPos.of(other.getLong("Pos")),i))))
                return true;
        }
        return false;
    }

}
