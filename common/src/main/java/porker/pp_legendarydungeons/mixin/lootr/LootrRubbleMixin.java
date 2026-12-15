package porker.pp_legendarydungeons.mixin.lootr;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import porker.pp_legendarydungeons.compat.lootr.RubbleAppearance;

/** Keep transient client state on the converted entity. No Lootr class reference at runtime without Lootr. */
@Pseudo
@Mixin(targets = "noobanidus.mods.lootr.common.block.entity.LootrBrushableBlockEntity", remap = false)
public abstract class LootrRubbleMixin implements RubbleAppearance {
    @Unique private boolean ppLegendaryDungeons$rubble;

    @Override
    public boolean ppLegendaryDungeons$showRubble() {
        return ppLegendaryDungeons$rubble;
    }

    @Override
    public void ppLegendaryDungeons$showRubble(boolean value) {
        ppLegendaryDungeons$rubble = value;
    }
}
