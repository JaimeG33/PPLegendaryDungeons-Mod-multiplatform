package porker.pp_legendarydungeons.moves;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import kotlin.Unit;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import porker.pp_legendarydungeons.blocks.SuspiciousStoneBlock;
import porker.pp_legendarydungeons.server.PerformanceDiagnostics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.Map;

public final class EnvironmentalMoves {
    private static final int RANGE = 4;
    private static final Map<String, Action> ACTIONS = new HashMap<>();

    private record Match(MoveController controller, PokemonEntity pokemon, String move) {}

    private EnvironmentalMoves() {}

    @FunctionalInterface
    public interface Action {
        boolean apply(ServerLevel level, BlockPos controller, Map<BlockPos, BlockState> targets);
    }

    public static void registerAction(String id, Action action) {
        if (ACTIONS.putIfAbsent(id, Objects.requireNonNull(action)) != null) {
            throw new IllegalArgumentException("Duplicate environmental action " + id);
        }
    }

    static boolean supports(String id) {
        return ACTIONS.containsKey(id);
    }

    public static void register() {
        SuspiciousStoneBlock.onUse(EnvironmentalMoves::clicked);
        CobblemonEvents.POKEMON_SENT_POST.subscribe(Priority.NORMAL, event -> {
            PokemonEntity pokemon = event.getPokemonEntity();
            event.getLevel().getServer().execute(() -> sent(pokemon));
            return Unit.INSTANCE;
        });
    }

    public static boolean matchesSite(PokemonEntity pokemon, ServerLevel level, BlockPos marker, String move, int radius) {
        ServerPlayer owner = pokemon.getPokemon().getOwnerPlayer();
        return eligible(owner, pokemon) && owner.distanceToSqr(pokemon) <= 256
                && marker.distToCenterSqr(pokemon.position()) <= radius * radius && equipped(pokemon).contains(move)
                && level.clip(new ClipContext(pokemon.getEyePosition(), marker.getCenter(),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, pokemon)).getType() == HitResult.Type.MISS;
    }

    private static boolean eligible(ServerPlayer owner, PokemonEntity pokemon) {
        return owner != null && owner.isAlive() && !owner.isSpectator()
                && pokemon.level() == owner.level() && pokemon.isAlive() && !pokemon.isRemoved()
                && !pokemon.isBattling() && !pokemon.isBusy() && !pokemon.isBattleClone()
                && pokemon.getBeamMode() == 0 && !pokemon.getPokemon().isFainted()
                && pokemon.getPokemon().getOwnerPlayer() == owner;
    }

    private static Match match(MoveController controller, PokemonEntity pokemon, List<String> equipped) {
        for (String id : controller.acceptedMoves()) {
            if (equipped.contains(id)) return new Match(controller, pokemon, id);
        }
        return null;
    }

    private static List<String> equipped(PokemonEntity pokemon) {
        return pokemon.getPokemon().getMoveSet().getMoveTemplates().stream()
                .map(move -> move.getName()).toList();
    }

    private static Component moveName(String id) {
        return Component.translatable("cobblemon.move." + id);
    }

    private static Component hint(MoveController controller) {
        var names = Component.empty();
        for (String id : controller.acceptedMoves()) {
            if (!names.getSiblings().isEmpty()) names.append(Component.translatable("move.pp_legendarydungeons.or"));
            names.append(moveName(id));
        }
        return Component.translatable("move.pp_legendarydungeons.hint", names);
    }

    // Use Minecraft's loaded chunk index. Never fetch unloaded chunks. The larger
    // preflight query also covers all possible competing controller positions.
    private static List<MoveController> nearby(ServerLevel level, BlockPos center, int radius) {
        return nearby(level, BoundingBox.fromCorners(center, center), radius, false);
    }

