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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public final class EnvironmentalMoves {
    private static final int RANGE = 4;
    private static DigAction dig;

    private EnvironmentalMoves() {}

    @FunctionalInterface
    public interface DigAction {
        boolean apply(ServerLevel level, BlockPos controller, Map<BlockPos, BlockState> targets);
    }

    public static void onDig(DigAction action) {
        dig = action;
    }

    public static void register() {
        SuspiciousStoneBlock.onUse(EnvironmentalMoves::clicked);
        CobblemonEvents.POKEMON_SENT_POST.subscribe(Priority.NORMAL, event -> {
            PokemonEntity pokemon = event.getPokemonEntity();
            event.getLevel().getServer().execute(() -> sent(pokemon));
            return Unit.INSTANCE;
        });
    }

    private static boolean eligible(ServerPlayer owner, PokemonEntity pokemon) {
        return owner != null && owner.isAlive() && !owner.isSpectator()
                && pokemon.level() == owner.level() && pokemon.isAlive() && !pokemon.isRemoved()
                && !pokemon.isBattling() && !pokemon.isBusy() && !pokemon.isBattleClone()
                && pokemon.getBeamMode() == 0 && !pokemon.getPokemon().isFainted()
                && pokemon.getPokemon().getOwnerPlayer() == owner
                && pokemon.getPokemon().getMoveSet().getMoveTemplates().stream()
                .anyMatch(move -> "dig".equals(move.getName()));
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
                    if (pos.getY() >= box.minY() - radius && pos.getY() <= box.maxY() + radius
                            && chunk.getBlockState(pos).getBlock() instanceof MoveControllerBlock
                            && chunk.getBlockEntity(pos) instanceof MoveController controller
                            && !controller.spent()) {
                        found.add(controller);
                    }
                }
            }
        }
        return found;
    }

    private static boolean close(MoveController controller, PokemonEntity pokemon) {
        BlockPos marker = controller.marker();
        return marker.distToCenterSqr(pokemon.position()) <= RANGE * RANGE
                && pokemon.level().hasChunksAt(marker.offset(-RANGE, -RANGE, -RANGE), marker.offset(RANGE, RANGE, RANGE))
                && pokemon.level().clip(new ClipContext(pokemon.getEyePosition(), marker.getCenter(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, pokemon)).getType() == HitResult.Type.MISS;
    }

    private static void sent(PokemonEntity pokemon) {
        ServerPlayer owner = pokemon.getPokemon().getOwnerPlayer();
        if (dig == null || !eligible(owner, pokemon)) return;
        nearby(owner.serverLevel(), pokemon.blockPosition(), RANGE + 1).stream()
                .filter(c -> close(c, pokemon))
                .filter(c -> c.getBlockPos().distToCenterSqr(owner.position()) <= 16 * 16)
                .min(Comparator.comparingDouble(c -> c.marker().distToCenterSqr(pokemon.position())))
                .ifPresent(c -> activate(owner, c, pokemon));
    }

    private static void clicked(ServerPlayer player, BlockPos pos, BlockState state) {
        ServerLevel level = player.serverLevel();
        List<MoveController> matching = nearby(level, pos, MoveController.MAX_DEPTH).stream()
                .filter(c -> c.owns(pos, state)).toList();
        if (matching.size() != 1 || dig == null) {
            unavailable(player);
            return;
        }
        MoveController controller = matching.getFirst();
        BlockPos origin = controller.marker();
        level.getEntitiesOfClass(PokemonEntity.class, new AABB(origin).inflate(RANGE),
                p -> close(controller, p) && eligible(player, p)).stream()
                .min(Comparator.comparingDouble(p -> origin.distToCenterSqr(p.position())))
                .ifPresentOrElse(p -> activate(player, controller, p), () ->
                        player.displayClientMessage(Component.translatable("move.pp_legendarydungeons.hint"), true));
    }

    private static void unavailable(ServerPlayer player) {
        player.displayClientMessage(Component.translatable("move.pp_legendarydungeons.unavailable"), true);
    }

    private static boolean conflict(MoveController controller, List<MoveController> nearby,
                                    Map<BlockPos, BlockState> targets) {
        for (MoveController other : nearby) {
            if (other == controller) continue;
            for (var target : targets.entrySet()) {
                if (other.owns(target.getKey(), target.getValue())) return true;
            }
        }
        return false;
    }

    private static void activate(ServerPlayer player, MoveController controller, PokemonEntity pokemon) {
        if (controller.active()) return;
        ServerLevel level = player.serverLevel();
        BlockPos origin = controller.getBlockPos();
        var neighbors = nearby(level, controller.bounds(), MoveController.MAX_DEPTH, true);
        if (!neighbors.contains(controller) || !controller.begin(level)) {
            unavailable(player);
            return;
        }
        if (conflict(controller, neighbors, controller.targets())) {
            controller.reset();
            unavailable(player);
            return;
        }
        player.displayClientMessage(Component.translatable("move.pp_legendarydungeons.start", pokemon.getDisplayName()), true);
        level.playSound(null, origin, SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 1, 0.75f);
    }

    static void finish(ServerLevel level, MoveController controller) {
        if (!controller.active() || controller.spent()) return;
        BlockPos origin = controller.getBlockPos();
        int remaining = controller.remaining(level);
        var neighbors = nearby(level, controller.bounds(), MoveController.MAX_DEPTH, true);
        if (remaining > 0 || !neighbors.contains(controller)) {
            level.scheduleTick(origin, controller.getBlockState().getBlock(), remaining > 0 ? remaining : 40);
            return;
        }

        var targets = controller.targets();
        if (dig != null && !conflict(controller, neighbors, targets)
                && targets.entrySet().stream().allMatch(e -> level.getBlockState(e.getKey()) == e.getValue())
                && dig.apply(level, origin, targets)) {
            level.setBlockAndUpdate(origin, controller.getBlockState().setValue(MoveControllerBlock.SPENT, true));
        }
        controller.reset();
    }
}
