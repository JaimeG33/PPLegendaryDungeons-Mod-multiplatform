package porker.pp_legendarydungeons.world_events;

import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.spawning.spawner.FishingSpawnerFactory;
import com.cobblemon.mod.common.api.spawning.influence.SpawningInfluence;
import com.cobblemon.mod.common.api.spawning.detail.*;
import com.cobblemon.mod.common.api.spawning.position.SpawnablePosition;
import com.cobblemon.mod.common.api.pokemon.feature.*;
import com.cobblemon.mod.common.api.pokemon.stats.Stats;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import porker.pp_legendarydungeons.api.worldevents.FishingInfluenceApi;
import porker.pp_legendarydungeons.api.worldevents.WorldEventTypes.Location;
import porker.pp_legendarydungeons.api.worldevents.WorldEventTypes.Subscription;
import java.util.*;
import java.util.function.Consumer;

final class FishingIntegration implements FishingInfluenceApi {
    record Profile(int radius,int priority,int max_captures,String species,double encounter_chance,
                   Map<String,Choice> properties,Chance shiny_chance,IVRule ivs,Integer duration_ticks) {}
    record Choice(boolean random_choice,List<String> exclude) {}
    record Chance(int numerator,int denominator) {}
    record IVRule(int minimum,double perfect_chance_per_stat) {}
    private static final Stats[] STATS={Stats.HP,Stats.ATTACK,Stats.DEFENCE,Stats.SPECIAL_ATTACK,Stats.SPECIAL_DEFENCE,Stats.SPEED};
    private final IntegrationListeners<Capture> listeners=new IntegrationListeners<>();
    private final Map<SpawnAction<?>,Activation> planned=new WeakHashMap<>();
    private final Map<UUID,CompoundTag> originals=new HashMap<>();
    private static IntegrationStore store(ServerLevel level) { return new IntegrationStore(level,"FishingSessions"); }
    private Profile profile(ResourceLocation id) {
        var json=AddonEvents.profiles.get("fishing_influences/"+id);
        if (json==null) throw new IllegalArgumentException("Unknown fishing profile "+id);
        var p=AddonEvents.JSON.fromJson(json,Profile.class);
        if (p.radius<1 || p.max_captures<1 || p.species==null || !Double.isFinite(p.encounter_chance)
                || p.encounter_chance<0 || p.encounter_chance>1
                || p.shiny_chance!=null && (p.shiny_chance.denominator<1 || p.shiny_chance.numerator<0
                || p.shiny_chance.numerator>p.shiny_chance.denominator)
                || p.ivs!=null && (p.ivs.minimum<0 || p.ivs.minimum>31 || !Double.isFinite(p.ivs.perfect_chance_per_stat)
                || p.ivs.perfect_chance_per_stat<0 || p.ivs.perfect_chance_per_stat>1))
            throw new IllegalArgumentException("Invalid fishing profile "+id);
        return p;
    }
    @Override public Session activate(ServerLevel level,Activation a) {
        if (!level.dimension().equals(a.origin().dimension())) throw new IllegalArgumentException("Wrong dimension");
        var s=store(level);
        if (s.contains(a.instance().toString())) {
            var old=inspect(level,a.instance()).orElseThrow();
            if (!old.activation().equals(a)) throw new IllegalArgumentException("Instance already used");
            return old;
        }
        var p=profile(a.profile());
        s.update(a.instance().toString(),tag->{
            tag.putUUID("Player",a.player()); tag.putString("Profile",a.profile().toString());
            tag.putLong("Origin",a.origin().position().asLong()); tag.putInt("Cap",p.max_captures);
            tag.putBoolean("Active",true);
            if (p.duration_ticks!=null) tag.putLong("Expires",level.getGameTime()+Math.max(1,p.duration_ticks));
        });
        return inspect(level,a.instance()).orElseThrow();
    }
    @Override public Optional<Session> inspect(ServerLevel level,UUID id) {
        var t=store(level).read(id.toString());
        if (!t.hasUUID("Player")) return Optional.empty();
        var a=new Activation(id,t.getUUID("Player"),ResourceLocation.parse(t.getString("Profile")),
                new Location(level.dimension(),BlockPos.of(t.getLong("Origin"))));
        return Optional.of(new Session(a,t.getInt("Count"),Math.max(0,t.getInt("Cap")-t.getInt("Count")),
                t.hasUUID("Pokemon")?t.getUUID("Pokemon"):null,t.getBoolean("Active")));
    }
    @Override public boolean revoke(ServerLevel level,UUID id) {
        if (inspect(level,id).isEmpty()) return false;
        store(level).update(id.toString(),tag->tag.putBoolean("Active",false));
        release(level,id);
        return true;
    }
    private void release(ServerLevel level,UUID id) {
        var tag=store(level).read(id.toString());
        if (!tag.hasUUID("Entity")) return;
        if (level.getEntity(tag.getUUID("Entity")) instanceof PokemonEntity mon) restore(mon,tag.getCompound("Original"));
        else {
            store(level).update(id.toString(),t->t.putBoolean("Release",true));
            return;
        }
        store(level).update(id.toString(),t->{t.remove("Entity");t.remove("Pokemon");t.remove("Original");});
    }

