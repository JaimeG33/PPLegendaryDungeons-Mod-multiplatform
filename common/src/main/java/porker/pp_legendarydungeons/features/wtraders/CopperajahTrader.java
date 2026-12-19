package porker.pp_legendarydungeons.features.wtraders;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.properties.UncatchableProperty;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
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
    private static final String NEXT_REMOUNT = "pp_legendarydungeons:next_trader_remount";
    private static final ResourceLocation PROFILE = id("wtrader/copperajah");
    private static final ResourceLocation HORSE = ResourceLocation.parse("cobblemon:land/horse");
    private static final TagKey<Biome> BIOMES = TagKey.create(Registries.BIOME, id("copperajah_trader"));

    private CopperajahTrader() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(LegendaryDungeons.MOD_ID, path);
    }

    public static void register() {
        CommandRegistrationEvent.EVENT.register((dispatcher, registries, selection) -> {
            var caravan = summonVariant("caravan", true).then(summonVariant("solo", false));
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
            if (!(victim.level() instanceof ServerLevel)) return EventResult.pass();
            if (victim instanceof WanderingTrader trader && trader.getVehicle() instanceof PokemonEntity mount
                    && assigned(mount, trader)) {
                release(mount, trader);
            } else if (victim instanceof PokemonEntity mount && mount.getFirstPassenger() instanceof WanderingTrader trader
                    && assigned(mount, trader) && trader.isAlive()) {
                // A surviving trader continues on foot with its own llamas.
                llamasOf(mount).forEach(llama -> llama.setLeashedTo(trader, true));
            }
            return EventResult.pass();
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> summonVariant(String name, boolean withLlamas) {
        return literal(name)
                .executes(ctx -> summon(ctx.getSource(), BlockPos.containing(ctx.getSource().getPosition()), withLlamas))
                .then(argument("pos", BlockPosArgument.blockPos())
                        .executes(ctx -> summon(ctx.getSource(), BlockPosArgument.getLoadedBlockPos(ctx, "pos"), withLlamas)));
    }

    public static void roll(ServerLevel level, WanderingTrader trader) {
        if (!trader.isPassenger() && level.getBiome(trader.blockPosition()).is(BIOMES)
                && level.random.nextInt(10) == 0) {
            // Vanilla has already created up to two llamas. Leave them alone if attachment fails.
            var llamas = llamasOf(trader);
            PokemonEntity mount = attach(level, trader);
            if (mount != null) llamas.forEach(llama -> llama.setLeashedTo(mount, true));
        }
    }

    private static List<TraderLlama> llamasOf(Entity holder) {
        return holder.level().getEntitiesOfClass(TraderLlama.class, holder.getBoundingBox().inflate(12),
                llama -> llama.getLeashHolder() == holder);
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

    private static List<BlockPos> llamaSpots(ServerLevel level, BlockPos pos) {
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
        return spots;
    }

    private static int summon(CommandSourceStack source, BlockPos pos, boolean withLlamas) {
        ServerLevel level = source.getLevel();
        if (!clear(level, AABB.ofSize(Vec3.atBottomCenterOf(pos).add(0, 1, 0), 1, 2, 1))) {
            return failed(source);
        }
        List<BlockPos> spots = withLlamas ? llamaSpots(level, pos) : List.of();
        if (withLlamas && spots.size() < 2) {
            source.sendFailure(Component.literal("No room for both llamas. Try /eld summon caravan solo here."));
            return 0;
        }

        WanderingTrader trader = EntityType.WANDERING_TRADER.spawn(level, pos, MobSpawnType.EVENT);
        if (trader == null) return failed(source);
        trader.addTag(NaturalWanderingTraderService.COMMAND_CARAVAN);
        trader.setDespawnDelay(48000);
        trader.setWanderTarget(pos);
        trader.restrictTo(pos, 16);
        PokemonEntity mount = attach(level, trader);
        if (mount == null) {
            trader.discard();
            return failed(source);
        }
        List<TraderLlama> llamas = new ArrayList<>();
        for (var spot : spots) {
            var llama = EntityType.TRADER_LLAMA.spawn(level, spot, MobSpawnType.EVENT);
            if (llama == null) {
                llamas.forEach(Entity::discard);
                trader.discard();
                mount.discard();
                return failed(source);
            }
            llamas.add(llama);
        }
        llamas.forEach(llama -> llama.setLeashedTo(mount, true));
        source.sendSuccess(() -> Component.literal("Summoned a Copperajah trader "
                + (withLlamas ? "with two llamas" : "without llamas") + " at " + pos.toShortString()), true);
        return 1;
    }

    private static int failed(CommandSourceStack source) {
        source.sendFailure(Component.literal("Could not summon caravan. Check the mount data and use open, dry ground."));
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

    public static WanderingTrader seatedTrader(PokemonEntity mount) {
        if (!(mount.getFirstPassenger() instanceof WanderingTrader trader) || !isSeat(mount, trader)) return null;
        // The assignment UUID is server-only. The matching seat is synchronized to clients.
        return mount.level().isClientSide || assigned(mount, trader) ? trader : null;
    }

    /** Only vanilla trader-specific AI should see the rider. The actual leash stays on the mount. */
    public static Entity traderForLlama(Entity holder) {
        if (holder instanceof PokemonEntity mount) {
            var trader = seatedTrader(mount);
            if (trader != null) return trader;
        }
        return holder;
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
            if (mount.tickCount % 20 != 0 || trader.isPassenger() || mount.isVehicle() || trader.isTrading()) return;
            if (mount.distanceToSqr(trader) >= 16) {
                mount.getNavigation().moveTo(trader, 1.0);
                return;
            }
            // Recover only on stable ground. Don't force a rider back on every second
            // if another mod, water or a seat change keeps separating the pair.
            if (level.getGameTime() >= data.getLong(NEXT_REMOUNT) && mount.onGround()
                    && !mount.isInWater() && !mount.isInLava() && mount.getRidingController() != null
                    && mount.getSeats().stream().anyMatch(seat -> SEAT.equals(seat.getLocator()))) {
                data.putLong(NEXT_REMOUNT, level.getGameTime() + 200);
                mount.getRidingController().changeBehaviour(HORSE);
                boolean mounted = trader.startRiding(mount);
                if (mounted) mount.positionRider(trader);
                LegendaryDungeons.LOGGER.info("[Copperajah Trader] Server remount after separation at {}. Success={}",
                        mount.blockPosition(), mounted);
            }
            return;
        }
        // The rider never drives. Leave target selection (including fleeing) to the
        // species brain. A trade pauses navigation without replacing its destination.
        if (trader.isTrading()) {
            mount.getNavigation().stop();
            return;
        }
        if (mount.isBusy() || mount.isBattling() || mount.isSleeping()) return;
        var brain = mount.getBrain();
        if (brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)
                && !brain.hasMemoryValue(MemoryModuleType.AVOID_TARGET)) {
            brain.getMemory(MemoryModuleType.ATTACK_TARGET).filter(Entity::isAlive)
                    .ifPresent(target -> mount.getLookControl().setLookAt(target, 30, 30));
        }
        // Resume a pending native walk target if navigation stopped during a trade.
        if (mount.tickCount % 20 == 0 && mount.getNavigation().isDone()
                && brain.hasMemoryValue(MemoryModuleType.WALK_TARGET)) {
            brain.getMemory(MemoryModuleType.WALK_TARGET).ifPresent(walk -> {
                Vec3 pos = walk.getTarget().currentPosition();
                if (mount.distanceToSqr(pos) > Math.pow(walk.getCloseEnoughDist() + 0.5, 2)) {
                    mount.getNavigation().moveTo(pos.x, pos.y, pos.z, walk.getSpeedModifier());
                }
            });
        }
    }

    private static void release(PokemonEntity mount, WanderingTrader trader) {
        llamasOf(mount).forEach(llama -> llama.dropLeash(true, true));
        mount.getPokemon().getPersistentData().remove(RIDER);
        mount.getPokemon().getPersistentData().remove(NEXT_REMOUNT);
        UncatchableProperty.INSTANCE.catchable().apply(mount.getPokemon());
        mount.getEntityData().set(PokemonEntity.getUNBATTLEABLE(), false);
        mount.setCountsTowardsSpawnCap(true);
        ((MobPersistenceAccess) (Object) mount).ppLegendaryDungeons$setPersistent(false);
        if (trader.getVehicle() == mount) trader.stopRiding();
        mount.getNavigation().stop();
    }
}
