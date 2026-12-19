package porker.pp_legendarydungeons.features.wtraders;

import com.cobblemon.mod.common.entity.PoseType;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.properties.UncatchableProperty;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.CommandRegistrationEvent;
import dev.architectury.event.events.common.EntityEvent;
import dev.architectury.event.events.common.InteractionEvent;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.horse.TraderLlama;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.features.wtraders.natural.NaturalWanderingTraderService;
import porker.pp_legendarydungeons.mixin.trades.MobPersistenceAccess;
import porker.pp_legendarydungeons.pokemon.equipment.PokemonChest;
import porker.pp_legendarydungeons.pokemon.spawn.PokemonSpawnRequest;
import porker.pp_legendarydungeons.pokemon.spawn.PokemonSpawnService;

import java.util.ArrayList;
import java.util.List;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** A single optional companion for the existing trader, independent of offer selection. */
public final class CopperajahTrader {
    public static final String SEAT = "pp_copperajah_seat";
    // The torso ends at y=61 model pixels. Sit just behind the raised forehead.
    public static final float SEAT_Y = 61F, SEAT_Z = 4F;
    private static final String RIDER = "pp_legendarydungeons:trader_rider";
    private static final ResourceLocation PROFILE = id("wtrader/copperajah");
    private static final ResourceLocation HORSE = ResourceLocation.parse("cobblemon:land/horse");
    private static final TagKey<Biome> BIOMES = TagKey.create(Registries.BIOME, id("copperajah_trader"));

