package porker.pp_legendarydungeons.mixin.pirate;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import porker.pp_legendarydungeons.client.PillagerPirateRenderer;
import porker.pp_legendarydungeons.items.PillagerPirateStandItem;
import porker.pp_sas.client.layer.SkeletonLayer;
import porker.pp_sas.client.model.CorpseModels;

import java.util.List;

@Mixin(value = SkeletonLayer.class, remap = false)
abstract class PirateStandModelMixin {
    @Unique private List<CorpseModels.Material> ppLegendaryDungeons$pirate;

    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE",
            target = "Lporker/pp_sas/client/model/CorpseModels;get(Lporker/pp_sas/stand/CorpseState$Body;Lporker/pp_sas/stand/PlayerLook;)Ljava/util/List;"))
    private List<CorpseModels.Material> ppLegendaryDungeons$stand(
            List<CorpseModels.Material> original, @Local(argsOnly = true) ArmorStand stand) {
        if (!PillagerPirateStandItem.matches(stand)) return original;
        if (ppLegendaryDungeons$pirate == null) ppLegendaryDungeons$pirate = PillagerPirateRenderer.standMaterials();
        return ppLegendaryDungeons$pirate;
    }
}