    void update(ServerLevel level) {
        var root=EventData.get(level).root.getCompound("IntegrationData").getCompound("FishingSessions");
        for (String key:List.copyOf(root.getAllKeys())) {
            var tag=root.getCompound(key);
            boolean expired=tag.contains("Expires") && level.getGameTime()>=tag.getLong("Expires");
            boolean missing=!AddonEvents.profiles.containsKey("fishing_influences/"+tag.getString("Profile"));
            if (expired || missing) store(level).update(key,t->t.putBoolean("Active",false));
            if (tag.getBoolean("Release") || !tag.getBoolean("Active") || expired || missing) {
                release(level,UUID.fromString(key));
                if (!store(level).read(key).hasUUID("Entity"))
                    store(level).update(key,t->t.remove("Release"));
            }
        }
    }

    void defeated(ServerLevel level,UUID pokemon) {
        var root=EventData.get(level).root.getCompound("IntegrationData").getCompound("FishingSessions");
        for (String key:List.copyOf(root.getAllKeys())) {
            var tag=root.getCompound(key);
            if (tag.hasUUID("Pokemon") && tag.getUUID("Pokemon").equals(pokemon))
                store(level).update(key,t->{t.remove("Pokemon");t.remove("Entity");t.remove("Original");t.remove("Release");});
        }
    }
    private void restore(PokemonEntity mon,CompoundTag original) {
        var pokemon=mon.getPokemon();
        pokemon.setShiny(original.getBoolean("Shiny"));
        for (var stat:STATS) if (original.contains(stat.name()))
            pokemon.getIvs().set(stat,original.getInt(stat.name()));
        for (var feature:pokemon.getFeatures()) if (feature instanceof StringSpeciesFeature f && original.contains("Feature/"+f.getName())) {
            f.setValue(original.getString("Feature/"+f.getName())); pokemon.markFeatureDirty(f);
        }
        pokemon.updateAspects();
        mon.getEntityData().set(PokemonEntity.getASPECTS(),pokemon.getAspects());
    }
    @Override public Subscription onCapture(Consumer<Capture> listener) { return listeners.subscribe(listener); }
    void clear() { planned.clear(); originals.clear(); listeners.clear(); }

    private boolean valid(ServerLevel level,Activation a) {
        var t=store(level).read(a.instance().toString());
        var root=EventData.get(level).root.getCompound("IntegrationData").getCompound("FishingSessions");
        for (String key:root.getAllKeys()) {
            var other=root.getCompound(key);
            if (other.hasUUID("Pokemon") && other.hasUUID("Player") && other.getUUID("Player").equals(a.player()))
                return false;
        }
        return t.getBoolean("Active") && (!t.contains("Expires") || level.getGameTime()<t.getLong("Expires"))
                && !t.hasUUID("Pokemon") && t.getInt("Count")<t.getInt("Cap")
                && AddonEvents.profiles.containsKey("fishing_influences/"+a.profile());
    }

    private Activation select(FishingSpawnerFactory.Context ctx) {
        var level=ctx.getWorld();
        var root=EventData.get(level).root.getCompound("IntegrationData").getCompound("FishingSessions");
        Activation best=null;
        int priority=Integer.MIN_VALUE;
        for (String key:root.getAllKeys()) {
            var session=inspect(level,UUID.fromString(key)).orElse(null);
            if (session==null) continue;
            var a=session.activation();
            if (!a.player().equals(ctx.getPlayer().getUUID()) || !valid(level,a)) continue;
            var p=profile(a.profile());
            if (a.origin().position().distSqr(ctx.getPos())>(double)p.radius*p.radius) continue;
            if (best==null || p.priority>priority || p.priority==priority && key.compareTo(best.instance().toString())<0) {
                best=a; priority=p.priority;
            }
        }
        return best;
    }