    private CopperajahTrader() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(LegendaryDungeons.MOD_ID, path);
    }

    public static void register() {
        CommandRegistrationEvent.EVENT.register((dispatcher, registries, selection) -> {
            var caravan = literal("caravan")
                    .executes(ctx -> summon(ctx.getSource(), BlockPos.containing(ctx.getSource().getPosition())))
                    .then(argument("pos", BlockPosArgument.blockPos())
                            .executes(ctx -> summon(ctx.getSource(), BlockPosArgument.getLoadedBlockPos(ctx, "pos"))));
            dispatcher.register(literal("eld").requires(source -> source.hasPermission(2))
                    .then(literal("summon").then(caravan)));
        });

        // The rider is above ordinary interaction reach. Let the mount forward the same trade.
        InteractionEvent.INTERACT_ENTITY.register((player, target, hand) -> {
            if (!(target instanceof PokemonEntity mount) || hand != InteractionHand.MAIN_HAND
                    || player.isSpectator() || !(mount.getFirstPassenger() instanceof WanderingTrader trader)
                    || !isSeat(mount, trader)) return EventResult.pass();
            if (!player.getItemInHand(hand).isEmpty()) return EventResult.interruptFalse();
            if (!player.level().isClientSide && assigned(mount, trader) && trader.isAlive()
                    && player.canInteractWithEntity(mount, 0)) {
                trader.mobInteract(player, hand);
            }
            return EventResult.interruptTrue();
        });

        EntityEvent.LIVING_DEATH.register((victim, source) -> {
            if (victim instanceof WanderingTrader trader && trader.level() instanceof ServerLevel
                    && trader.getVehicle() instanceof PokemonEntity mount && assigned(mount, trader)) {
                release(mount, trader);
            }
            return EventResult.pass();
        });
    }

    public static void roll(ServerLevel level, WanderingTrader trader) {
        if (!trader.isPassenger() && level.getBiome(trader.blockPosition()).is(BIOMES)
                && level.random.nextInt(10) == 0) {
            attach(level, trader);
        }
    }

    private static PokemonEntity attach(ServerLevel level, WanderingTrader trader) {
        var request = new PokemonSpawnRequest(level, PROFILE, trader.position(), trader.getYRot(), 0);
        var spawned = PokemonSpawnService.spawnIf(request, "uncatchable=yes", mount -> {
            mount.refreshDimensions();
            if (!PokemonChest.supports(mount) || mount.getRidingController() == null
                    || mount.getSeats().stream().noneMatch(seat -> SEAT.equals(seat.getLocator()))
                    || !clear(level, mount.getBoundingBox().expandTowards(0, trader.getBbHeight(), 0))) return false;
            mount.getRidingController().changeBehaviour(HORSE);
            mount.getEntityData().set(PokemonEntity.getUNBATTLEABLE(), true);
            mount.getPokemon().getPersistentData().putUUID(RIDER, trader.getUUID());
            PokemonChest.equipTrader(level, mount);
            return true;
        });
        if (spawned.isEmpty()) return null;
        PokemonEntity mount = spawned.get().entity();
        if (!trader.startRiding(mount, true)) {
            mount.discard();
            return null;
        }
        mount.positionRider(trader);
        return mount;
    }

    private static boolean clear(ServerLevel level, AABB box) {
        BlockPos base = BlockPos.containing(box.getCenter().x, box.minY, box.getCenter().z);
        BlockPos floor = base.below();
        return box.maxY < level.getMaxBuildHeight() && level.getWorldBorder().isWithinBounds(box)
                && level.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ),
                                     BlockPos.containing(box.maxX, box.maxY, box.maxZ))
                && level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)
                && level.noBlockCollision(null, box) && !level.containsAnyLiquid(box);
    }

    private static int summon(CommandSourceStack source, BlockPos pos) {
        ServerLevel level = source.getLevel();
        if (!clear(level, AABB.ofSize(Vec3.atBottomCenterOf(pos).add(0, 1, 0), 1, 2, 1))) {
            return failed(source);
        }
        List<BlockPos> spots = new ArrayList<>();
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = pos.relative(direction, 4);
            for (int dy : new int[] {0, 1, -1}) {
                var candidate = side.above(dy);
                if (clear(level, AABB.ofSize(Vec3.atBottomCenterOf(candidate).add(0, 1, 0), 1, 2, 1))) {
                    spots.add(candidate);
                    break;
                }
            }
            if (spots.size() == 2) break;
        }
        if (spots.size() != 2) return failed(source);

        WanderingTrader trader = EntityType.WANDERING_TRADER.spawn(level, pos, MobSpawnType.EVENT);
        if (trader == null) return failed(source);
        trader.addTag(NaturalWanderingTraderService.COMMAND_CARAVAN);
        trader.setDespawnDelay(48000);
        trader.setWanderTarget(pos);
        trader.restrictTo(pos, 16);
        PokemonEntity mount = attach(level, trader);
        List<TraderLlama> llamas = new ArrayList<>();
        if (mount != null) {
            for (var spot : spots) {
                var llama = EntityType.TRADER_LLAMA.spawn(level, spot, MobSpawnType.EVENT);
                if (llama != null) llamas.add(llama);
            }
        }
        if (llamas.size() != 2) {
            llamas.forEach(Entity::discard);
            trader.discard();
            if (mount != null) mount.discard();
            return failed(source);
        }
        llamas.forEach(llama -> llama.setLeashedTo(trader, true));
        source.sendSuccess(() -> Component.literal("Summoned a Copperajah trader at " + pos.toShortString()), true);
        return 1;
    }

    private static int failed(CommandSourceStack source) {
        source.sendFailure(Component.literal("Could not summon caravan. Check the mount data and use open, dry ground with room for both llamas."));
        return 0;
    }

    public static boolean isSeat(PokemonEntity mount, Entity passenger) {
        var seat = mount.getSeatForPassenger(passenger);
        return seat != null && SEAT.equals(seat.getLocator());
    }

    private static boolean assigned(PokemonEntity mount, WanderingTrader trader) {
        var data = mount.getPokemon().getPersistentData();
        return data.hasUUID(RIDER) && data.getUUID(RIDER).equals(trader.getUUID());
    }

    public static void tick(PokemonEntity mount) {
        var data = mount.getPokemon().getPersistentData();
        if (!data.hasUUID(RIDER) || !mount.isAlive() || !(mount.level() instanceof ServerLevel level)) return;
        var rider = level.getEntity(data.getUUID(RIDER));
        if (!(rider instanceof WanderingTrader trader)) {
            // Passengers load with the vehicle. Give restoration a short grace period.
            if (mount.tickCount > 20) mount.discard();
            return;
        }
        if (trader.isDeadOrDying()) {
            release(mount, trader);
            return;
        }
        if (trader.getVehicle() != mount) {
            if (mount.tickCount % 20 == 0 && !trader.isPassenger() && !mount.isVehicle()) {
                if (mount.distanceToSqr(trader) < 16) {
                    trader.startRiding(mount, true);
                } else {
                    mount.getNavigation().moveTo(trader, 1.0);
                }
            }
            return;
        }
        mount.getEntityData().set(PokemonEntity.getPOSE_TYPE(),
                mount.isPokemonWalking() ? PoseType.WALK : PoseType.STAND);
        if (trader.isTrading()) {
            mount.getNavigation().stop();
            mount.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        } else if (trader.hasRestriction() && mount.tickCount % 40 == 0
                && !trader.getRestrictCenter().closerToCenterThan(mount.position(), 5)) {
            var destination = trader.getRestrictCenter();
            mount.getNavigation().moveTo(destination.getX() + 0.5, destination.getY(), destination.getZ() + 0.5, 1.0);
        }
    }

    private static void release(PokemonEntity mount, WanderingTrader trader) {
        mount.getPokemon().getPersistentData().remove(RIDER);
        UncatchableProperty.INSTANCE.catchable().apply(mount.getPokemon());
        mount.getEntityData().set(PokemonEntity.getUNBATTLEABLE(), false);
        mount.setCountsTowardsSpawnCap(true);
        ((MobPersistenceAccess) (Object) mount).ppLegendaryDungeons$setPersistent(false);
        if (trader.getVehicle() == mount) trader.stopRiding();
        mount.getNavigation().stop();
    }
}
