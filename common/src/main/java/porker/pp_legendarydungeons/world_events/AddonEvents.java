package porker.pp_legendarydungeons.world_events;

import com.google.gson.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.AABB;
import porker.pp_legendarydungeons.moves.EnvironmentalMoves;
import porker.pp_legendarydungeons.LegendaryDungeons;
import java.util.*;

final class AddonEvents {
    record Trigger(String type,String move,String activation,int radius,int interval) {}
    record Schedule(String unit,long value,long interval) {
        long clock(ServerLevel l) {
            return switch(unit) {
                case "days","dawn" -> WorldEvents.day(l);
                case "moon_phase" -> Math.floorDiv(WorldEvents.day(l)-value,8L);
                case "manual" -> 0L;
                case "sunset" -> Math.floorDiv(l.getServer().overworld().getDayTime()-12000,24000);
                case "seconds" -> l.getGameTime()/20;
                case "ticks" -> l.getGameTime();
                default -> throw new IllegalArgumentException(unit);
            };
        }
    }
    record Follow(Schedule schedule,List<JsonObject> conditions,List<WorldEvents.Action> actions,boolean rearm) {}
    record Spec(Trigger trigger,String scope,Schedule cooldown,List<JsonObject> conditions,
                List<WorldEvents.Action> actions,List<Follow> after_completion,List<WorldEvents.Action> on_completion) {}
    static final Map<String,Spec> events = new HashMap<>();
    static final Map<String,JsonObject> profiles = new TreeMap<>();
    static boolean fast;
    static final Gson JSON = new Gson();

    static void reload(ResourceManager manager) {
        events.clear();
        fast=false;
        profiles.clear();
        for (String folder : List.of("encounter_groups","event_mob_profiles","caravan_profiles",
                "structure_events","species_groups","spawn_influences","fishing_influences")) {
            manager.listResources(folder,id -> id.getPath().endsWith(".json")).forEach((id,res) -> {
                String name = id.getPath();
                try (var reader = res.openAsReader()) {
                    profiles.put(folder+"/"+id.getNamespace()+":"+name.substring(folder.length()+1,name.length()-5),
                            JsonParser.parseReader(reader).getAsJsonObject());
                } catch (Exception ex) { LegendaryDungeons.LOGGER.error("Invalid addon profile {}",id,ex); }
            });
        }
    }

    static void read(ResourceLocation id, JsonElement json) {
        var spec = JSON.fromJson(json,Spec.class);
        if (spec.trigger.radius<1 || spec.trigger.radius>192 || spec.actions==null || spec.actions.isEmpty()
                || !Set.of("move","initialize","interact","daily","interval","manual").contains(spec.trigger.type))
            throw new IllegalArgumentException("Invalid addon trigger or actions");
        if ("move".equals(spec.trigger.type) && (spec.trigger.move==null || spec.trigger.move.isBlank() || spec.trigger.move.length()>128
                || spec.trigger.activation!=null && !Set.of("proximity","interact","wheel","interact_or_wheel").contains(spec.trigger.activation)))
            throw new IllegalArgumentException("Invalid move or activation");
        if ("world".equals(spec.scope) && spec.actions.stream().anyMatch(a->Set.of("place_structure","spawn_encounter").contains(a.type())))
            throw new IllegalArgumentException("Encounter state needs a dimension-local instance");
        if (spec.after_completion!=null) for (var follow:spec.after_completion)
            Objects.requireNonNull(follow.schedule.unit);
        fast |= spec.trigger.type.equals("interval") || spec.after_completion!=null &&
                spec.after_completion.stream().anyMatch(f->f.schedule.unit.equals("ticks"));
        if (spec.scope!=null && !Set.of("player","world","instance").contains(spec.scope))
            throw new IllegalArgumentException("Invalid event scope");
        validate(spec.actions);
        if (spec.on_completion!=null) validate(spec.on_completion);
        if (spec.actions.stream().anyMatch(a->"contributors".equals(a.executor())))
            throw new IllegalArgumentException("Contributor functions belong in on_completion");
        if (spec.actions.stream().anyMatch(a->"spawn_encounter".equals(a.type()) || "place_structure".equals(a.type()))
                && spec.on_completion!=null && spec.on_completion.stream().anyMatch(a->"pokemon".equals(a.executor())))
            throw new IllegalArgumentException("Encounter completion has no move Pokemon");
        if (spec.after_completion!=null) for (var follow:spec.after_completion)
            if (follow.actions!=null) validate(follow.actions);
        events.put(id.toString(),spec);
    }