    private static List<MoveController> nearby(ServerLevel level, BoundingBox box, int radius, boolean requireAll) {
        List<MoveController> found = new ArrayList<>();
        for (int x = (box.minX() - radius) >> 4; x <= (box.maxX() + radius) >> 4; x++) {
            for (int z = (box.minZ() - radius) >> 4; z <= (box.maxZ() + radius) >> 4; z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    if (requireAll) return List.of();
                    continue;
                }
                for (BlockPos pos : chunk.getBlockEntitiesPos()) {
                    if (pos.getX() >= box.minX() - radius && pos.getX() <= box.maxX() + radius
                            && pos.getY() >= box.minY() - radius && pos.getY() <= box.maxY() + radius
                            && pos.getZ() >= box.minZ() - radius && pos.getZ() <= box.maxZ() + radius
                            && chunk.getBlockState(pos).getBlock() instanceof MoveControllerBlock
                            && chunk.getBlockEntity(pos) instanceof MoveController controller
                            && !controller.spent() && controller.configured()) {
                        found.add(controller);
                    }
                }
            }
        }
        return found;
    }

    private static boolean close(MoveController controller, BoundingBox input, PokemonEntity pokemon) {
        BlockPos marker = controller.marker();
        if (input == null) {
            if (marker.distToCenterSqr(pokemon.position()) > RANGE * RANGE
                    || !pokemon.level().hasChunksAt(marker.offset(-RANGE, -RANGE, -RANGE),
                    marker.offset(RANGE, RANGE, RANGE))) return false;
        } else {
            // Use the Pokémon's feet, even when a larger hitbox overlaps the edge.
            if (!input.isInside(pokemon.blockPosition())) return false;
            BlockPos eye = BlockPos.containing(pokemon.getEyePosition());
            BoundingBox path = BoundingBox.fromCorners(eye, marker);
            if (!pokemon.level().hasChunksAt(new BlockPos(path.minX(), path.minY(), path.minZ()),
                    new BlockPos(path.maxX(), path.maxY(), path.maxZ()))) return false;
        }
        return pokemon.level().clip(new ClipContext(pokemon.getEyePosition(), marker.getCenter(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, pokemon)).getType() == HitResult.Type.MISS;
    }

    private static void sent(PokemonEntity pokemon) {
        ServerPlayer owner = pokemon.getPokemon().getOwnerPlayer();
        if (!eligible(owner, pokemon)) return;
        var moves = equipped(pokemon);
        nearby(owner.serverLevel(), pokemon.blockPosition(), DigBox.REACH).stream()
                .filter(c -> c.getBlockPos().distToCenterSqr(owner.position()) <= 16 * 16)
                .filter(c -> !c.active())
                .map(c -> match(c, pokemon, moves))
                .filter(Objects::nonNull)
                .filter(m -> close(m.controller(), m.controller().inputBounds(), pokemon))
                .min(Comparator.comparingDouble(m -> m.controller().marker().distToCenterSqr(pokemon.position())))
                .ifPresent(m -> activate(owner, m));
    }

    private static void clicked(ServerPlayer player, BlockPos pos, BlockState state) {
        ServerLevel level = player.serverLevel();
        List<MoveController> matching = nearby(level, pos, DigBox.REACH).stream()
                .filter(c -> c.owns(pos, state)).toList();
        if (matching.size() != 1) {
            unavailable(player);
            return;
        }
        MoveController controller = matching.getFirst();
        BlockPos origin = controller.marker();
        BoundingBox input = controller.inputBounds();
        AABB search = input == null ? new AABB(origin).inflate(RANGE) : AABB.of(input);
        level.getEntitiesOfClass(PokemonEntity.class, search,
                p -> eligible(player, p)).stream()
                .map(p -> match(controller, p, equipped(p)))
                .filter(Objects::nonNull)
                .filter(m -> close(controller, input, m.pokemon()))
                .min(Comparator.comparingDouble(m -> origin.distToCenterSqr(m.pokemon().position())))
                .ifPresentOrElse(m -> activate(player, m), () -> player.displayClientMessage(hint(controller), true));
    }

    private static void unavailable(ServerPlayer player) {
        player.displayClientMessage(Component.translatable("move.pp_legendarydungeons.unavailable"), true);
    }

    private static boolean conflict(MoveController controller, BoundingBox area, List<MoveController> nearby,
                                    Map<BlockPos, BlockState> targets) {
        int checks = 0;
        for (MoveController other : nearby) {
            if (other == controller) continue;
            BoundingBox competing = other.bounds();
            if (!competing.intersects(area)) continue;
            for (var target : targets.entrySet()) {
                if (PerformanceDiagnostics.ENABLED) checks++;
                if (competing.isInside(target.getKey()) && other.matches(target.getValue())) {
                    PerformanceDiagnostics.digConflict(checks, true);
                    return true;
                }
            }
        }
        PerformanceDiagnostics.digConflict(checks, false);
        return false;
    }

    private static void activate(ServerPlayer player, Match match) {
        MoveController controller = match.controller();
        if (controller.active()) return;
        ServerLevel level = player.serverLevel();
        BlockPos origin = controller.getBlockPos();
        long start = PerformanceDiagnostics.start();
        BoundingBox area = controller.bounds();
        var neighbors = nearby(level, area, DigBox.REACH, true);
        if (!neighbors.contains(controller)) {
            unavailable(player);
            return;
        }
        boolean started = controller.begin(level, area);
        var targets = controller.targets();
        PerformanceDiagnostics.digScan(start, area, targets.size());
        if (!started) {
            unavailable(player);
            return;
        }
        if (conflict(controller, area, neighbors, targets)) {
            controller.reset();
            unavailable(player);
            return;
        }
        player.displayClientMessage(Component.translatable("move.pp_legendarydungeons.start",
                match.pokemon().getDisplayName(), moveName(match.move())), true);
        level.playSound(null, origin, SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 1, 0.75f);
    }

    /** Explicit datapack action. Reuse the same frozen targets, conflicts and scheduled completion. */
    public static boolean startExcavation(ServerLevel level, BlockPos origin) {
        if (!(level.getBlockEntity(origin) instanceof MoveController controller)
                || controller.active() || controller.spent() || !controller.configured()
                || !"excavate".equals(controller.action())) return false;
        var area = controller.bounds();
        var controllers = nearby(level, area, DigBox.REACH, true);
        if (!controllers.contains(controller) || !controller.begin(level, area)) return false;
        if (!conflict(controller, area, controllers, controller.targets())) return true;
        controller.reset();
        return false;
    }

    static void finish(ServerLevel level, MoveController controller) {
        if (!controller.active() || controller.spent()) return;
        BlockPos origin = controller.getBlockPos();
        int remaining = controller.remaining(level);
        if (remaining > 0) {
            level.scheduleTick(origin, controller.getBlockState().getBlock(), remaining);
            return;
        }
        BoundingBox area = controller.bounds();
        var neighbors = nearby(level, area, DigBox.REACH, true);
        if (!neighbors.contains(controller)) {
            level.scheduleTick(origin, controller.getBlockState().getBlock(), 40);
            return;
        }

        var targets = controller.targets();
        Action action = ACTIONS.get(controller.action());
        if (action != null && !conflict(controller, area, neighbors, targets)
                && targets.entrySet().stream().allMatch(e -> area.isInside(e.getKey())
                        && level.getBlockState(e.getKey()) == e.getValue())) {
            long start = PerformanceDiagnostics.start();
            boolean success = action.apply(level, origin, targets);
            PerformanceDiagnostics.excavation(start, success ? targets.size() : 0);
            if (success) {
                level.setBlockAndUpdate(origin, controller.getBlockState().setValue(MoveControllerBlock.SPENT, true));
            }
        }
        controller.reset();
    }
}
