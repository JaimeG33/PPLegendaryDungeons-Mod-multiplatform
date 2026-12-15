package porker.pp_legendarydungeons.neoforge.events;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import porker.pp_legendarydungeons.dungeon_rules.events.DungeonRuleBlockEvents;

/** Preserve NeoForge's pre-use snapshot when forwarding placements to the shared rules. */
public final class DungeonPlacementNeoForgeEvents {
    private DungeonPlacementNeoForgeEvents() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, DungeonPlacementNeoForgeEvents::onPlace);
    }

    private static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        BlockState placed = event.getState();
        if (!(event instanceof BlockEvent.EntityMultiPlaceEvent)
                && isFlameChange(event.getBlockSnapshot().getState(), placed)) {
            return;
        }
        if (DungeonRuleBlockEvents.onPlaceBlock(level, event.getPos(), placed, player).isFalse()) {
            event.setCanceled(true);
        }
    }

    private static boolean isFlameChange(BlockState before, BlockState after) {
        if (before.is(BlockTags.FIRE) && after.isAir()) return true;
        // Require exactly a lit-state toggle. Placing a new campfire or adding
        // a candle must still pass through the dungeon placement restriction.
        return (before.is(BlockTags.CAMPFIRES) || before.is(BlockTags.CANDLES)
                || before.is(BlockTags.CANDLE_CAKES))
                && before.hasProperty(BlockStateProperties.LIT)
                && before.cycle(BlockStateProperties.LIT) == after;
    }
}
