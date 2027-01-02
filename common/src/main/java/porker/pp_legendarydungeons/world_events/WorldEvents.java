package porker.pp_legendarydungeons.world_events;

import com.google.gson.*;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.registry.ReloadListenerRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.*;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.*;
import net.minecraft.world.phys.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.moves.EnvironmentalMoves;
import java.util.*;

public final class WorldEvents extends SimpleJsonResourceReloadListener {
    static final PersonalMarkers personalMarkers=new PersonalMarkers();
    static final CaravanIntegration caravans=new CaravanIntegration();
    static final FishingIntegration fishing=new FishingIntegration();
    static final PermanentShips ships=new PermanentShips();
    static final StagedEncounters encounters=new StagedEncounters();
    public static porker.pp_legendarydungeons.api.worldevents.StructureApi structures() { return ships; }
    public static porker.pp_legendarydungeons.api.worldevents.EncounterApi encounters() { return encounters; }
    public static porker.pp_legendarydungeons.api.worldevents.CaravanApi caravans() { return caravans; }
    public static porker.pp_legendarydungeons.api.worldevents.FishingInfluenceApi fishing() { return fishing; }
    public static porker.pp_legendarydungeons.api.worldevents.MoveMarkerApi moveMarkers() { return personalMarkers; }
    record Definition(String trigger, String move, int radius, int cooldown, String loot,
                      double chance, int minSkip, int maxSkip, int stay, int followersMin,
                      int followersMax, int spacing, String template, int moon, String target, List<Action> actions,
                      List<Offset> crew, String behavior) {}
    record Offset(int x, int y, int z) {
        boolean onDeck() { return x>=0 && x<=8 && y>=1 && y<=8 && z>=0 && z<=15; }
    }
    record Action(String type, String id, String behavior, int x, int y, int z, String executor,String profile,String destination,
                  String target, Integer radius, Integer count, Double spread, Double speed, Float volume, Float pitch) {
        boolean effect() { return "sound".equals(type) || "particle".equals(type); }
    }
    static final Set<EventSite> loaded = new LinkedHashSet<>();
    static final Map<String, Definition> definitions = new HashMap<>();
    private static final Gson GSON = new Gson();

    private WorldEvents() { super(GSON, "world_events"); }

    public static void register() {
        StandEvents.register();
        fishing.register();
        EventWheel.register();
        ReloadListenerRegistry.register(PackType.SERVER_DATA, new WorldEvents(),
                ResourceLocation.parse("pp_legendarydungeons:world_events"));
        com.cobblemon.mod.common.api.spawning.influence.detector.SpawningInfluenceDetector.getDetectors()
                .add(new EventInfluences());
        LifecycleEvent.SERVER_STOPPED.register(server -> {
            personalMarkers.clear();
            caravans.clear();
            fishing.clear();
            encounters.clear();
            loaded.clear();
            EventWheel.clear();
            EventInfluences.cache.clear();
            EventInfluences.traces.clear();
        });
        EventCommands.register();
        PirateEvent.register();
        DefeatEvents.register();
    }

    @Override protected void apply(Map<ResourceLocation, JsonElement> resources, ResourceManager manager,
                                   ProfilerFiller profiler) {
        SignalSequence.events.clear();
        definitions.clear();
        EventInfluences.cache.clear();
        EventWheel.invalidate();
        AddonEvents.reload(manager);
        resources.forEach((id, json) -> {
            try {
                if (!json.getAsJsonObject().has("chance")) json.getAsJsonObject().addProperty("chance",1);
                if (!json.getAsJsonObject().has("moon")) json.getAsJsonObject().addProperty("moon", -1);
                if (json.getAsJsonObject().get("trigger").isJsonObject()) {
                    if ("signal".equals(json.getAsJsonObject().getAsJsonObject("trigger").get("type").getAsString()))
                        SignalSequence.read(id,json.getAsJsonObject());
                    else AddonEvents.read(id,json);
                    return;
                }
                var d = GSON.fromJson(json, Definition.class);
                boolean valid = switch (d.trigger) {
                    case "move" -> d.move != null && outputsValid(d);
                    case "defeat" -> d.target != null && ResourceLocation.tryParse(d.target)!=null && outputsValid(d);
                    case "daily" -> outputsValid(d);
                    case "caravan" -> d.followersMin >= 1 && d.followersMax >= d.followersMin
                            && d.followersMax <= 8 && d.stay > 0 && d.spacing > 0;
                    case "raid" -> ResourceLocation.tryParse(d.template) != null
                            && ResourceLocation.tryParse(d.behavior)!=null && d.crew!=null && !d.crew.isEmpty()
                            && d.crew.size()<=16 && d.crew.stream().allMatch(Offset::onDeck)
                            && d.crew.stream().distinct().count()==d.crew.size();
                    default -> false;
                };
                if (!valid || d.radius < 1 || d.radius > 192 || d.chance < 0 || d.chance > 1
                        || d.minSkip < 0 || d.maxSkip < d.minSkip || d.maxSkip > 10000
                        || d.moon < -1 || d.moon > 7) throw new IllegalArgumentException("Invalid event settings");
                definitions.put(id.toString(), d);
            } catch (RuntimeException ex) {
                LegendaryDungeons.LOGGER.error("Disabled world event {}", id, ex);
            }
        });
    }

