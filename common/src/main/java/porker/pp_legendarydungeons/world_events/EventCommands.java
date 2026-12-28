package porker.pp_legendarydungeons.world_events;

import dev.architectury.event.events.common.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import java.util.*;

import static net.minecraft.commands.Commands.*;

final class EventCommands {
    static void register() {
        CommandRegistrationEvent.EVENT.register((dispatcher, registry, env) -> {
            var root = literal("event");
            for (String action : List.of("inspect","trigger","preview","restore","reset","list")) {
                var target = argument("pos", BlockPosArgument.blockPos());
                if (action.equals("reset") || action.equals("restore"))
                    target.then(literal("confirm").executes(ctx -> command(ctx.getSource(),action,
                            BlockPosArgument.getLoadedBlockPos(ctx,"pos"))));
                else target.executes(ctx -> command(ctx.getSource(),action,BlockPosArgument.getLoadedBlockPos(ctx,"pos")));
                root.then(literal(action).then(target));
            }
            dispatcher.register(literal("eld").requires(s -> s.hasPermission(2)).then(root.requires(s -> s.hasPermission(2))));
        });
    }

    private static int command(CommandSourceStack source, String action, BlockPos pos) {
        var level = source.getLevel();
        if (action.equals("list")) {
            for (var a : WorldEvents.loaded) if (a.getLevel()==level && a.getBlockPos().distSqr(pos)<192*192)
                source.sendSuccess(() -> Component.literal(a.id()+" "+a.getBlockPos().toShortString()),false);
            return 1;
        }
        if (!(level.getBlockEntity(pos) instanceof EventBlock.Anchor anchor)) {
            source.sendFailure(Component.literal("Expected an event controller, dig site or post."));
            return 0;
        }
        var data = EventData.get(level);
        var state = data.site(anchor.id(),pos);
        var d = WorldEvents.definitions.get(anchor.id());
        if (action.equals("inspect") || action.equals("preview")) {
            if (d!=null && d.trigger().equals("caravan")) {
                var visits = data.root.getCompound("Visits");
                for (var key : visits.getAllKeys()) {
                    var visit = visits.getCompound(key);
                    if (BlockPos.of(visit.getLong("Pos")).distSqr(pos)<=(double)d.spacing()*d.spacing())
                        source.sendSuccess(() -> Component.literal("Regional visit "+visit),false);
                }
            }
            var summary = state.copy();
            summary.remove("Snapshot");
            source.sendSuccess(() -> Component.literal(summary.toString()),false);
            if (d!=null && action.equals("preview")) {
                source.sendSuccess(() -> Component.literal("Radius "+d.radius()+" blocks. Chance "+d.chance()),false);
            }
            if (d!=null && d.trigger().equals("raid")) for (int i=0;i<3;i++) {
                String message = "Overwrite area "+i+" "+ShipPlacement.bounds(PirateEvent.reserved(state,pos,i));
                source.sendSuccess(() -> Component.literal(message),false);
            }
            return 1;
        }
        if (d==null) return 0;
        long now = WorldEvents.day(level);
        boolean success = false;
        if (action.equals("reset")) {
            if (d.trigger().equals("caravan")) {
                var visits = data.root.getCompound("Visits");
                for (String key : List.copyOf(visits.getAllKeys())) {
                    var visit = visits.getCompound(key);
                    if (BlockPos.of(visit.getLong("Pos")).distSqr(pos)>(double)d.spacing()*d.spacing()) continue;
                    if (visit.contains("Members")) {
                        source.sendFailure(Component.literal("Cannot reset an active caravan."));
                        return 0;
                    }
                    visits.remove(key);
                    data.setDirty();
                }
            }
            var crew = state.getCompound("Crew");
            for (String id : crew.getAllKeys()) if (level.getEntity(UUID.fromString(id))!=null) {
                source.sendFailure(Component.literal("Defeat the surviving pirates before resetting."));
                return 0;
            }
            for (String id : crew.getAllKeys()) data.root.remove("Pirate/"+id);
            for (String field : List.of("Crew","Next","Inside","Suspended")) state.remove(field);
            data.setDirty();
            success = true;
        } else if (action.equals("restore") && state.contains("Snapshot") && !state.contains("Crew")
                && ShipPlacement.available(level,PirateEvent.reserved(state,pos,0),false)) {
            state.putBoolean("Suspended",true);
            data.setDirty();
            ShipPlacement.place(level,PirateEvent.reserved(state,pos,0),state.getCompound("Snapshot"));
            state.remove("Suspended");
            success = true;
        } else if (action.equals("trigger")) {
            success = switch (d.trigger()) {
                case "caravan" -> CaravanVisits.attempt(level,data,pos,d,now,true);
                case "raid" -> PirateEvent.update(level,data,state,pos,d,now,false,true);
                default -> WorldEvents.activate(level,data,state,pos,d,now);
            };
        }
        if (!success) source.sendFailure(Component.literal("Unavailable. Inspect the event, crew and loaded footprint."));
        else source.sendSuccess(() -> Component.literal("Event operation completed."),true);
        return success?1:0;
    }
}
