package porker.pp_legendarydungeons.world_events;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.EntityEvent;
import kotlin.Unit;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import java.util.List;

final class DefeatEvents {
    static void register() {
        EntityEvent.LIVING_DEATH.register((victim, source) -> {
            if (victim.level() instanceof ServerLevel level) {
                var id=victim.getUUID();
                level.getServer().tell(new TickTask(level.getServer().getTickCount()+1,()->{
                    if (victim.isDeadOrDying()) WorldEvents.encounters.defeated(level,id);
                }));
            }
            creditFishingDefeat(victim);
            if (victim.level() instanceof ServerLevel level && source.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)
                EventGroups.credit(level,victim,player.getUUID());
            enqueue(victim, false);
            return EventResult.pass();
        });
        CobblemonEvents.BATTLE_VICTORY.subscribe(Priority.NORMAL, event -> {
            if (!event.getWasWildCapture()) for (var player:event.getBattle().getPlayers()) {
                if (event.getWinners().stream().noneMatch(a->a.getUuid().equals(player.getUUID()))) continue;
                for (var loser:event.getLosers()) for (var mon:loser.getPokemonList()) {
                    var target=mon.getOriginalPokemon().getUuid();
                    EventGroups.battleVictory(player.serverLevel(),target,player.getUUID());
                }
            }
            return Unit.INSTANCE;
        });
        CobblemonEvents.POKEMON_CAPTURED.subscribe(Priority.NORMAL, event -> {
            EventGroups.defeat(event.getPlayer().serverLevel(),event.getPokemon().getUuid(),true,event.getPlayer().getUUID());
            return Unit.INSTANCE;
        });
        CobblemonEvents.POKEMON_FAINTED.subscribe(Priority.NORMAL, event -> {
            if (event.getPokemon().getEntity()!=null && event.getPokemon().getEntity().level() instanceof ServerLevel level)
                WorldEvents.fishing.defeated(level,event.getPokemon().getUuid());
            enqueue(event.getPokemon().getEntity(), true);
            return Unit.INSTANCE;
        });
        CobblemonEvents.BATTLE_FAINTED.subscribe(Priority.NORMAL, event -> {
            enqueue(event.getKilled().getEffectedPokemon().getEntity(), true);
            return Unit.INSTANCE;
        });
    }

    // Keep PokemonEntity pattern locals out of the death callback. Architectury
    // recomputes its frames before NeoForge applies Cobblemon's access transformers.
    private static void creditFishingDefeat(LivingEntity victim) {
        if (!(victim instanceof PokemonEntity pokemon)) return;
        if (victim.level() instanceof ServerLevel level)
            WorldEvents.fishing.defeated(level,pokemon.getPokemon().getUuid());
    }

    private static boolean isFaintedPokemon(LivingEntity victim) {
        return victim instanceof PokemonEntity pokemon && pokemon.getPokemon().isFainted();
    }

    private static String defeatTarget(LivingEntity victim) {
        if (victim instanceof PokemonEntity pokemon)
            return pokemon.getPokemon().getSpecies().getResourceIdentifier().toString();
        return BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).toString();
    }

    private static void enqueue(LivingEntity victim, boolean faint) {
        if (victim == null || !(victim.level() instanceof ServerLevel level)) return;
        var point = victim.position();
        var server = level.getServer();
        server.tell(new TickTask(server.getTickCount()+1, () -> {
            if (faint ? !isFaintedPokemon(victim) : !victim.isDeadOrDying()) return;
            EventGroups.defeat(level,EventGroups.memberId(victim),false);
            String target = defeatTarget(victim);
            for (var anchor : List.copyOf(WorldEvents.loaded)) {
                if (anchor.isRemoved() || anchor.getLevel()!=level) continue;
                var d = WorldEvents.definitions.get(anchor.id());
                if (d==null || !d.trigger().equals("defeat") || !target.equals(d.target())) continue;
                var pos = anchor.getBlockPos();
                if (pos.distToCenterSqr(point)>d.radius()*d.radius()) continue;
                var data = EventData.get(level);
                var state = data.site(anchor.id(),pos);
                long now = WorldEvents.day(level);
                if (now<state.getLong("Next") || state.hasUUID("Last") && state.getUUID("Last").equals(victim.getUUID())
                        && level.getGameTime()-state.getLong("LastTick")<40) continue;
                state.putUUID("Last",victim.getUUID());
                state.putLong("LastTick",level.getGameTime());
                data.setDirty();
                if (WorldEvents.roll(level,d)) WorldEvents.activate(level,data,state,pos,d,now);
            }
        }));
    }
}