    static boolean near(ServerLevel level, BlockPos pos, int radius) {
        return level.players().stream().anyMatch(p -> !p.isSpectator() && p.isAlive()
                && pos.distToCenterSqr(p.position()) <= radius * radius);
    }

    static long day(ServerLevel level) {
        return Math.floorDiv(level.getServer().overworld().getDayTime(), 24000L);
    }

    public static void tick(MinecraftServer server, long tick) {
        if (tick%10==0) loaded.removeIf(site->{
            if (!site.isRemoved()) return false;
            if (site.getLevel() instanceof ServerLevel serverLevel) NearbySites.changed(serverLevel);
            return true;
        });
        for (ServerLevel level : server.getAllLevels()) {
            EventData data = EventData.get(level);
            SignalSequence.tick(level,data);
            long now = day(level);
            if (tick%20==0) EventInfluences.refresh(level);
            boolean dawn = data.root.contains("Day") && now > data.root.getLong("Day");
            if (dawn || !data.root.contains("Day")) {
                data.root.putLong("Day", now);
                data.setDirty();
            }
            boolean full=dawn || tick%20==0;
            if (!AddonEvents.events.isEmpty() && (full || AddonEvents.fast)) NearbySites.tick(level,dawn,full);
            if (tick%10==0) EventWheel.refresh(level);
            if (!dawn && tick % 20 != 0) continue;
            try {
                CaravanVisits.update(level, data, now, dawn);
                if (tick%200==0) {
                    caravans.update(level);
                    fishing.update(level);
                    ships.update(level);
                    encounters.update(level);
                }
            } catch (RuntimeException ex) {
                LegendaryDungeons.LOGGER.error("Caravan update failed in {}", level.dimension(), ex);
            }
            for (var anchor : List.copyOf(loaded)) {
                if (anchor.getLevel() != level || anchor.isRemoved()) continue;
                BlockPos pos = anchor.getBlockPos();
                var d = definitions.get(anchor.id());
                if (d == null || !level.hasChunkAt(pos)) continue;
                if (!near(level, pos, d.radius)) {
                    if (d.trigger.equals("move")) {
                        var previous = data.site(anchor.id(),pos);
                        if (previous.getBoolean("Inside")) {
                            previous.remove("Inside");
                            data.setDirty();
                        }
                    }
                    continue;
                }
                var state = data.site(anchor.id(), pos);
                if (state.getBoolean("Suspended")) continue;
                try {
                    switch (d.trigger) {
                        case "daily" -> {
                            if (dawn && now>=state.getLong("Next") && roll(level,d))
                                activate(level,data,state,pos,d,now);
                        }
                        case "move" -> dig(level, data, state, pos, d, now);
                        case "caravan" -> {
                            // Posts are processed with village and provider destinations in CaravanVisits.
                        }
                        case "raid" -> PirateEvent.update(level, data, state, pos, d, now, dawn, false);
                    }
                } catch (RuntimeException ex) {
                    state.putBoolean("Suspended", true);
                    data.setDirty();
                    LegendaryDungeons.LOGGER.error("Suspended event at {}", pos, ex);
                }
            }
        }
    }

    static boolean roll(ServerLevel level, Definition d) {
        return (d.moon < 0 || level.getServer().overworld().getMoonPhase() == d.moon)
                && level.random.nextDouble() < d.chance;
    }

    static long next(ServerLevel level, Definition d, long end) {
        return end + 1 + d.minSkip + level.random.nextInt(d.maxSkip - d.minSkip + 1);
    }

    private static void dig(ServerLevel level, EventData data, CompoundTag state, BlockPos pos,
                            Definition d, long now) {
        BlockPos surface = pos.above();
        if (!level.hasChunksAt(pos.offset(-d.radius,0,-d.radius), pos.offset(d.radius,0,d.radius))) return;
        var matching = level.getEntitiesOfClass(PokemonEntity.class, new AABB(surface).inflate(d.radius),
                p -> EnvironmentalMoves.matchesSite(p, level, surface, d.move, d.radius));
        boolean inside = !matching.isEmpty();
        if (inside == state.getBoolean("Inside")) return;
        state.putBoolean("Inside", inside);
        data.setDirty();
        if (!inside || now < state.getLong("Next")) return;
        if (roll(level,d)) {
            var pokemon=matching.getFirst();
            activate(level,data,state,pos,d,now,pokemon.getPokemon().getOwnerPlayer(),pokemon);
        }
    }

