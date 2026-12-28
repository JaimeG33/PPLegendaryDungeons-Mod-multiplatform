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
    record Definition(String trigger, String move, int radius, int cooldown, String loot,
                      double chance, int minSkip, int maxSkip, int stay, int followersMin,
                      int followersMax, int spacing, String template, int moon, String target, List<Action> actions,
                      List<Offset> crew, String behavior) {}
    record Offset(int x, int y, int z) {
        boolean onDeck() { return x>=0 && x<=8 && y>=1 && y<=8 && z>=0 && z<=15; }
    }
    record Action(String type, String id, String behavior, int x, int y, int z) {}
    static final Set<EventBlock.Anchor> loaded = new LinkedHashSet<>();
    static final Map<String, Definition> definitions = new HashMap<>();
    private static final Gson GSON = new Gson();

    private WorldEvents() { super(GSON, "world_events"); }

    public static void register() {
        ReloadListenerRegistry.register(PackType.SERVER_DATA, new WorldEvents(),
                ResourceLocation.parse("pp_legendarydungeons:world_events"));
        LifecycleEvent.SERVER_STOPPED.register(server -> loaded.clear());
        EventCommands.register();
        PirateEvent.register();
        DefeatEvents.register();
    }

    @Override protected void apply(Map<ResourceLocation, JsonElement> resources, ResourceManager manager,
                                   ProfilerFiller profiler) {
        definitions.clear();
        resources.forEach((id, json) -> {
            try {
                if (!json.getAsJsonObject().has("chance")) json.getAsJsonObject().addProperty("chance",1);
                if (!json.getAsJsonObject().has("moon")) json.getAsJsonObject().addProperty("moon", -1);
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
        for (ServerLevel level : server.getAllLevels()) {
            EventData data = EventData.get(level);
            long now = day(level);
            boolean dawn = data.root.contains("Day") && now > data.root.getLong("Day");
            if (dawn || !data.root.contains("Day")) {
                data.root.putLong("Day", now);
                data.setDirty();
            }
            if (!dawn && tick % 20 != 0) continue;
            try {
                CaravanVisits.update(level, data, now, dawn);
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
                            if (dawn) CaravanVisits.attempt(level, data, pos, d, now, false);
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
        boolean inside = !level.getEntitiesOfClass(PokemonEntity.class, new AABB(surface).inflate(d.radius),
                p -> EnvironmentalMoves.matchesSite(p, level, surface, d.move, d.radius)).isEmpty();
        if (inside == state.getBoolean("Inside")) return;
        state.putBoolean("Inside", inside);
        data.setDirty();
        if (!inside || now < state.getLong("Next")) return;
        if (roll(level,d)) activate(level,data,state,pos,d,now);
    }

    private static boolean outputsValid(Definition d) {
        if (d.cooldown<1) return false;
        if (d.loot!=null && ResourceLocation.tryParse(d.loot)==null) return false;
        if (d.actions==null || d.actions.isEmpty()) return d.loot!=null;
        for (var a : d.actions) {
            if (a.type.equals("excavate")) {
                if (d.actions.size()!=1 || d.loot!=null || Math.abs((long)a.x)>32 || Math.abs((long)a.y)>32
                        || Math.abs((long)a.z)>32) return false;
                continue;
            }
            if (!Set.of("loot","pokemon","mob","message").contains(a.type) || a.id==null
                    || !a.type.equals("message") && ResourceLocation.tryParse(a.id)==null
                    || a.type.equals("mob") && (a.behavior==null || ResourceLocation.tryParse(a.behavior)==null)
                    || Math.abs((long)a.x)>32 || Math.abs((long)a.y)>32 || Math.abs((long)a.z)>32) return false;
        }
        return true;
    }

    static boolean activate(ServerLevel level, EventData data, CompoundTag state, BlockPos pos,
                            Definition d, long now) {
        if (state.getBoolean("Suspended")) return false;
        List<Action> actions = new ArrayList<>();
        if (d.loot!=null) actions.add(new Action("loot",d.loot,null,0,1,0));
        if (d.actions!=null) actions.addAll(d.actions);
        if (actions.isEmpty()) return false;
        for (var a : actions) {
            var at = pos.offset(a.x,a.y,a.z);
            if (!level.hasChunkAt(at) || !level.getWorldBorder().isWithinBounds(at)
                    || level.isOutsideBuildHeight(at)) return false;
            if ((a.type.equals("pokemon") || a.type.equals("mob")) &&
                    (!level.getBlockState(at).isAir() || !level.getBlockState(at.above()).isAir())) return false;
        }
        state.putBoolean("Suspended",true);
        data.setDirty();
        try {
            for (var a : actions) {
                BlockPos at = pos.offset(a.x,a.y,a.z);
                Vec3 point = Vec3.atBottomCenterOf(at);
                switch (a.type) {
                    case "excavate" -> {
                        if (!EnvironmentalMoves.startExcavation(level,at)) {
                            state.remove("Suspended");
                            return false;
                        }
                    }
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
                }
            }
            state.putLong("Next",now+d.cooldown);
            state.remove("Suspended");
            if (d.trigger.equals("move")) level.levelEvent(2001,pos,Block.getId(level.getBlockState(pos)));
            return true;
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
