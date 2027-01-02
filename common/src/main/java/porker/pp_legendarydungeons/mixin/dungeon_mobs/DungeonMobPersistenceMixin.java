package porker.pp_legendarydungeons.mixin.dungeon_mobs;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import porker.pp_legendarydungeons.features.dungeon_combat.CombatStateHolder;
import porker.pp_legendarydungeons.features.dungeon_combat.NativeDungeonCombat;
import porker.pp_legendarydungeons.features.dungeon_mobs.DungeonMobDataHolder;
import porker.pp_legendarydungeons.features.dungeon_mobs.DungeonMobManager;
import porker.pp_legendarydungeons.features.dungeon_mobs.DungeonMobPersistentData;
import porker.pp_legendarydungeons.features.dungeon_mobs.VanillaMobAggressionBridge;

/** Adds one isolated persistent encounter compound to ordinary vanilla mobs. */
@Mixin(Mob.class)
public abstract class DungeonMobPersistenceMixin implements DungeonMobDataHolder, CombatStateHolder {
    @Shadow @Final
    protected GoalSelector targetSelector;
    @Shadow @Final
    protected GoalSelector goalSelector;
    @Shadow
    protected MoveControl moveControl;

    @Override
    public void ppLegendaryDungeons$setMoveControl(MoveControl control) {
        moveControl = control;
    }

    @Override
    public GoalSelector ppLegendaryDungeons$getGoalSelector() {
        return goalSelector;
    }

    @Override
    public GoalSelector ppLegendaryDungeons$getTargetSelector() {
        return targetSelector;
    }

    @Unique
    private NativeDungeonCombat ppLegendaryDungeons$nativeCombat;

    @Override
    public NativeDungeonCombat ppLegendaryDungeons$getNativeCombat() {
        return ppLegendaryDungeons$nativeCombat;
    }

    @Override
    public void ppLegendaryDungeons$setNativeCombat(NativeDungeonCombat combat) {
        ppLegendaryDungeons$nativeCombat = combat;
    }
    @Unique
    private DungeonMobPersistentData ppLegendaryDungeons$dungeonMobData;

    @Unique
    private boolean ppLegendaryDungeons$pendingDungeonMobRegistration;

    @Unique
    private boolean ppLegendaryDungeons$resolveHomeOnRegistration;

    @Override
    public DungeonMobPersistentData ppLegendaryDungeons$getDungeonMobData() {
        return ppLegendaryDungeons$dungeonMobData;
    }

    @Override
    public void ppLegendaryDungeons$setDungeonMobData(
            DungeonMobPersistentData data
    ) {
        ppLegendaryDungeons$dungeonMobData = data;
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void ppLegendaryDungeons$saveDungeonMobData(
            CompoundTag tag,
            CallbackInfo callback
    ) {
        if (ppLegendaryDungeons$dungeonMobData == null) {
            return;
        }

        Mob mob = (Mob) (Object) this;
        ppLegendaryDungeons$resolvePendingHome(mob);

        tag.put(
                DungeonMobPersistentData.ROOT_NBT_KEY,
                ppLegendaryDungeons$dungeonMobData.save()
        );
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void ppLegendaryDungeons$loadDungeonMobData(
            CompoundTag tag,
            CallbackInfo callback
    ) {
        Mob mob = (Mob) (Object) this;
        NativeDungeonCombat.detach(mob);
        ppLegendaryDungeons$pendingDungeonMobRegistration = false;
        ppLegendaryDungeons$resolveHomeOnRegistration = false;

        if (!tag.contains(DungeonMobPersistentData.ROOT_NBT_KEY)) {
            ppLegendaryDungeons$dungeonMobData = null;
            if (mob.level() instanceof ServerLevel) {
                DungeonMobManager.unregister(mob.getUUID());
            }
            return;
        }

        CompoundTag dungeonMobTag =
                tag.getCompound(DungeonMobPersistentData.ROOT_NBT_KEY);
        boolean hasSavedHome = dungeonMobTag.contains("Home");

        DungeonMobPersistentData.load(
                dungeonMobTag,
                BlockPos.ZERO
        ).ifPresentOrElse(data -> {
            ppLegendaryDungeons$dungeonMobData = data;

            /*
             * /summon applies the requested command coordinates after the custom
             * NBT read. Register on the first real mob tick instead, when both
             * position and UUID are final. Existing saved entities keep their
             * explicit Home value; only Home-less manual NBT resolves lazily.
             */
            if (mob.level() instanceof ServerLevel) {
                ppLegendaryDungeons$pendingDungeonMobRegistration = true;
                ppLegendaryDungeons$resolveHomeOnRegistration = !hasSavedHome;
            }
        }, () -> {
            ppLegendaryDungeons$dungeonMobData = null;
            if (mob.level() instanceof ServerLevel) {
                DungeonMobManager.unregister(mob.getUUID());
            }
        });
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void ppLegendaryDungeons$finishDungeonMobRegistration(
            CallbackInfo callback
    ) {
        if (!ppLegendaryDungeons$pendingDungeonMobRegistration
                || ppLegendaryDungeons$dungeonMobData == null) {
            return;
        }

        Mob mob = (Mob) (Object) this;
        if (!(mob.level() instanceof ServerLevel)) {
            return;
        }

        ppLegendaryDungeons$resolvePendingHome(mob);
        ppLegendaryDungeons$pendingDungeonMobRegistration = false;
        DungeonMobManager.registerLoaded(
                mob,
                ppLegendaryDungeons$dungeonMobData
        );
    }

    /** Enrolled actors use the new eligibility check. Legacy mobs retain their existing bridge. */
    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void ppLegendaryDungeons$protectDungeonMobTarget(
            LivingEntity target,
            CallbackInfo callback
    ) {
        Mob mob = (Mob) (Object) this;
        if ((target != null && ppLegendaryDungeons$pendingDungeonMobRegistration
                && ppLegendaryDungeons$dungeonMobData != null && ppLegendaryDungeons$dungeonMobData.combat() != null)
                || NativeDungeonCombat.rejectsTarget(mob, target)
                || (ppLegendaryDungeons$nativeCombat == null
                    && VanillaMobAggressionBridge.shouldCancelTargetChange(mob, target))) {
            callback.cancel();
        }
    }

    @Inject(method = "setTarget", at = @At("RETURN"))
    private void ppLegendaryDungeons$validateAcceptedTarget(LivingEntity requested, CallbackInfo callback) {
        if (requested != null && ppLegendaryDungeons$nativeCombat != null) {
            NativeDungeonCombat.validateNativeTarget((Mob) (Object) this);
        }
    }

    @Inject(method = "serverAiStep", at = @At("HEAD"))
    private void ppLegendaryDungeons$validateDungeonTarget(CallbackInfo callback) {
        if (ppLegendaryDungeons$nativeCombat != null || (ppLegendaryDungeons$dungeonMobData != null
                && ppLegendaryDungeons$dungeonMobData.combat() != null)) {
            NativeDungeonCombat.validateNativeTarget((Mob) (Object) this);
        }
    }

    @Unique
    private void ppLegendaryDungeons$resolvePendingHome(Mob mob) {
        if (!ppLegendaryDungeons$resolveHomeOnRegistration
                || ppLegendaryDungeons$dungeonMobData == null) {
            return;
        }

        ppLegendaryDungeons$dungeonMobData =
                ppLegendaryDungeons$dungeonMobData.withHomePosition(
                        mob.blockPosition()
                );
        ppLegendaryDungeons$resolveHomeOnRegistration = false;
    }
}
