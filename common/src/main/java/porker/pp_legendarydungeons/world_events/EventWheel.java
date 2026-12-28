package porker.pp_legendarydungeons.world_events;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import dev.architectury.utils.Env;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import porker.pp_legendarydungeons.moves.EnvironmentalMoves;

import java.util.*;

public final class EventWheel {
    private static final Map<ServerPlayer,Snapshot> sent=new WeakHashMap<>();

    public record Offer(UUID pokemon,BlockPos pos,String move,UUID marker) {
        void write(net.minecraft.network.FriendlyByteBuf buf) {
            buf.writeUUID(pokemon);
            buf.writeBlockPos(pos);
            buf.writeUtf(move,128);
            buf.writeBoolean(marker!=null);
            if (marker!=null) buf.writeUUID(marker);
        }
        static Offer read(net.minecraft.network.FriendlyByteBuf buf) {
            return new Offer(buf.readUUID(),buf.readBlockPos(),buf.readUtf(128),buf.readBoolean()?buf.readUUID():null);
        }
    }

    public record Snapshot(List<Offer> offers) implements CustomPacketPayload {
        public static final Type<Snapshot> TYPE=new Type<>(ResourceLocation.parse("pp_legendarydungeons:event_moves"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Snapshot> CODEC=StreamCodec.of(
                (buf,msg)->buf.writeCollection(msg.offers,(b,o)->o.write(b)),
                buf->new Snapshot(buf.readList(Offer::read)));
        @Override public Type<Snapshot> type() { return TYPE; }
    }

    public record Use(Offer offer) implements CustomPacketPayload {
        static final Type<Use> TYPE=new Type<>(ResourceLocation.parse("pp_legendarydungeons:use_event_move"));
        static final StreamCodec<RegistryFriendlyByteBuf,Use> CODEC=StreamCodec.of(
                (buf,msg)->msg.offer.write(buf),buf->new Use(Offer.read(buf)));
        @Override public Type<Use> type() { return TYPE; }
    }

    static boolean enabled(AddonEvents.Trigger trigger) {
        return "move".equals(trigger.type()) && ("wheel".equals(trigger.activation())
                || "interact_or_wheel".equals(trigger.activation()));
    }

    static void register() {
        if (Platform.getEnvironment()==Env.SERVER) NetworkManager.registerS2CPayloadType(Snapshot.TYPE,Snapshot.CODEC);
        NetworkManager.registerReceiver(NetworkManager.Side.C2S,Use.TYPE,Use.CODEC,
                (msg,ctx)->ctx.queue(()->{
                    if (!(ctx.getPlayer() instanceof ServerPlayer player)) return;
                    var level=player.serverLevel();
                    var offer=msg.offer;
                    var last=sent.get(player);
                    if (last==null || !last.offers.contains(offer) || !level.hasChunkAt(offer.pos)
                            || !(level.getEntity(offer.pokemon) instanceof PokemonEntity pokemon)) return;
                    EventSite site=offer.marker==null ? EventSite.find(level,offer.pos) :
                            WorldEvents.loaded.stream().filter(s->s instanceof EventSite.Marker m
                                    && m.entity().getUUID().equals(offer.marker) && m.getLevel()==level
                                    && m.getBlockPos().equals(offer.pos) && !m.isRemoved()).findFirst().orElse(null);
                    if (site==null || !site.permits(player)) return;
                    var spec=AddonEvents.events.get(site.id());
                    if (spec!=null && enabled(spec.trigger()) && offer.move.equals(spec.trigger().move()))
                        AddonEvents.evaluate(site,spec,player,false,false,pokemon);
                }));
    }

    private static final Map<EventSite,Long> retry=new WeakHashMap<>();
    static void invalidate() { NearbySites.clear(); retry.clear(); sent.clear(); }
    static void clear() { invalidate(); }

    static void refresh(ServerLevel level) {
        Map<ServerPlayer,List<Offer>> byPlayer=new HashMap<>();
        var index=NearbySites.wheel(level);
        var nearby=new LinkedHashSet<EventSite>();
        for (var player:level.players()) {
            if (player.isSpectator() || !player.isAlive()) continue;
            for (var site:index.at(player.blockPosition())) {
                var spec=AddonEvents.events.get(site.id());
                if (spec==null) continue;
                int radius=spec.trigger().radius();
                if (site.getBlockPos().distToCenterSqr(player.position())<=radius*radius) nearby.add(site);
            }
        }
        for (var site:nearby) {
            if (retry.getOrDefault(site,0L)>level.getGameTime()) continue;
            if (site.getLevel()!=level || site.isRemoved()) continue;
            var spec=AddonEvents.events.get(site.id());
            if (spec==null || !enabled(spec.trigger())) continue;
            var pos=site.getBlockPos();
            try {
                if (!level.hasChunkAt(pos)) continue;
                collect(level,site,spec,byPlayer);
            } catch (RuntimeException ex) {
                porker.pp_legendarydungeons.LegendaryDungeons.LOGGER.error("Wheel lookup failed for {} at {} in {}. Retrying in 30 seconds",site.id(),pos,level.dimension(),ex);
                retry.put(site,level.getGameTime()+600);
            }
        }
        for (var player:level.players()) {
            var list=byPlayer.get(player);
            // Send an empty initial snapshot too, clearing stale offers after respawn.
            if (list!=null) list.sort(Comparator.comparingDouble(o->o.pos.distToCenterSqr(player.position())));
            var snapshot=new Snapshot(list==null ? List.of() : List.copyOf(list));
            if (!snapshot.equals(sent.get(player))) {
                sent.put(player,snapshot);
                NetworkManager.sendToPlayer(player,snapshot);
            }
        }
    }

    private static void collect(ServerLevel level,EventSite site,AddonEvents.Spec spec,
                                Map<ServerPlayer,List<Offer>> byPlayer) {
        var t=spec.trigger();
        var pos=site.getBlockPos();
        for (var mon:level.getEntitiesOfClass(PokemonEntity.class,new AABB(pos.above()).inflate(t.radius()))) {
            var player=mon.getPokemon().getOwnerPlayer();
            if (player==null || !site.permits(player) || player.isSpectator() || pos.distToCenterSqr(player.position())>t.radius()*t.radius()
                    || !EnvironmentalMoves.matchesSite(mon,level,pos.above(),t.move(),t.radius())) continue;
            var state=AddonEvents.progress(level,pos,site.progressId(),spec,player);
            if (state.getBoolean("Done") || state.getBoolean("Suspended") || state.contains("Encounter") || state.contains("PendingCrew")
                    || level.getGameTime()<state.getLong("Due")
                    || spec.cooldown()!=null && spec.cooldown().clock(level)<state.getLong("Ready")) continue;
            // Random conditions must roll only at activation.
            if (!new AddonEvents.Context(level,pos,player,state,true).matches(spec.conditions())) continue;
            byPlayer.computeIfAbsent(player,k->new ArrayList<>()).add(new Offer(mon.getUUID(),pos,t.move(),
                    site instanceof EventSite.Marker m ? m.entity().getUUID() : null));
        }
    }
}
