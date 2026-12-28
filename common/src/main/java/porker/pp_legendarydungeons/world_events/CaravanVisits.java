package porker.pp_legendarydungeons.world_events;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.horse.TraderLlama;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import porker.pp_legendarydungeons.features.wtraders.CaravanTrader;
import porker.pp_legendarydungeons.features.wtraders.json.*;
import porker.pp_legendarydungeons.features.wtraders.natural.NaturalWanderingTraderService;
import porker.pp_legendarydungeons.features.wtraders.runtime.WTraderProfileOfferFactory;
import java.util.*;
import porker.pp_legendarydungeons.api.worldevents.CaravanApi.Destination;
import porker.pp_legendarydungeons.api.worldevents.WorldEventTypes.Location;

final class CaravanVisits {
    private static final String ID = "pp_legendarydungeons:caravan";
    private static final ResourceLocation TABLE = ResourceLocation.parse(ID);

    record Profile(String biome,String mount,String follower_selection_table,String lead_selection_table,
                   String cargo_loot_table,int weight,Integer followersMin,Integer followersMax,
                   Integer max_map_traders,Integer llamas,Integer stay,boolean automatic) {}

    static Profile select(ServerLevel level,BlockPos pos,String requested) {
        if (requested!=null) return EventGroups.read("caravan_profiles/"+requested,Profile.class);
        Profile selected=null;
        double total=0;
        for (var entry:AddonEvents.profiles.entrySet()) {
            if (!entry.getKey().startsWith("caravan_profiles/")) continue;
            var profile=AddonEvents.JSON.fromJson(entry.getValue(),Profile.class);
            if (!profile.automatic || profile.weight<=0) continue;
            if (profile.biome!=null && !(profile.biome.startsWith("#") ?
                    level.getBiome(pos).is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BIOME,
                            ResourceLocation.parse(profile.biome.substring(1)))) :
                    level.getBiome(pos).is(ResourceLocation.parse(profile.biome)))) continue;
            total+=profile.weight;
            if (level.random.nextDouble()*total<profile.weight) selected=profile;
        }
        return selected;
    }

    enum Result {
        SPAWNED("Caravan arrived"), ACTIVE("A caravan is already active nearby."),
        SKIPPED("No arrival today."), SITE("No loaded open, dry ground for the group. Try a wider clearing."),
        MOUNT("The mount could not fit or load its profile. Check overhead clearance and mount profiles."),
        TRADER("Could not spawn a wandering trader."), OFFERS("No usable follower offers. Check the caravan WTrader selection table."),
        LLAMA("Could not spawn both trader llamas.");

        final String message;
        Result(String message) { this.message = message; }
    }

    static BlockPos nearest(EventData data,BlockPos pos) {
        return data.root.getAllKeys().stream().filter(k->k.startsWith(ID+"/"))
                .map(data.root::getCompound).filter(t->t.contains("Bounds"))
                .map(t->BlockPos.of(t.getLong("Pos"))).min(Comparator.comparingDouble(pos::distSqr)).orElse(null);
    }

    static void request(ServerLevel level,EventData data,BlockPos pos,String id,String profile) {
        if (!data.root.contains("Requests")) data.root.put("Requests",new CompoundTag());
        var request=new CompoundTag();
        request.putString("Id",id);
        if (profile!=null) request.putString("Profile",profile);
        request.putLong("Pos",pos.asLong());
        request.putLong("Expires",level.getGameTime()+24000);
        data.root.getCompound("Requests").put(Long.toString(pos.asLong()),request);
        data.setDirty();
    }

    static void update(ServerLevel level, EventData data, long now, boolean dawn) {
        var requests=data.root.getCompound("Requests");
        for (var key:List.copyOf(requests.getAllKeys())) {
            var req=requests.getCompound(key);
            var pos=BlockPos.of(req.getLong("Pos"));
            var config=WorldEvents.definitions.get(req.getString("Id"));
            if (level.getGameTime()<req.getLong("Expires")) {
                if (config==null || !level.hasChunkAt(pos) || !WorldEvents.near(level,pos,config.radius())
                        || level.getGameTime()<req.getLong("Retry")) continue;
                req.putLong("Retry",level.getGameTime()+200);
                if (attempt(level,data,pos,config,now,true,false,req.contains("Profile")?req.getString("Profile"):null)
                        !=Result.SPAWNED) continue;
            }
            requests.remove(key);
            data.setDirty();
        }
        if (!data.root.contains("Visits")) data.root.put("Visits", new CompoundTag());
        var visits = data.root.getCompound("Visits");
        for (String key : List.copyOf(visits.getAllKeys())) {
            var visit = visits.getCompound(key);
            if (visit.contains("Members")) guide(level, data, visit, now);
            // Missing UUIDs include dead members. Retire the visit after its cooldown.
            // Remaining unloaded traders retain a native lifetime as a fallback.
            if (now>=visit.getLong("Next") && visit.contains("Members")
                    && visit.getCompound("Members").getAllKeys().stream()
                    .noneMatch(id -> level.getEntity(UUID.fromString(id)) instanceof WanderingTrader t && t.isTrading()))
                visit.remove("Members");
            if (!visit.contains("Members") && now >= visit.getLong("Next")) {
                visits.remove(key);
                data.setDirty();
            }
        }
        var d = WorldEvents.definitions.get(ID);
        if (!dawn || d == null) return;
        // Only inspect already loaded start chunks in the players' vicinity.
        Set<Long> checked = new HashSet<>();
        Map<BlockPos,Destination> destinations=new LinkedHashMap<>();
        int range = d.radius() / 16 + 2;
        for (var player : level.players()) {
            if (player.isSpectator()) continue;
            var center = player.chunkPosition();
            for (int x = center.x - range; x <= center.x + range; x++)
                for (int z = center.z - range; z <= center.z + range; z++) {
                    if (!checked.add(net.minecraft.world.level.ChunkPos.asLong(x, z))) continue;
                    var chunk = level.getChunkSource().getChunkNow(x,z);
                    if (chunk == null) continue;
                    for (var start : chunk.getAllStarts().values()) {
                        if (!start.isValid() || !level.registryAccess().registryOrThrow(
                                net.minecraft.core.registries.Registries.STRUCTURE).wrapAsHolder(start.getStructure())
                                .is(StructureTags.VILLAGE)) continue;
                        var first = start.getPieces().getFirst();
                        if (first instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece piece
                                && piece.getElement().toString().contains("/zombie/")) continue;
                        var pos = first.getBoundingBox().getCenter();
                        if (!level.hasChunkAt(pos) || !WorldEvents.near(level, pos, d.radius())) continue;
                        var bounds = start.getBoundingBox();
                        var site = data.site(ID, pos);
                        site.putIntArray("Bounds", new int[]{bounds.minX(),bounds.minZ(),bounds.maxX(),bounds.maxZ()});
                        data.setDirty();
                        destinations.putIfAbsent(pos,new Destination(
                                ResourceLocation.fromNamespaceAndPath("minecraft","village/"+pos.asLong()),
                                new Location(level.dimension(),pos),pos,bounds));
                    }
                }
        }
        for (var player:level.players()) {
            if (player.isSpectator() || !player.isAlive()) continue;
            for (var destination:WorldEvents.caravans.nearby(level,player.blockPosition(),d.radius())) {
                var pos=destination.villageStart()!=null?destination.villageStart():destination.location().position();
                destinations.put(pos,destination);
                if (destination.villageBounds()!=null) {
                    var b=destination.villageBounds();
                    data.site(ID,pos).putIntArray("Bounds",new int[]{b.minX(),b.minZ(),b.maxX(),b.maxZ()});
                    data.setDirty();
                }
            }
        }
        for (var site:WorldEvents.loaded) {
            if (!(site instanceof EventBlock.Anchor anchor) || anchor.getLevel()!=level
                    || !anchor.getBlockState().is(porker.pp_legendarydungeons.setup.ModBlocks.POST.get())) continue;
            var pos=anchor.getBlockPos();
            if (!WorldEvents.near(level,pos,d.radius())) continue;
            boolean covered=destinations.values().stream().anyMatch(v->v.villageBounds()!=null
                    && v.villageBounds().isInside(pos));
            if (!covered) destinations.putIfAbsent(pos,new Destination(
                    ResourceLocation.fromNamespaceAndPath("pp_legendarydungeons","post/"+pos.asLong()),
                    new Location(level.dimension(),pos),null,null));
        }
        for (var destination:destinations.values()) {
            var pos=destination.villageStart()!=null?destination.villageStart():destination.location().position();
            if (level.hasChunkAt(pos) && WorldEvents.near(level,pos,d.radius()))
                attempt(level,data,pos,d,now,false,false,null,destination);
        }
    }

    static Result attempt(ServerLevel level, EventData data, BlockPos pos, WorldEvents.Definition d,
                          long now, boolean force) {
        return attempt(level, data, pos, d, now, force, false);
    }

    static Result attempt(ServerLevel level, EventData data, BlockPos pos, WorldEvents.Definition d,
                          long now, boolean force, boolean local) {
        return attempt(level,data,pos,d,now,force,local,null);
    }

    static Result attempt(ServerLevel level, EventData data, BlockPos pos, WorldEvents.Definition d,
                          long now, boolean force, boolean local, String requested) {
        return attempt(level,data,pos,d,now,force,local,requested,null);
    }

    private static Result attempt(ServerLevel level, EventData data, BlockPos pos, WorldEvents.Definition d,
                          long now, boolean force, boolean local, String requested,Destination destination) {
        if (!data.root.contains("Visits")) data.root.put("Visits", new CompoundTag());
        var visits = data.root.getCompound("Visits");
        for (var key : visits.getAllKeys()) {
            var other = visits.getCompound(key);
            if (BlockPos.of(other.getLong("Pos")).distSqr(pos) <= (double)d.spacing()*d.spacing()
                    && (other.contains("Members") || !force && now < other.getLong("Next"))) return Result.ACTIVE;
        }
        var visit = new CompoundTag();
        visit.putLong("Pos", pos.asLong());
        visit.putLong("Next", now+1);
        // A failed operator attempt must not shorten an existing regional cooldown.
        if (!force) visits.put(Long.toString(pos.asLong()), visit);
        data.setDirty();
        if (!force) {
            double chance=destination==null?d.chance():WorldEvents.caravans.chance(level,destination,d.chance());
            if (d.moon()>=0 && level.getServer().overworld().getMoonPhase()!=d.moon()
                    || level.random.nextDouble()>=chance) return Result.SKIPPED;
        }
        int[] bounds = data.site(ID,pos).getIntArray("Bounds");
        Profile profile=select(level,pos,requested);
        int min=profile!=null && profile.followersMin!=null ? profile.followersMin:d.followersMin();
        int max=profile!=null && profile.followersMax!=null ? profile.followersMax:d.followersMax();
        int llamas=profile!=null && profile.llamas!=null ? profile.llamas:2;
        int stay=profile!=null && profile.stay!=null ? profile.stay:d.stay();
        if (min<0 || max<min || max>8 || llamas<0 || llamas>4 || stay<1) return Result.OFFERS;
        int count=min+level.random.nextInt(max-min+1);
        int first = level.random.nextInt(8);
        Result failure = Result.SITE;
        int mountAttempts = 0;
        for (int i=0; i<24; i++) {
            double angle = (first+i)*Math.PI/4 + (i/8)*Math.PI/12;
            int radius = local ? 5+i/8*3 : 32+i/8*8;
            int x = pos.getX()+(int)Math.round(radius*Math.cos(angle));
            int z = pos.getZ()+(int)Math.round(radius*Math.sin(angle));
            if (!local && bounds.length == 4) {
                if (Math.abs(Math.cos(angle)) > 0.6) x = Math.cos(angle)<0 ? bounds[0]-6 : bounds[2]+6;
                else z = Math.sin(angle)<0 ? bounds[1]-6 : bounds[3]+6;
            }
            BlockPos base = new BlockPos(x,pos.getY(),z);
            if (!level.hasChunksAt(base.offset(-7,0,-7),base.offset(7,0,7))) continue;
            List<BlockPos> spots = new ArrayList<>();
            for (int n=-1; n<12 && spots.size()<count+1+llamas; n++) {
                double a = n*Math.PI/6;
                var spot = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        n<0 ? base : base.offset((int)Math.round(4*Math.cos(a)),0,(int)Math.round(4*Math.sin(a))));
                if (!level.getFluidState(spot.below()).isEmpty() || !level.getBlockState(spot.below()).isSolid()
                        || !level.getFluidState(spot).isEmpty() || !level.getFluidState(spot.above()).isEmpty()
                        || !level.noCollision(new net.minecraft.world.phys.AABB(spot).expandTowards(0,1,0))
                        || !level.getWorldBorder().isWithinBounds(spot)
                        || n>=0 && Math.abs(spot.getY()-spots.getFirst().getY())>2) {
                    if (n<0) break;
                    continue;
                }
                spots.add(spot);
            }
            if (spots.size()!=count+1+llamas) continue;
            failure = spawn(level, spots, visit,profile,llamas);
            if (failure==Result.MOUNT && ++mountAttempts<4) continue;
            if (failure!=Result.SPAWNED) return failure;
            visits.put(Long.toString(pos.asLong()), visit);
            visit.putLong("Arrival",spots.getFirst().asLong());
            long end = now+stay;
            for (String id : visit.getCompound("Members").getAllKeys()) {
                if (level.getEntity(UUID.fromString(id)) instanceof WanderingTrader trader) {
                    trader.setDespawnDelay((int)Math.min(Integer.MAX_VALUE, 24000L*(stay+1L)));
                    trader.addTag("pp_visit_end_"+end);
                }
            }
            visit.putLong("End", end);
            visit.putLong("Next", WorldEvents.next(level,d,end));
            level.players().stream().filter(p -> pos.distToCenterSqr(p.position())<=d.radius()*d.radius())
                    .forEach(p -> p.displayClientMessage(Component.translatable("event.pp_legendarydungeons.caravan"),true));
            return Result.SPAWNED;
        }
        return failure;
    }

    private static Result spawn(ServerLevel level, List<BlockPos> spots, CompoundTag visit,Profile profile,int llamas) {
        ResourceLocation table=profile!=null && profile.follower_selection_table!=null ?
                ResourceLocation.parse(profile.follower_selection_table):TABLE;
        int mapLimit=profile!=null && profile.max_map_traders!=null ? profile.max_map_traders:1;
        List<Entity> created = new ArrayList<>();
        try {
            var leader = EntityType.WANDERING_TRADER.spawn(level, spots.getFirst(), MobSpawnType.EVENT);
            if (leader == null) return Result.TRADER;
            created.add(leader);
            leader.addTag(NaturalWanderingTraderService.COMMAND_CARAVAN);
            // Trader llamas mirror this countdown minus one. The visit clock owns earlier departures.
            leader.setDespawnDelay(48000);
            if (profile!=null && profile.lead_selection_table!=null) leader.addTag("eld_table/"+profile.lead_selection_table);
            var mount = CaravanTrader.attachEventMount(level,leader,spots.getFirst(),
                    profile==null ? null : profile.mount, profile==null ? null : profile.cargo_loot_table);
            if (mount == null) return Result.MOUNT;
            created.add(mount);
            Set<String> used = new HashSet<>();
            int maps = 0;
            for (int i=1+llamas;i<spots.size();i++) {
                var trader = EntityType.WANDERING_TRADER.spawn(level,spots.get(i),MobSpawnType.EVENT);
                if (trader == null) return Result.TRADER;
                created.add(trader);
                trader.setDespawnDelay(48000);
                boolean pickMap = maps<mapLimit && WTraderJsonProfileSelector.pickTopLevelResult(level.random,table)
                        .orElse("").equals("custom_map");
                boolean ready = false;
                for (int retry=0; retry<10 && !ready; retry++) {
                    var selected = pickMap && retry==0 ? WTraderJsonProfileSelector.pickMapProfile(level.random,table)
                            : WTraderJsonProfileSelector.pickNoMapProfile(level.random,table);
                    if (selected.isEmpty()) continue;
                    var chosen = selected.get();
                    if (retry<8 && used.contains(chosen.id)) continue;
                    var offers = WTraderProfileOfferFactory.createOffers(level,trader,chosen);
                    if (offers.isEmpty() || offers.get().isEmpty()) continue;
                    trader.getOffers().clear();
                    trader.getOffers().addAll(offers.get());
                    trader.addTag("pp_custom_trader");
                    if (chosen.displayName != null) trader.setCustomName(Component.literal(chosen.displayName));
                    used.add(chosen.id);
                    if ("custom_map".equals(selected.get().traderType)) maps++;
                    ready = true;
                }
                if (!ready) return Result.OFFERS;
            }
            for (int i=1;i<=llamas;i++) {
                var llama = EntityType.TRADER_LLAMA.spawn(level,spots.get(i),MobSpawnType.EVENT);
                if (llama == null) return Result.LLAMA;
                created.add(llama);
            }
            CompoundTag members = new CompoundTag();
            for (Entity entity : created) {
                if (entity instanceof TraderLlama llama) llama.setLeashedTo(mount,true);
                members.putString(entity.getUUID().toString(),entity==leader?"lead":entity==mount?"mount":"extra");
            }
            visit.putUUID("Lead",leader.getUUID());
            visit.putUUID("Mount",mount.getUUID());
            visit.put("Members",members);
            return Result.SPAWNED;
        } finally {
            if (!visit.contains("Members")) created.forEach(Entity::discard);
        }
    }

    private static void guide(ServerLevel level, EventData data, CompoundTag visit, long now) {
        var members = visit.getCompound("Members");
        var leader = level.getEntity(visit.getUUID("Lead"));
        var mount = level.getEntity(visit.getUUID("Mount"));
        var pos = BlockPos.of(visit.getLong(visit.contains("Camp") ? "Camp" : "Pos"));
        boolean expired = now>=visit.getLong("End");
        if (expired && members.getAllKeys().stream().anyMatch(id ->
                level.getEntity(UUID.fromString(id)) instanceof WanderingTrader t && t.isTrading())) return;
        for (String id : List.copyOf(members.getAllKeys())) {
            Entity entity = level.getEntity(UUID.fromString(id));
            if (!(entity instanceof Mob mob)) continue;
            if (mob instanceof PokemonEntity pokemon && (pokemon.getPokemon().isPlayerOwned()
                    || !pokemon.getPokemon().getPersistentData().hasUUID("pp_legendarydungeons:trader_rider"))) {
                members.remove(id);
                data.setDirty();
                continue;
            }
            if (expired) {
                if (!(mob instanceof TraderLlama llama) || llama.getLeashHolder()==mount && mount!=null)
                    mob.discard();
                members.remove(id);
                data.setDirty();
                continue;
            }
            if (mob.isPassenger() || mob instanceof TraderLlama || mob instanceof WanderingTrader trader && trader.isTrading()) continue;
            if (mob instanceof PokemonEntity pokemon && (pokemon.isBusy() || pokemon.isBattling() || pokemon.isSleeping()
                    || pokemon.getBrain().hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.AVOID_TARGET)
                    || pokemon.getBrain().hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.ATTACK_TARGET)))
                continue;
            if (mob == mount && (!(leader instanceof WanderingTrader t) || t.isTrading()
                    || t.getVehicle()!=mount || mob.getTarget()!=null)) continue;
            boolean follow = mob!=mount && mob!=leader && leader!=null;
            if (!level.hasChunkAt(pos)) continue;
            Vec3 target = follow ? leader.position() : Vec3.atBottomCenterOf(
                    level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,pos));
            if (mob.distanceToSqr(target)<=(follow?36:256) || !level.hasChunkAt(BlockPos.containing(target))) continue;
            // Walk toward distant stops in short segments. Only try side paths after a blocked approach.
            Vec3 delta = target.subtract(mob.position());
            Vec3 waypoint = delta.length()>12 ? mob.position().add(delta.normalize().scale(12)) : target;
            if (level.hasChunkAt(BlockPos.containing(waypoint)) &&
                    mob.getNavigation().moveTo(waypoint.x,waypoint.y,waypoint.z,1.05)) continue;
            if (mob!=mount) continue;
            int misses = visit.getInt("Misses")+1;
            visit.putInt("Misses",misses);
            data.setDirty();
            if (misses>=30) {
                visit.putLong("Camp",mob.blockPosition().asLong());
                visit.remove("Misses");
                continue;
            }
            var side = BlockPos.containing(waypoint).offset(level.random.nextInt(11)-5,0,level.random.nextInt(11)-5);
            if (level.hasChunkAt(side)) {
                var alternate = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,side);
                mob.getNavigation().moveTo(alternate.getX()+0.5,alternate.getY(),alternate.getZ()+0.5,1);
            }
        }
        if (members.isEmpty()) visit.remove("Members");
    }
}
