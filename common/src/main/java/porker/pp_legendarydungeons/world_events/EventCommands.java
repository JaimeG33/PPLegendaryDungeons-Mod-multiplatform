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
            dispatcher.register(literal("eld").requires(s -> s.hasPermission(2))
                    .then(literal("summon").then(literal("caravan").then(literal("group")
                            .requires(s -> s.hasPermission(2))
                            .executes(ctx -> {
                                var source = ctx.getSource();
                                return caravan(source, BlockPos.containing(source.getPosition()),
                                        WorldEvents.definitions.get("pp_legendarydungeons:caravan"), true);
                            })))));
            var root = literal("event");
            root.then(literal("place").then(literal("pirate_ship")
                    .executes(ctx -> StandEvents.place(ctx.getSource(),StandEvents.NS+"pirate_ship"))));
            root.then(literal("place").then(literal("ocean").then(argument("layout",
                    net.minecraft.commands.arguments.ResourceLocationArgument.id())
                    .executes(ctx -> StandEvents.place(ctx.getSource(),
                            net.minecraft.commands.arguments.ResourceLocationArgument.getId(ctx,"layout").toString())))));
            root.then(literal("signal_status").then(argument("site",
                    net.minecraft.commands.arguments.UuidArgument.uuid()).executes(ctx ->
                    StandEvents.status(ctx.getSource(),net.minecraft.commands.arguments.UuidArgument.getUuid(ctx,"site")))));
            for (String action : List.of("inspect","trigger","preview","restore","reset","list","initialize","progress","influences","complete","validate","debug_spawn")) {
                var target = argument("pos", BlockPosArgument.blockPos());
                if (action.equals("reset") || action.equals("restore") || action.equals("complete"))
                    target.then(literal("confirm").executes(ctx -> command(ctx.getSource(),action,
                            BlockPosArgument.getLoadedBlockPos(ctx,"pos"))));
                else target.executes(ctx -> command(ctx.getSource(),action,BlockPosArgument.getLoadedBlockPos(ctx,"pos")));
                root.then(literal(action).then(target));
            }
            dispatcher.register(literal("eld").requires(s -> s.hasPermission(2)).then(root.requires(s -> s.hasPermission(2))));
        });
    }

    private static int caravan(CommandSourceStack source, BlockPos pos, WorldEvents.Definition d, boolean local) {
        if (d==null || !d.trigger().equals("caravan")) {
            source.sendFailure(Component.literal("Missing caravan event definition."));
            return 0;
        }
        var level = source.getLevel();
        var data = EventData.get(level);
        var result = CaravanVisits.attempt(level,data,pos,d,WorldEvents.day(level),true,local);
        if (result != CaravanVisits.Result.SPAWNED) {
            source.sendFailure(Component.literal(result.message));
            return 0;
        }
        var visit = data.root.getCompound("Visits").getCompound(Long.toString(pos.asLong()));
        var at = BlockPos.of(visit.getLong("Arrival"));
        source.sendSuccess(() -> Component.literal("Caravan spawned at "+at.toShortString()
                +". Departure day "+visit.getLong("End")+"."),true);
        return 1;
    }

    private static int command(CommandSourceStack source, String action, BlockPos pos) {
        var level = source.getLevel();
        if (action.equals("debug_spawn")) {
            if (source.getEntity() instanceof net.minecraft.server.level.ServerPlayer viewer) {
                EventInfluences.traces.put(level,new EventInfluences.Trace(viewer.getUUID(),pos,level.getGameTime()+600,new HashSet<>()));
                source.sendSuccess(() -> Component.literal("Sampling influenced spawn weights for 30 seconds."),false);
            }
            for (var effect:EventInfluences.active(level)) {
                source.sendSuccess(() -> Component.literal("Center "+effect.center().toShortString()
                        +" priority "+effect.profile().priority()+" rules "+effect.rules()),false);
            }
            return 1;
        }
        if (action.equals("influences")) {
            source.sendSuccess(() -> Component.literal(EventInfluences.store(level).toString()),false);
            return 1;
        }
        if (action.equals("list")) {
            for (var a : WorldEvents.loaded) if (a.getLevel()==level && a.getBlockPos().distSqr(pos)<192*192)
                source.sendSuccess(() -> Component.literal(a.id()+" "+a.getBlockPos().toShortString()),false);
            return 1;
        }
        var anchor=EventSite.find(level,pos);
        if (anchor==null) {
            source.sendFailure(Component.literal("Expected an event controller, dig site or post."));
            return 0;
        }
        var data = EventData.get(level);
        var spec=AddonEvents.events.get(anchor.id());
        if (spec!=null && source.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            var progress=AddonEvents.progress(level,pos,anchor.id(),spec,player);
            if (action.equals("validate")) {
                AddonEvents.validate(spec.actions());
                source.sendSuccess(() -> Component.literal("Loaded definition and action references: "+anchor.id()),false);
                return 1;
            }
            if (action.equals("complete") && progress.contains("Encounter")) {
                data.root.getCompound(progress.getString("Encounter")).putInt("Remaining",0);
                data.setDirty();
                AddonEvents.evaluate(anchor,spec,player,false,false);
            }
            if (action.equals("trigger") || action.equals("initialize")) AddonEvents.evaluate(anchor,spec,player,false,true);
            if (action.equals("reset") && (progress.contains("PendingCrew") ||
                    progress.contains("Encounter") && progress.getBoolean("Suspended"))) {
                progress.remove("Suspended");
                progress.remove("Due");
                AddonEvents.dirty(level);
                source.sendSuccess(()->Component.literal("Encounter processing resumed. Existing blocks and participants are preserved."),false);
                return 1;
            }
            if (action.equals("reset") && !progress.contains("Encounter")) {
                for (String key:List.copyOf(progress.getAllKeys())) if (!key.startsWith("Layout/") && !key.startsWith("Origin/") && !key.equals("ReservationId")) progress.remove(key);
                AddonEvents.dirty(level);
            }
            if (action.equals("preview")) {
                var boxes=new ArrayList<net.minecraft.world.level.levelgen.structure.BoundingBox>();
                for (var output:spec.actions()) {
                    if (!output.type().equals("place_structure")) continue;
                    var layout=EventGroups.read("structure_events/"+output.id(),EventGroups.Layout.class);
                    for (int i=0;i<layout.slots().size();i++) {
                        var slot=layout.slots().get(i);
                        String location="Origin/"+output.id()+"/"+i;
                        var origin=progress.contains(location)? BlockPos.of(progress.getLong(location)):
                                pos.offset(output.x()+slot.offset()[0],output.y()+slot.offset()[1],output.z()+slot.offset()[2]);
                        var rotation=slot.rotation()==null ? net.minecraft.world.level.block.Rotation.NONE :
                                net.minecraft.world.level.block.Rotation.valueOf(slot.rotation().toUpperCase(Locale.ROOT));
                        boxes.add(RuntimeTemplate.resolve(level,RuntimeTemplate.snapshot(level,slot.template()),origin,
                                rotation,net.minecraft.world.level.block.Mirror.NONE).bounds());
                    }
                }
                if (boxes.isEmpty()) {
                    int radius=spec.trigger().radius();
                    boxes.add(net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(
                            pos.offset(-radius,-radius,-radius),pos.offset(radius,radius,radius)));
                }
                porker.pp_legendarydungeons.dungeon_rules.DungeonRulePreviewManager.previewEvent(player,boxes);
                return boxes.size();
            }
            if (action.equals("restore") && !progress.contains("Encounter")) {
                for (var output:spec.actions()) if (output.type().equals("place_structure")) {
                    try {
                        EventGroups.place(level,pos.offset(output.x(),output.y(),output.z()),output.id(),progress,true);
                        AddonEvents.dirty(level);
                    } catch (RuntimeException ex) {
                        source.sendFailure(Component.literal("Restore unavailable. Check the saved layout and footprint."));
                        return 0;
                    }
                }
            }
            var summary=progress.copy();
            for (String key:List.copyOf(summary.getAllKeys())) if (key.startsWith("Layout/")) summary.remove(key);
            source.sendSuccess(() -> Component.literal(anchor.id()+" "+summary),false);
            return 1;
        }
        if (Set.of("initialize","progress","validate","complete").contains(action)) {
            source.sendFailure(Component.literal("Requires a loaded addon definition and a player executor."));
            return 0;
        }
        var state = data.site(anchor.id(),pos);
        var d = WorldEvents.definitions.get(anchor.id());
        if (action.equals("preview") && d != null && d.trigger().equals("raid")) {
            var boxes = new ArrayList<net.minecraft.world.level.levelgen.structure.BoundingBox>();
            for (int i=0; i<3; i++) {
                if (state.contains("Slots") && (state.getInt("Slots") & (1<<i))==0) continue;
                var box = ShipPlacement.bounds(PirateEvent.reserved(state,pos,i));
                boxes.add(box);
                String label = i==0 ? "Original ship" : "Return ship "+i;
                source.sendSuccess(() -> Component.literal(label+" "+box), false);
            }
            if (source.getEntity() instanceof net.minecraft.server.level.ServerPlayer player
                    && player.serverLevel()==level && !boxes.isEmpty())
                porker.pp_legendarydungeons.dungeon_rules.DungeonRulePreviewManager.previewEvent(player, boxes);
            return boxes.size();
        }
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
            if (d.trigger().equals("caravan")) return caravan(source,pos,d,false);
            success = switch (d.trigger()) {
                case "raid" -> PirateEvent.update(level,data,state,pos,d,now,false,true);
                default -> WorldEvents.activate(level,data,state,pos,d,now);
            };
        }
        if (success && action.equals("trigger") && d.trigger().equals("raid")) {
            int slot = state.getInt("Last");
            var at = PirateEvent.reserved(state,pos,slot);
            source.sendSuccess(() -> Component.literal((slot==0 ? "Initial ship" : "Return ship "+slot)
                    +" spawned at "+at.toShortString()+" with "+state.getCompound("Crew").size()+" pirates."),true);
            return 1;
        }
        if (!success && state.contains("Crew")) {
            source.sendFailure(Component.literal("Defeat the remaining "+state.getCompound("Crew").size()
                    +" tracked pirates before triggering a return ship."));
        } else if (!success) source.sendFailure(Component.literal("Unavailable. Inspect the event, crew and loaded footprint."));
        else source.sendSuccess(() -> Component.literal("Event operation completed."),true);
        return success?1:0;
    }
}