    private static boolean outputsValid(Definition d) {
        if (d.cooldown<1) return false;
        if (d.loot!=null && ResourceLocation.tryParse(d.loot)==null) return false;
        if (d.actions==null || d.actions.isEmpty()) return d.loot!=null;
        for (var a : d.actions) {
            if (a.type.equals("excavate")) {
                if (d.actions.stream().filter(output->!output.effect()).count()!=1 || d.loot!=null || Math.abs((long)a.x)>32 || Math.abs((long)a.y)>32
                        || Math.abs((long)a.z)>32) return false;
                continue;
            }
            if (a.effect()) { EventEffects.validate(a); continue; }
            if (!Set.of("loot","pokemon","mob","message").contains(a.type) || a.id==null
                    || !a.type.equals("message") && ResourceLocation.tryParse(a.id)==null
                    || a.type.equals("mob") && (a.behavior==null || ResourceLocation.tryParse(a.behavior)==null)
                    || Math.abs((long)a.x)>32 || Math.abs((long)a.y)>32 || Math.abs((long)a.z)>32) return false;
        }
        return true;
    }

    static boolean activate(ServerLevel level, EventData data, CompoundTag state, BlockPos pos,
                            Definition d, long now) {
        return activate(level,data,state,pos,d,now,null,null);
    }

