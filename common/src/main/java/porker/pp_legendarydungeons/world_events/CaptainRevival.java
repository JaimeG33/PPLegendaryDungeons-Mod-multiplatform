package porker.pp_legendarydungeons.world_events;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import porker.pp_legendarydungeons.entities.PillagerPirate;
import porker.pp_legendarydungeons.items.PillagerPirateStandItem;
import porker.pp_sas.api.SasApi;

import static porker.pp_legendarydungeons.world_events.StandEvents.NS;

final class CaptainRevival {
    private static final String WET = "eld_captain_water";
    private CaptainRevival() {}

    static void register() {
        SasApi.registerCondition(ResourceLocation.parse(NS+"captain_water"), (ctx,json) ->
                ctx.host().getTags().contains(WET) || wet(ctx.host()));
        SasApi.registerNpcInitializer(ResourceLocation.parse(NS+"revive_captain"), (ctx,entity,json) -> {
            if (!(entity instanceof PillagerPirate captain)) return false;
            var payload = ctx.event().getCompound("payload").copy();
            int life = payload.getInt("Life");
            if (life < 1 || life >= 3) return false;
            payload.putInt("Life",life+1);
            var config = StandEvents.configure(captain,NS+"pirate_captain");
            if (payload.contains("Home")) captain.inheritPost(payload);
            configureDeath(config,payload);
            SasApi.setUponDeathStandEvent(captain,config);
            captain.setHealth(captain.getMaxHealth());
            if (life == 2) {
                var cap = captain.getAttribute(Attributes.MAX_ABSORPTION);
                cap.setBaseValue(Math.max(5,cap.getBaseValue()));
                captain.setAbsorptionAmount(5);
            }
            return true;
        });
    }

    static void configureDeath(CompoundTag config, CompoundTag payload) {
        if (!payload.contains("Life")) payload.putInt("Life",1);
        config.put("payload",payload);
        config.putString("body","pillager");
        var overrides = new CompoundTag();
        overrides.putString("patch",NS+"captain");
        config.put("overrides",overrides);
        // Neither the drinking prop nor temporary combat weapons should drop from the scene.
        var equipment = new CompoundTag();
        equipment.putDouble("mainhand",0);
        equipment.putDouble("offhand",0);
        var rewards = new CompoundTag();
        rewards.put("equipment",equipment);
        config.put("rewards",rewards);
    }

    static boolean handle(SasApi.MotionContext ctx, SasApi.Status status, CompoundTag site) {
        if (status == SasApi.Status.STARTED) {
            if (ctx.host() instanceof ArmorStand stand)
                PillagerPirateStandItem.applyScale(stand.getAttribute(Attributes.SCALE));
            site.putUUID("Flight",ctx.host().getUUID());
            site.putInt("FlightTicks",0);
            if (wet(ctx.host())) ctx.host().addTag(WET);
            SignalSequence.queue(ctx.level(),site);
            return true;
        }
        if (status == SasApi.Status.SUSPENDED) return true;
        site.remove("Flight");
        site.remove("FlightTicks");
        EventData.get(ctx.level()).setDirty();
        if (status != SasApi.Status.COMPLETED) return true;
        // SAS remembers this target only after successful insertion and reward cancellation.
        if (ctx.target().apply("revived") instanceof PillagerPirate replacement) {
            site.putUUID("Source",replacement.getUUID());
            return true;
        }
        return false;
    }

    // SAS runs its launch arc before any scene reactions can execute. Remember
    // even transient water contact during that arc, then let the scene take over.
    static void watchFlight(ServerLevel level, CompoundTag site) {
        var actor = level.getEntity(site.getUUID("Flight"));
        if (actor == null) return;
        if (wet(actor)) actor.addTag(WET);
        int ticks = site.getInt("FlightTicks")+1;
        if (ticks >= 22 || actor.getTags().contains(WET)) {
            site.remove("Flight");
            site.remove("FlightTicks");
        } else site.putInt("FlightTicks",ticks);
        EventData.get(level).setDirty();
    }

    private static boolean wet(Entity actor) {
        var fluid = actor.level().getFluidState(actor.blockPosition());
        return actor.isInWater() || (fluid.is(FluidTags.WATER)
                && actor.getY() < actor.blockPosition().getY()+fluid.getHeight(actor.level(),actor.blockPosition()));
    }
}