    void register() {
        FishingSpawnerFactory.INSTANCE.getPositionInfluenceBuilders().add(ctx->{
            var a=select(ctx);
            if (a==null) return List.of();
            return List.of(new SpawningInfluence() {
                @Override public void affectAction(SpawnAction<?> action) {
                    if (!(action instanceof PokemonSpawnAction mon) || !valid(ctx.getWorld(),a)) return;
                    var p=profile(a.profile());
                    boolean target=ctx.getWorld().random.nextDouble()<p.encounter_chance;
                    String wanted=ResourceLocation.parse(p.species).toString();
                    if (!target) {
                        String current=mon.getProps().getSpecies();
                        if (current==null || !ResourceLocation.parse(current).toString().equals(wanted)) return;
                        var alternatives=new ArrayList<PokemonSpawnDetail>();
                        double total=0;
                        for (String bucket:ctx.getSpawner().getBuckets().keySet())
                            for (var detail:ctx.getSpawner().getMatchingSpawns(bucket,action.getSpawnablePosition()))
                                if (detail instanceof PokemonSpawnDetail candidate && candidate.getWeight()>0
                                        && candidate.getPokemon().getSpecies()!=null
                                        && !ResourceLocation.parse(candidate.getPokemon().getSpecies()).toString().equals(wanted)) {
                                    alternatives.add(candidate);
                                    total+=candidate.getWeight();
                                }
                        if (alternatives.isEmpty()) {
                            planned.put(action,a);
                            return;
                        }
                        double roll=ctx.getWorld().random.nextDouble()*total;
                        for (var candidate:alternatives) {
                            roll-=candidate.getWeight();
                            if (roll<=0) {
                                mon.updatePokemon(candidate.getPokemon().copy());
                                return;
                            }
                        }
                        return;
                    }
                    var props=mon.getProps().copy();
                    props.setSpecies(p.species);
                    mon.updatePokemon(props);
                    planned.put(action,a);
                }
            });
        });
        CobblemonEvents.BOBBER_SPAWN_POKEMON_PRE.subscribe(Priority.NORMAL,event->{
            var a=planned.get(event.getSpawnAction());
            if (a!=null && event.getBobber().level() instanceof ServerLevel level && !valid(level,a)) event.cancel();
            return kotlin.Unit.INSTANCE;
        });
        CobblemonEvents.BOBBER_SPAWN_POKEMON_MODIFY.subscribe(Priority.NORMAL,event->{
            var a=planned.get(event.getSpawnAction());
            if (a==null || !(event.getPokemon().level() instanceof ServerLevel level) || !valid(level,a)) return kotlin.Unit.INSTANCE;
            var entity=event.getPokemon();
            var mon=entity.getPokemon();
            var p=profile(a.profile());
            var original=new CompoundTag();
            original.putBoolean("Shiny",mon.getShiny());
            for (var stat:STATS) original.putInt(stat.name(),mon.getIvs().get(stat));
            if (p.properties!=null) for (var entry:p.properties.entrySet()) {
                for (var feature:mon.getFeatures()) if (feature instanceof StringSpeciesFeature f && f.getName().equals(entry.getKey())) {
                    var provider=SpeciesFeatures.getFeature(entry.getKey());
                    if (!(provider instanceof AbstractChoiceSpeciesFeatureProvider<?> choices)
                            || !(choices.getChoices() instanceof Collection<?> values)) continue;
                    var allowed=values.stream().map(Object::toString)
                            .filter(v->entry.getValue().exclude==null || !entry.getValue().exclude.contains(v)).toList();
                    if (allowed.isEmpty()) continue;
                    original.putString("Feature/"+f.getName(),f.getValue());
                    f.setValue(allowed.get(level.random.nextInt(allowed.size())));
                    mon.markFeatureDirty(f);
                }
            }
            if (p.shiny_chance!=null) mon.setShiny(level.random.nextInt(p.shiny_chance.denominator)<p.shiny_chance.numerator);
            if (p.ivs!=null) for (var stat:STATS)
                mon.getIvs().set(stat,level.random.nextDouble()<p.ivs.perfect_chance_per_stat?31:
                        p.ivs.minimum+level.random.nextInt(Math.max(1,31-p.ivs.minimum)));
            mon.updateAspects();
            entity.getEntityData().set(PokemonEntity.getASPECTS(),mon.getAspects());
            originals.put(mon.getUuid(),original);
            return kotlin.Unit.INSTANCE;
        });
        CobblemonEvents.BOBBER_SPAWN_POKEMON_POST.subscribe(Priority.NORMAL,event->{
            var a=planned.remove(event.getSpawnAction());
            var entity=event.getPokemon();
            var original=originals.remove(entity.getPokemon().getUuid());
            if (a!=null && original!=null && entity.level() instanceof ServerLevel level) {
                if (!valid(level,a)) restore(entity,original);
                else store(level).update(a.instance().toString(),tag->{
                    tag.putUUID("Pokemon",entity.getPokemon().getUuid());
                    tag.putUUID("Entity",entity.getUUID());
                    tag.put("Original",original);
                });
            }
            return kotlin.Unit.INSTANCE;
        });
        CobblemonEvents.POKEMON_CAPTURED.subscribe(Priority.NORMAL,event->{
            var level=event.getPlayer().serverLevel();
            var root=EventData.get(level).root.getCompound("IntegrationData").getCompound("FishingSessions");
            for (String key:root.getAllKeys()) {
                var tag=root.getCompound(key);
                if (!tag.hasUUID("Pokemon") || !tag.getUUID("Pokemon").equals(event.getPokemon().getUuid())) continue;
                if (!tag.getUUID("Player").equals(event.getPlayer().getUUID())) break;
                UUID id=UUID.fromString(key);
                int ordinal=tag.getInt("Count")+1;
                int remaining=Math.max(0,tag.getInt("Cap")-ordinal);
                store(level).update(key,t->{
                    t.putInt("Count",ordinal);
                    t.remove("Pokemon"); t.remove("Entity"); t.remove("Original");
                    if (remaining==0) t.putBoolean("Active",false);
                });
                var ivs=new LinkedHashMap<String,Integer>();
                for (var stat:STATS) ivs.put(stat.name(),event.getPokemon().getIvs().get(stat));
                listeners.publish(new Capture(id,event.getPlayer().getUUID(),event.getPokemon().getUuid(),
                        event.getPokemon().getSpecies().getResourceIdentifier(),pattern(event.getPokemon(),tag.getString("Profile")),event.getPokemon().getShiny(),
                        ivs,ordinal,remaining));
                break;
            }
            return kotlin.Unit.INSTANCE;
        });
        CobblemonEvents.THROWN_POKEBALL_HIT.subscribe(Priority.NORMAL,event->{
            var entity=event.getPokemon();
            if (!(entity.level() instanceof ServerLevel level)) return kotlin.Unit.INSTANCE;
            var root=EventData.get(level).root.getCompound("IntegrationData").getCompound("FishingSessions");
            for (String key:root.getAllKeys()) {
                var tag=root.getCompound(key);
                if (tag.hasUUID("Pokemon") && tag.getUUID("Pokemon").equals(entity.getPokemon().getUuid())) {
                    var owner=event.getPokeBall().getOwner();
                    if (owner==null || !tag.getUUID("Player").equals(owner.getUUID())) event.cancel();
                    break;
                }
            }
            return kotlin.Unit.INSTANCE;
        });
        CobblemonEvents.BATTLE_FLED.subscribe(Priority.NORMAL,event->{
            var player=event.getPlayer().getUuid();
            var battlePokemon=new HashSet<UUID>();
            for (var actor:event.getBattle().getActors())
                for (var mon:actor.getPokemonList()) battlePokemon.add(mon.getOriginalPokemon().getUuid());
            var participant=event.getBattle().getPlayers().stream().filter(p->p.getUUID().equals(player)).findFirst();
            if (participant.isPresent()) for (var level:participant.get().getServer().getAllLevels()) {
                var root=EventData.get(level).root.getCompound("IntegrationData").getCompound("FishingSessions");
                for (String key:List.copyOf(root.getAllKeys())) {
                    var tag=root.getCompound(key);
                    if (tag.hasUUID("Player") && tag.getUUID("Player").equals(player) && tag.hasUUID("Pokemon")
                            && battlePokemon.contains(tag.getUUID("Pokemon")))
                        release(level,UUID.fromString(key));
                }
            }
            return kotlin.Unit.INSTANCE;
        });
    }

    private String pattern(com.cobblemon.mod.common.pokemon.Pokemon pokemon,String profileId) {
        var json=AddonEvents.profiles.get("fishing_influences/"+profileId);
        if (json==null) return "";
        var p=AddonEvents.JSON.fromJson(json,Profile.class);
        if (p.properties==null) return "";
        for (var feature:pokemon.getFeatures())
            if (feature instanceof StringSpeciesFeature f && p.properties.containsKey(f.getName())) return f.getValue();
        return "";
    }
}

