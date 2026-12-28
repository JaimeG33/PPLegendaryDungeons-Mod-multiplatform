package porker.pp_legendarydungeons.world_events;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import porker.pp_legendarydungeons.api.worldevents.EncounterApi;
import porker.pp_legendarydungeons.api.worldevents.WorldEventTypes.Subscription;
import java.util.*;
import java.util.function.Consumer;

final class StagedEncounters implements EncounterApi {
    private final IntegrationListeners<Defeat> listeners=new IntegrationListeners<>();
    private static IntegrationStore store(ServerLevel level) { return new IntegrationStore(level,"StagedEncounters"); }
    private static boolean terminal(CompoundTag t) {
        return Set.of("COMPLETED","DISMISSED","CANCELLED","FAILED").contains(t.getString("Stage"));
    }
    private static List<String> keys(ServerLevel level) {
        var root=EventData.get(level).root.getCompound("IntegrationData").getCompound("StagedEncounters");
        var keys=new ArrayList<>(root.getAllKeys());
        keys.sort(Comparator.comparingLong(k->root.getCompound(k).getLong("Sequence")));
        return keys;
    }
    private State decode(UUID id,CompoundTag t) {
        return new State(id,Stage.valueOf(t.getString("Stage")),t.hasUUID("Captain")?t.getUUID("Captain"):null,
                members(t),t.getString("Reason"));
    }
    private List<UUID> members(CompoundTag t) {
        var list=new ArrayList<UUID>();
        var m=t.getCompound("Members");
        for (String id:m.getAllKeys()) list.add(UUID.fromString(id));
        return list;
    }
    private void stage(ServerLevel level,String key,Stage stage,String reason) {
        store(level).update(key,t->{t.putString("Stage",stage.name());t.putString("Reason",reason);});
    }
    @Override public State prepare(ServerLevel level,Request request) {
        var old=inspect(level,request.instance());
        if (old.isPresent()) return old.get();
        var data=EventData.get(level);
        long seq=data.root.getLong("EncounterSequence")+1;
        data.root.putLong("EncounterSequence",seq);
        data.setDirty();
        store(level).update(request.instance().toString(),t->{
            t.putString("Ship",request.ship().toString());
            t.putString("CaptainProfile",request.captainProfile().toString());
            t.putString("CrewProfile",request.crewProfile().toString());
            t.putLong("Sequence",seq);
            t.put("Members",new CompoundTag());
            t.putString("Stage",Stage.QUEUED.name());
            t.putString("Reason","Waiting for ship");
        });
        update(level);
        return inspect(level,request.instance()).orElseThrow();
    }
    @Override public Optional<State> inspect(ServerLevel level,UUID id) {
        var t=store(level).read(id.toString());
        return t.contains("Stage")?Optional.of(decode(id,t)):Optional.empty();
    }
    private BlockPos safeAnchor(ServerLevel level,List<BlockPos> anchors,CompoundTag t) {
        for (var pos:anchors) {
            if (!PermanentShips.safeDeck(level,pos) || !level.noCollision(new AABB(pos).expandTowards(0,1,0))) continue;
            if (level.players().stream().anyMatch(p->p.distanceToSqr(pos.getCenter())<9)) continue;
            boolean close=false;
            var used=t.getCompound("Positions");
            for (String key:used.getAllKeys()) if (BlockPos.of(used.getLong(key)).distSqr(pos)<9) {close=true;break;}
            if (!close) return pos;
        }
        return null;
    }
    void update(ServerLevel level) {
        var occupied=new HashSet<String>();
        for (String key:keys(level)) {
            var t=store(level).read(key);
            if (terminal(t)) { cleanup(level,key,t); continue; }
            if (!occupied.add(t.getString("Ship"))) continue;
            if (t.getString("Stage").equals(Stage.COMBAT.name())) continue;
            if (t.hasUUID("Pending")) {
                UUID pending=t.getUUID("Pending");
                if (!(level.getEntity(pending) instanceof Mob)) {
                    stage(level,key,Stage.BLOCKED,"Spawn pending or entity unloaded");
                    continue;
                }
                if (level.getEntity(pending) instanceof Mob pendingMob) {
                    pendingMob.setNoAi(true); pendingMob.setInvulnerable(true);
                }
                store(level).update(key,n->{n.getCompound("Members").putBoolean(pending.toString(),true); n.remove("Pending");});
                t=store(level).read(key);
            }
            var placement=WorldEvents.ships.find(level,net.minecraft.resources.ResourceLocation.parse(t.getString("Ship")));
            if (placement.isEmpty()) { stage(level,key,Stage.BLOCKED,"Ship unavailable"); continue; }
            var anchors=placement.get().deckAnchors();
            if (!t.hasUUID("Captain")) {
                var pos=safeAnchor(level,anchors,t);
                if (pos==null) { stage(level,key,Stage.BLOCKED,"No safe deck"); continue; }
                UUID captain=UUID.randomUUID();
                store(level).update(key,n->{
                    n.putUUID("Captain",captain); n.putUUID("Pending",captain);
                    n.putLong("CaptainPos",pos.asLong());
                    var positions=new CompoundTag(); positions.putLong(captain.toString(),pos.asLong()); n.put("Positions",positions);
                });
                try {
                    var mob=EventGroups.spawnNative(level,pos,t.getString("CaptainProfile"),captain);
                    mob.setNoAi(true); mob.setInvulnerable(true);
                    store(level).update(key,n->{n.getCompound("Members").putBoolean(captain.toString(),true);n.remove("Pending");});
                    stage(level,key,Stage.CAPTAIN_READY,"Captain ready");
                } catch (RuntimeException ex) {
                    store(level).update(key,n->{n.remove("Pending");n.remove("Captain");n.remove("Positions");});
                    stage(level,key,Stage.BLOCKED,"Captain spawn failed: "+ex.getMessage());
                }
                continue;
            }
            if (!t.getBoolean("CombatRequested")) {
                stage(level,key,Stage.CAPTAIN_READY,"Captain ready");
                continue;
            }
            if (!(level.getEntity(t.getUUID("Captain")) instanceof Mob captain)) {
                stage(level,key,Stage.BLOCKED,"Captain unloaded");
                continue;
            }
            try {
                var group=EventGroups.read("encounter_groups/"+t.getString("CrewProfile"),EventGroups.Group.class);
                int next=t.getInt("CrewCount");
                while (next<group.members().size()) {
                    var member=group.members().get(next);
                    if (!"mob".equals(member.type())) throw new IllegalArgumentException("Staged crew must use native mobs");
                    var pos=safeAnchor(level,anchors,store(level).read(key));
                    if (pos==null) { stage(level,key,Stage.BLOCKED,"No safe crew position"); break; }
                    UUID id=UUID.randomUUID();
                    int count=next+1;
                    store(level).update(key,n->{
                        n.putUUID("Pending",id);
                        n.getCompound("Positions").putLong(id.toString(),pos.asLong());
                        n.putInt("CrewCount",count);
                    });
                    try {
                        var mob=EventGroups.spawnNative(level,pos,member.profile(),id);
                        mob.setNoAi(true); mob.setInvulnerable(true);
                    } catch (RuntimeException ex) {
                        store(level).update(key,n->{n.remove("Pending");n.putInt("CrewCount",count-1);
                            n.getCompound("Positions").remove(id.toString());});
                        throw ex;
                    }
                    store(level).update(key,n->{n.getCompound("Members").putBoolean(id.toString(),true);n.remove("Pending");});
                    next=count;
                }
                if (next==group.members().size()) {
                    var roster=members(store(level).read(key));
                    if (roster.stream().anyMatch(id->!(level.getEntity(id) instanceof Mob))) {
                        stage(level,key,Stage.BLOCKED,"Crew unloaded");
                        continue;
                    }
                    for (UUID id:roster) if (level.getEntity(id) instanceof Mob mob) {
                        mob.setNoAi(false); mob.setInvulnerable(false);
                    }
                    stage(level,key,Stage.COMBAT,"Combat active");
                }
            } catch (RuntimeException ex) { stage(level,key,Stage.BLOCKED,"Crew spawn failed: "+ex.getMessage()); }
        }
    }
    @Override public Optional<State> activateCombat(ServerLevel level,UUID id) {
        var t=store(level).read(id.toString());
        if (!t.contains("Stage") || terminal(t) || !t.hasUUID("Captain")) return inspect(level,id);
        store(level).update(id.toString(),n->n.putBoolean("CombatRequested",true));
        update(level);
        return inspect(level,id);
    }
    @Override public Optional<State> dismiss(ServerLevel level,UUID id) { return finish(level,id,Stage.DISMISSED); }
    @Override public Optional<State> cancel(ServerLevel level,UUID id) { return finish(level,id,Stage.CANCELLED); }
    @Override public Optional<State> recover(ServerLevel level,UUID id) {
        // Abandoned sessions are retired. Unknown unloaded members are never respawned.
        return finish(level,id,Stage.CANCELLED);
    }
    private Optional<State> finish(ServerLevel level,UUID id,Stage stage) {
        var t=store(level).read(id.toString());
        if (!t.contains("Stage") || terminal(t)) return inspect(level,id);
        stage(level,id.toString(),stage,stage.name());
        cleanup(level,id.toString(),store(level).read(id.toString()));
        return inspect(level,id);
    }
    private void cleanup(ServerLevel level,String key,CompoundTag t) {
        // Retain IDs for unloaded members and retry cleanup when they become available.
        var ids=new HashSet<>(members(t));
        if (t.hasUUID("Pending")) ids.add(t.getUUID("Pending"));
        if (t.hasUUID("Captain")) ids.add(t.getUUID("Captain"));
        for (UUID id:ids) if (level.getEntity(id) instanceof Mob mob) mob.discard();
    }
    void defeated(ServerLevel level,UUID member) {
        for (String key:keys(level)) {
            var t=store(level).read(key);
            if (terminal(t) || !t.getString("Stage").equals(Stage.COMBAT.name())
                    || !t.getCompound("Members").contains(member.toString())
                    || t.getCompound("Finished").contains(member.toString())) continue;
            var finished=t.getCompound("Finished");
            finished.putBoolean(member.toString(),true);
            boolean complete=finished.getAllKeys().size()==t.getCompound("Members").getAllKeys().size();
            store(level).update(key,n->{n.put("Finished",finished);if (complete) n.putString("Stage",Stage.COMPLETED.name());});
            listeners.publish(new Defeat(UUID.fromString(key),member,complete));
            return;
        }
    }
    @Override public Subscription onDefeat(Consumer<Defeat> listener) { return listeners.subscribe(listener); }
    void clear() { listeners.clear(); }
}