    static void validate(List<WorldEvents.Action> actions) {
        if (actions.stream().filter(a->"spawn_encounter".equals(a.type())).count()>1)
            throw new IllegalArgumentException("Use a single group for a mixed encounter");
        for (var action:actions) {
            if (action.effect()) { EventEffects.validate(action); continue; }
            String folder=switch(action.type()) {
                case "spawn_encounter" -> "encounter_groups";
                case "spawn_influence" -> "spawn_influences";
                case "start_fishing_influence","stop_fishing_influence" -> "fishing_influences";
                case "place_structure","restore_structure" -> "structure_events";
                case "function","trigger_event","reset_event","spawn_caravan","pokemon","loot","mob","message","set_flag","excavate" -> null;
                default -> throw new IllegalArgumentException("Unknown action "+action.type());
            };
            if (folder!=null && !profiles.containsKey(folder+"/"+action.id()))
                throw new IllegalArgumentException("Missing "+folder+"/"+action.id());
            if (action.profile()!=null && !profiles.containsKey("caravan_profiles/"+action.profile()))
                throw new IllegalArgumentException("Missing caravan profile "+action.profile());
            if ("structure_events".equals(folder) && actions.stream().filter(output->!output.effect()).count()!=1)
                throw new IllegalArgumentException("Structure placement can only be combined with sounds and particles");
        }
    }

    static CompoundTag progress(ServerLevel level, BlockPos pos,String id,Spec spec,ServerPlayer player) {
        if ("world".equals(spec.scope)) return EventData.get(level.getServer().overworld()).site(id+"/global",BlockPos.ZERO);
        var state = EventData.get(level).site(id,pos);
        if (!"player".equals(spec.scope)) return state;
        String key = "Player/"+player.getUUID();
        if (!state.contains(key)) state.put(key,new CompoundTag());
        return state.getCompound(key);
    }

    record Context(ServerLevel level, BlockPos pos, ServerPlayer player, CompoundTag state, boolean preview) {
        Context(ServerLevel level,BlockPos pos,ServerPlayer player,CompoundTag state) {
            this(level,pos,player,state,false);
        }
        boolean matches(List<JsonObject> conditions) {
            return conditions==null || conditions.stream().allMatch(this::test);
        }

        private static boolean randomCondition(JsonObject c) {
            if (c.has("type") && "chance".equals(c.get("type").getAsString())) return true;
            if (c.has("not")) return randomCondition(c.getAsJsonObject("not"));
            for (String op:List.of("all","any")) if (c.has(op))
                for (var child:c.getAsJsonArray(op)) if (randomCondition(child.getAsJsonObject())) return true;
            return false;
        }

        boolean test(JsonObject c) {
            if (c.has("not")) {
                var child=c.getAsJsonObject("not");
                if (preview && randomCondition(child)) return true;
                return !test(child);
            }
            for (String op : List.of("all","any")) if (c.has(op)) {
                boolean all = op.equals("all");
                for (var child : c.getAsJsonArray(op)) if (test(child.getAsJsonObject())!=all) return !all;
                return all;
            }
            String value = c.has("value") ? c.get("value").getAsString() : "";
            return switch(c.get("type").getAsString()) {
                case "moon_phase" -> level.getServer().overworld().getMoonPhase()==Integer.parseInt(value);
                case "time" -> value.equals("night") ? level.isNight() : level.isDay();
                case "dimension" -> level.dimension().location().toString().equals(value);
                case "biome" -> level.getBiome(pos).is(ResourceLocation.parse(value));
                case "weather" -> switch(value) {
                    case "thunder" -> level.isThundering();
                    case "rain" -> level.isRaining();
                    default -> !level.isRaining();
                };
                case "chance" -> preview || level.random.nextDouble()<Double.parseDouble(value);
                case "tag" -> player.getTags().contains(value);
                case "participant" -> state.getCompound("Contributors").getBoolean(player.getUUID().toString())
                        || state.hasUUID("Initiator") && state.getUUID("Initiator").equals(player.getUUID());
                case "initiator" -> state.hasUUID("Initiator") && state.getUUID("Initiator").equals(player.getUUID());
                case "contributor" -> state.getCompound("Contributors").getBoolean(player.getUUID().toString());
                case "event_complete" -> {
                    var other=Objects.requireNonNull(events.get(value));
                    var target=pos.offset(c.has("x")?c.get("x").getAsInt():0,c.has("y")?c.get("y").getAsInt():0,
                            c.has("z")?c.get("z").getAsInt():0);
                    yield progress(level,target,value,other,player).getLong("Completions")>0;
                }
                case "flag" -> state.getBoolean("Flag/"+value);
                case "advancement" -> {
                    var adv = level.getServer().getAdvancements().get(ResourceLocation.parse(value));
                    yield adv!=null && player.getAdvancements().getOrStartProgress(adv).isDone();
                }
                case "nbt" -> {
                    try {
                        yield NbtUtils.compareNbt(TagParser.parseTag(value),player.saveWithoutId(new CompoundTag()),true);
                    } catch (com.mojang.brigadier.exceptions.CommandSyntaxException ex) {
                        throw new IllegalArgumentException(ex);
                    }
                }
                case "scoreboard" -> {
                    String name = c.get("objective").getAsString();
                    int score = score(name);
                    yield "increased".equals(c.has("comparison")?c.get("comparison").getAsString():"")
                            ? score>state.getInt("Seen/"+name) : score>=Integer.parseInt(value);
                }
                default -> throw new IllegalArgumentException("Unknown condition "+c);
            };
        }

