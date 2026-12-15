package porker.pp_legendarydungeons.items.maps.charting;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.block.Blocks;

/** Short-lived work request. Leave schedules, restocking, profession and panic behaviour to vanilla. */
final class ChartStation {
    private WalkTarget walk;
    private BlockPosTracker look;

    static boolean accepts(AbstractVillager expert) {
        return expert instanceof WanderingTrader || expert instanceof Villager villager
                && villager.getVillagerData().getProfession() == VillagerProfession.CARTOGRAPHER;
    }

    static boolean available(AbstractVillager expert) {
        if (!expert.isAlive() || expert.isBaby() || expert.isSleeping() || expert.isTrading()
                || expert.isOnFire()) {
            return false;
        }
        if (!(expert instanceof Villager villager)) return true;
        var brain = villager.getBrain();
        return !villager.isNoAi() && !brain.isActive(Activity.PANIC) && !brain.isActive(Activity.HIDE)
                && !brain.isActive(Activity.RAID) && !brain.isActive(Activity.PRE_RAID);
    }

    static boolean table(ServerLevel level, BlockPos pos) {
        return level.hasChunkAt(pos) && level.getBlockState(pos).is(Blocks.CARTOGRAPHY_TABLE);
    }

    static BlockPos claimedTable(ServerLevel level, Villager villager) {
        GlobalPos site = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).orElse(null);
        if (site == null || !site.dimension().equals(level.dimension()) || !table(level, site.pos())
                || !level.getPoiManager().existsAtPosition(PoiTypes.CARTOGRAPHER, site.pos())) return null;
        return site.pos();
    }

    boolean work(Villager villager, BlockPos table, int age) {
        var brain = villager.getBrain();
        // Same working distance as WorkAtPoi. Calling WorkAtPoi.start directly also restocks trades.
        if (!table.closerToCenterThan(villager.position(), 1.73)) {
            if (age % 10 == 0) {
                walk = new WalkTarget(table, 0.55F, 1);
                brain.setMemory(MemoryModuleType.WALK_TARGET, walk);
            }
            return false;
        }
        if (look == null) look = new BlockPosTracker(table);
        brain.setMemory(MemoryModuleType.LOOK_TARGET, look);
        if (brain.getMemory(MemoryModuleType.WALK_TARGET).isPresent()) {
            brain.eraseMemory(MemoryModuleType.WALK_TARGET);
            villager.getNavigation().stop();
        }
        villager.getLookControl().setLookAt(table.getX() + 0.5, table.getY() + 0.75, table.getZ() + 0.5);
        return true;
    }

    void release(Villager villager) {
        var brain = villager.getBrain();
        if (walk != null && brain.getMemory(MemoryModuleType.WALK_TARGET).orElse(null) == walk) {
            brain.eraseMemory(MemoryModuleType.WALK_TARGET);
            villager.getNavigation().stop();
        }
        if (look != null && brain.getMemory(MemoryModuleType.LOOK_TARGET).orElse(null) == look) {
            brain.eraseMemory(MemoryModuleType.LOOK_TARGET);
        }
    }
}
