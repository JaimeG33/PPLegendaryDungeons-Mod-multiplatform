package porker.pp_legendarydungeons.mixin.pirate;

import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import porker.pp_sas.client.model.CorpseModels;

@Mixin(value = CorpseModels.Parts.class, remap = false)
public interface PiratePartsInvoker {
    @Invoker("<init>")
    static CorpseModels.Parts createPirateParts(ModelPart root) {
        throw new AssertionError();
    }
}