        int score(String name) {
            var board = level.getScoreboard();
            var objective = board.getObjective(name);
            var result = objective==null ? null : board.getPlayerScoreInfo(player,objective);
            return result==null ? 0 : result.value();
        }

        void baseline(Follow follow) {
            if (follow.conditions!=null) for (var c : follow.conditions) if (c.has("objective")) {
                String name = c.get("objective").getAsString();
                state.putInt("Seen/"+name,score(name));
            }
        }

        boolean run(List<WorldEvents.Action> actions, int radius, PokemonEntity pokemon) {
            if (actions==null || actions.isEmpty()) return true;
            var def = new WorldEvents.Definition("addon",null,radius,1,null,1,0,0,0,0,0,0,null,-1,null,actions,null,null);
            return WorldEvents.activate(level,EventData.get(level),state,pos,def,WorldEvents.day(level),player,pokemon);
        }
    }

    private static boolean needsInitiator(Spec spec) {
        return spec.on_completion!=null && spec.on_completion.stream().anyMatch(a->
                "triggering_player".equals(a.executor()) || "triggering_player".equals(a.target())
                        || "trigger_event".equals(a.type()) || "reset_event".equals(a.type()));
    }

    private static void complete(Context ctx,Spec spec,PokemonEntity pokemon) {
        var state=ctx.state;
        if (!ctx.run(spec.on_completion,spec.trigger.radius,pokemon)) {
            state.putBoolean("Suspended",true);
            dirty(ctx.level);
            return;
        }
        state.putLong("Completions",state.getLong("Completions")+1);
        if (spec.cooldown!=null) state.putLong("Ready",spec.cooldown.clock(ctx.level)+Math.max(1,spec.cooldown.value));
        if (spec.after_completion!=null || spec.cooldown==null && !spec.trigger.type.equals("interval"))
            state.putBoolean("Done",true);
        if (spec.after_completion!=null) {
            int index=0;
            for (var f:spec.after_completion) {
                ctx.baseline(f);
                String key="Poll/"+index++;
                state.putBoolean(key+"/Held",ctx.matches(f.conditions));
                state.putLong(key,f.schedule.clock(ctx.level)+Math.max(1,f.schedule.interval));
            }
        }
        dirty(ctx.level);
    }

    static void evaluate(EventSite anchor, Spec spec, ServerPlayer user, boolean dawn,boolean force) {
        evaluate(anchor,spec,user,dawn,force,null);
    }

    static void evaluate(EventSite anchor, Spec spec, ServerPlayer user, boolean dawn,boolean force,PokemonEntity selected) {
        evaluate(anchor,spec,user,dawn,force,selected,null);
    }

