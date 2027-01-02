package porker.pp_legendarydungeons.features.dungeon_combat;

import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.GoalSelector;

public interface CombatStateHolder {
    void ppLegendaryDungeons$setMoveControl(MoveControl control);

    GoalSelector ppLegendaryDungeons$getTargetSelector();

    GoalSelector ppLegendaryDungeons$getGoalSelector();

    NativeDungeonCombat ppLegendaryDungeons$getNativeCombat();

    void ppLegendaryDungeons$setNativeCombat(NativeDungeonCombat combat);
}
