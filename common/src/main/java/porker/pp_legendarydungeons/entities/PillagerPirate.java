package porker.pp_legendarydungeons.entities;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.level.Level;

public final class PillagerPirate extends Pillager {
    public PillagerPirate(EntityType<? extends PillagerPirate> type, Level level) {
        super(type, level);
        setNoAi(true);
    }

    @Override
    protected void registerGoals() {
        // Leave the pirate inert until its encounter behavior is defined.
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        // Mob reads an absent NoAI as false, including on /summon.
        setNoAi(true);
    }

    @Override
    public boolean canJoinRaid() {
        return false;
    }

    @Override
    public boolean canBeLeader() {
        return false;
    }

    @Override
    protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
        // Keep the preview pose empty-handed. Explicit equipment still works.
    }
}
