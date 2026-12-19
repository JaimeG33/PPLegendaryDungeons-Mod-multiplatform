package porker.pp_legendarydungeons.mixin.trades;

import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Mob.class)
public interface MobPersistenceAccess {
    @Accessor("persistenceRequired")
    void ppLegendaryDungeons$setPersistent(boolean value);
}