    static void evaluate(EventSite anchor,Spec spec,ServerPlayer user,boolean dawn,boolean force,
                         PokemonEntity selected,ServerPlayer observer) {
        var level = (ServerLevel)anchor.getLevel();
        var pos = anchor.getBlockPos();
        var t = spec.trigger;
        if (level==null || !level.hasChunkAt(pos)) return;
        for (var player : observer!=null ? List.of(observer) : user==null ? List.copyOf(level.players()) : List.of(user)) {
            if (!anchor.permits(player) || player.isSpectator() || !player.isAlive() || pos.distToCenterSqr(player.position())>t.radius*t.radius) continue;
            var state = progress(level,pos,anchor.progressId(),spec,player);
            if (state.getBoolean("Suspended")) continue;
            var ctx = new Context(level,pos,player,state);
            try {
                if (state.contains("Encounter")) {
                    // Only a personal callback needs to wait for the original actor.
                    if (needsInitiator(spec) && state.hasUUID("Initiator")
                            && !player.getUUID().equals(state.getUUID("Initiator"))) continue;
                    if (EventGroups.waiting(level,state)) continue;
                    if (needsInitiator(spec) && !state.hasUUID("Initiator") && !"player".equals(spec.scope))
                        throw new IllegalStateException("Legacy encounter has no recorded initiator");
                    complete(ctx,spec,null);
                    continue;
                }
                if (state.contains("PendingCrew")) {
                    if (level.getGameTime()<state.getLong("Due") && !force) continue;
                    if (spec.actions.stream().noneMatch(a->"place_structure".equals(a.type())
                            && a.id().equals(state.getCompound("PendingCrew").getString("Layout"))))
                        throw new IllegalStateException("Cannot resume a changed structure definition");
                    if (ctx.run(spec.actions,t.radius,null)) dirty(level);
                    continue;
                }
                if (state.getBoolean("Done") && !force) {
                    if (spec.after_completion!=null) {
                        int i=0;
                        for (var f : spec.after_completion) {
                            String key="Poll/"+i++;
                            long clock=f.schedule.clock(level);
                            if (clock<state.getLong(key)) continue;
                            state.putLong(key,clock+Math.max(1,f.schedule.interval));
                            boolean passed=ctx.matches(f.conditions);
                            if (!passed) {
                                if (state.contains(key+"/Held")) dirty(level);
                                state.remove(key+"/Held");
                            }
                            if (passed && !state.getBoolean(key+"/Held") && ctx.run(f.actions,t.radius,null)) {
                                ctx.baseline(f);
                                state.putBoolean(key+"/Held",true);
                                if (f.rearm) state.remove("Done");
                                dirty(level);
                                break;
                            }
                        }
                    }
                    continue;
                }
                boolean click = "interact".equals(t.type) || "interact".equals(t.activation) || EventWheel.enabled(t);
                if (!force && selected==null && "wheel".equals(t.activation)) continue;
                if (!force && (click!=(user!=null) || t.type.equals("manual") || t.type.equals("daily") && !dawn)) continue;
                PokemonEntity pokemon=null;
                if (!force && t.type.equals("move")) {
                    pokemon=level.getEntitiesOfClass(PokemonEntity.class,new AABB(pos.above()).inflate(t.radius),
                            p -> (selected==null || selected==p) && p.getPokemon().getOwnerPlayer()==player &&
                                    EnvironmentalMoves.matchesSite(p,level,pos.above(),t.move,t.radius))
                            .stream().findFirst().orElse(null);
                    String edge="Present/"+player.getUUID();
                    if (pokemon==null) { state.remove(edge); continue; }
                    if (!click && state.getLong(edge)>=level.getGameTime()-21 && state.contains(edge)) {
                        state.putLong(edge,level.getGameTime());
                        continue;
                    }
                    if (!click) state.putLong(edge,level.getGameTime());
                }
                if (!force && (spec.cooldown!=null && spec.cooldown.clock(level)<state.getLong("Ready")
                        || state.getLong("Attempt")==level.getGameTime() || level.getGameTime()<state.getLong("Due"))) continue;
                state.putLong("Attempt",level.getGameTime());
                if (t.type.equals("interval")) state.putLong("Due",level.getGameTime()+Math.max(1,t.interval));
                if (!force && !ctx.matches(spec.conditions)) continue;
                boolean success=ctx.run(spec.actions,t.radius,pokemon);
                if (state.contains("Encounter") || state.contains("PendingCrew")) {
                    state.putUUID("Initiator",player.getUUID());
                    dirty(level);
                } else if (success) {
                    state.remove("Contributors");
                    state.putUUID("Initiator",player.getUUID());
                    complete(ctx,spec,pokemon);
                    if (!state.getBoolean("Suspended")) PersonalMarkers.activated(anchor,player,pokemon,t.move);
                }
            } catch (RuntimeException ex) {
                state.putBoolean("Suspended",true);
                dirty(level);
                LegendaryDungeons.LOGGER.error("Suspended {} at {}",anchor.id(),pos,ex);
            }
        }
    }

    static void dirty(ServerLevel level) {
        EventData.get(level).setDirty();
        EventData.get(level.getServer().overworld()).setDirty();
    }
}