    static boolean activate(ServerLevel level, EventData data, CompoundTag state, BlockPos pos,
                            Definition d, long now, net.minecraft.server.level.ServerPlayer player, PokemonEntity pokemon) {
        if (state.getBoolean("Suspended")) return false;
        List<Action> actions = new ArrayList<>();
        if (d.loot!=null) actions.add(new Action("loot",d.loot,null,0,1,0,null,null,null,null,null,null,null,null,null,null));
        if (d.actions!=null) actions.addAll(d.actions);
        if (actions.isEmpty()) return false;
        long substantive = actions.stream().filter(a -> !a.effect()).count();
        for (var a : actions) {
            if (a.effect()) continue;
            if ((a.type.equals("place_structure") || a.type.equals("restore_structure")) && substantive!=1)
                throw new IllegalArgumentException("Structure placement can only be combined with sounds and particles");
            var at = pos.offset(a.x,a.y,a.z);
            if (!level.hasChunkAt(at) || !level.getWorldBorder().isWithinBounds(at)
                    || level.isOutsideBuildHeight(at)) return false;
            if ((a.type.equals("pokemon") || a.type.equals("mob")) &&
                    (!level.getBlockState(at).isAir() || !level.getBlockState(at.above()).isAir())) return false;
        }
        state.putBoolean("Suspended",true);
        data.setDirty();
        boolean applied=false;
        try {
            for (var a : actions) {
                if (a.effect()) continue;
                BlockPos at = pos.offset(a.x,a.y,a.z);
                Vec3 point = Vec3.atBottomCenterOf(at);
                switch (a.type) {
                    case "excavate" -> {
                        if (!EnvironmentalMoves.startExcavation(level,at)) {
                            if (applied) throw new IllegalStateException("Excavation blocked after an earlier action");
                            state.remove("Suspended");
                            return false;
                        }
                    }
                    case "function" -> {
                        var functions=level.getServer().getFunctions();
                        var source=level.getServer().createCommandSourceStack().withLevel(level);
                        if ("contributors".equals(a.executor)) {
                            var function=functions.get(ResourceLocation.parse(a.id)).orElseThrow();
                            var credit=state.getCompound("Contributors");
                            for (var recipient:List.copyOf(level.players())) {
                                if (credit.getBoolean(recipient.getUUID().toString()))
                                    functions.execute(function,source.withEntity(recipient).withPosition(point)
                                            .withPermission(2).withSuppressedOutput());
                            }
                            break;
                        }
                        if ("triggering_player".equals(a.executor)) source=source.withEntity(Objects.requireNonNull(player));
                        if ("pokemon".equals(a.executor)) source=source.withEntity(Objects.requireNonNull(pokemon));
                        functions.execute(functions.get(ResourceLocation.parse(a.id)).orElseThrow(),
                                source.withPosition(point).withPermission(2).withSuppressedOutput());
                    }
                    case "set_flag" -> state.putBoolean("Flag/"+a.id,true);
                    case "trigger_event", "reset_event" -> {
                        var anchor=EventSite.find(level,at);
                        if (anchor==null || !anchor.id().equals(a.id))
                            throw new IllegalArgumentException("Missing linked controller "+a.id);
                        var target=Objects.requireNonNull(AddonEvents.events.get(a.id));
                        var linked=AddonEvents.progress(level,at,a.id,target,Objects.requireNonNull(player));
                        if (linked.getBoolean("Suspended") || linked.contains("Encounter"))
                            throw new IllegalStateException("Active or recursive event link");
                        if (a.type.equals("reset_event")) {
                            linked.remove("Done");
                            linked.remove("Ready");
                            linked.remove("Due");
                            AddonEvents.dirty(level);
                        } else AddonEvents.evaluate(anchor,target,player,false,true);
                    }
                    case "spawn_caravan" -> {
                        var config=Objects.requireNonNull(definitions.get(a.id));
                        if ("nearest_village".equals(a.destination)) {
                            var village=CaravanVisits.nearest(data,at);
                            if (village==null) throw new IllegalStateException("No registered village");
                            CaravanVisits.request(level,data,village,a.id,a.profile);
                            break;
                        }
                        if (!config.trigger.equals("caravan") || CaravanVisits.attempt(level,data,at,config,now,true,false,a.profile)
                                !=CaravanVisits.Result.SPAWNED) throw new IllegalStateException("Caravan unavailable");
                    }
                    case "spawn_encounter" -> EventGroups.spawn(level,at,a.id,state);
                    case "spawn_influence" -> EventInfluences.start(level,at,a.id);
                    case "start_fishing_influence","stop_fishing_influence" -> {
                        var actor=Objects.requireNonNull(player,"Fishing influence requires a triggering player");
                        var profile=ResourceLocation.parse(a.id);
                        var key=UUID.nameUUIDFromBytes((level.dimension().location()+"/"+pos.asLong()+"/"
                                +actor.getUUID()+"/"+profile).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                        if (a.type.equals("start_fishing_influence"))
                            fishing.activate(level,new porker.pp_legendarydungeons.api.worldevents.FishingInfluenceApi.Activation(
                                    key,actor.getUUID(),profile,new porker.pp_legendarydungeons.api.worldevents.WorldEventTypes.Location(level.dimension(),at)));
                        else fishing.revoke(level,key);
                    }
                    case "place_structure" -> EventGroups.place(level,at,a.id,state,false);
                    case "restore_structure" -> EventGroups.place(level,at,a.id,state,true);
                    case "loot" -> loot(level,at,a.id);
                    case "message" -> level.players().stream().filter(p -> at.distToCenterSqr(p.position())<=d.radius*d.radius)
                            .forEach(p -> p.displayClientMessage(net.minecraft.network.chat.Component.translatable(a.id),true));
                    case "pokemon" -> porker.pp_legendarydungeons.pokemon.spawn.PokemonSpawnService.spawnProfile(
                            level,ResourceLocation.parse(a.id),point.x,point.y,point.z,0,0).orElseThrow();
                    case "mob" -> {
                        var role = porker.pp_legendarydungeons.features.dungeon_combat.DungeonCombatSpawns.enrollment(
                                level,at,ResourceLocation.parse(a.behavior),"",false,false);
                        Objects.requireNonNull(porker.pp_legendarydungeons.features.dungeon_combat.DungeonCombatSpawns
                                .spawnMob(level,point,0,0,ResourceLocation.parse(a.id),role));
                    }
                    default -> throw new IllegalArgumentException("Unknown action "+a.type);
                }
                applied=true;
            }
            // Emit feedback only once the placement or encounter has succeeded.
            for (var a : actions) if (a.effect()) EventEffects.play(level,pos,player,d.radius,a);
            state.putLong("Next",now+d.cooldown);
            state.remove("Suspended");
            if (d.trigger.equals("move")) level.levelEvent(2001,pos,Block.getId(level.getBlockState(pos)));
            return true;
        } catch (EventGroups.Deferred blocked) {
            if (applied) {
                LegendaryDungeons.LOGGER.warn("Suspended partially applied event at {} to prevent duplicate actions",pos);
                return false;
            }
            state.remove("Suspended");
            state.putLong("Due",level.getGameTime()+100);
            return false;
        } catch (RuntimeException ex) {
            LegendaryDungeons.LOGGER.error("Suspended failed event at {}",pos,ex);
            return false;
        }
    }

    private static void loot(ServerLevel level, BlockPos surface, String id) {
        var table = level.getServer().reloadableRegistries().getLootTable(
                ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.parse(id)));
        if (table == net.minecraft.world.level.storage.loot.LootTable.EMPTY)
            throw new IllegalArgumentException("Unknown loot table "+id);
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, surface.getCenter())
                .create(LootContextParamSets.CHEST);
        var rewards = table.getRandomItems(params);
        rewards.forEach(stack -> Block.popResource(level, surface, stack));
    }
}
