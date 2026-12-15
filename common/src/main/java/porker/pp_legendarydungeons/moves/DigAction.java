package porker.pp_legendarydungeons.moves;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import porker.pp_legendarydungeons.blocks.SuspiciousStoneBlock;
import porker.pp_legendarydungeons.setup.ModBlocks;

import java.util.LinkedHashMap;
import java.util.Map;

/** One synchronous Dig completion on the server thread, after controller validation. */
public final class DigAction {
    private static final int STAGE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final int MAX_BURSTS = 64;

    private DigAction() {}

    public static boolean excavate(ServerLevel level, BlockPos origin, Map<BlockPos, BlockState> targets) {
        // The controller has already filtered event and group membership. Each
        // stone carries its own result so one group may mix lining and openings.
        if (targets.isEmpty()) return false;
        Map<BlockPos, BlockState> placed = new LinkedHashMap<>();
        for (var entry : targets.entrySet()) {
            BlockPos pos = entry.getKey();
            BlockState stone = entry.getValue();
            BlockState result = stone.getBlock() instanceof SuspiciousStoneBlock
                    && level.getBlockState(pos) == stone ? replacement(stone) : null;
            if (result == null || !level.setBlock(pos, result, STAGE)) {
                placed.forEach((changed, replacement) -> {
                    if (level.getBlockState(changed) == replacement) {
                        level.setBlock(changed, targets.get(changed), STAGE);
                    }
                });
                return false;
            }
            placed.put(pos, result);
        }

        // Defer neighboring physics until all replacements are in place.
        int bursts = 0;
        for (var entry : placed.entrySet()) {
            BlockPos pos = entry.getKey();
            BlockState stone = targets.get(pos);
            level.updateNeighborsAt(pos, stone.getBlock());
            entry.getValue().updateNeighbourShapes(level, pos, Block.UPDATE_CLIENTS);
            if (stone.getValue(SuspiciousStoneBlock.RESULT) == SuspiciousStoneBlock.Result.BURST
                    && bursts++ < MAX_BURSTS) {
                BlockState texture = stone.getValue(SuspiciousStoneBlock.APPEARANCE).displayedState();
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, texture),
                        pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        14, 0.35, 0.35, 0.35, 0.08);
            }
        }

        level.sendParticles(ParticleTypes.POOF, origin.getX() + 0.5, origin.getY() + 1.3,
                origin.getZ() + 0.5, 24, 0.65, 0.4, 0.65, 0.05);
        level.playSound(null, origin, SoundEvents.DEEPSLATE_BREAK, SoundSource.BLOCKS, 1.0F, 0.65F);
        level.playSound(null, origin, SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 0.9F, 1.1F);
        for (var player : level.players()) {
            if (origin.distToCenterSqr(player.position()) <= 144) {
                player.displayClientMessage(Component.translatable("move.pp_legendarydungeons.complete"), true);
            }
        }
        return true;
    }

    private static BlockState replacement(BlockState stone) {
        return switch (stone.getValue(SuspiciousStoneBlock.RESULT)) {
            case AIR, BURST -> Blocks.AIR.defaultBlockState();
            case GRAVEL -> ModBlocks.LOOSE_RUBBLE.get().defaultBlockState();
            case FALLING_GRAVEL -> Blocks.GRAVEL.defaultBlockState();
            case KEEP -> stone.getValue(SuspiciousStoneBlock.APPEARANCE).displayedState();
        };
    }
}
