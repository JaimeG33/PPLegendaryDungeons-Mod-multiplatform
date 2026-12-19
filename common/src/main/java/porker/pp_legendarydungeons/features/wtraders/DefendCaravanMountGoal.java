package porker.pp_legendarydungeons.features.wtraders;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;

/** Separate timestamp from vanilla's rider-defense goal. Use the existing llama ranged attack. */
public final class DefendCaravanMountGoal extends TargetGoal {
    private final Llama llama;
    private int lastAttack = -1;

    public DefendCaravanMountGoal(Llama llama) {
        super(llama, false);
        this.llama = llama;
        setFlags(EnumSet.of(Flag.TARGET));
    }

    public static boolean isProtected(Llama llama, Entity candidate) {
        if (!(llama.getLeashHolder() instanceof PokemonEntity mount)) return false;
        var trader = CopperajahTrader.seatedTrader(mount);
        return trader != null && (candidate == mount || candidate == trader);
    }

    @Override public boolean canUse() {
        if (!(llama.getLeashHolder() instanceof PokemonEntity mount)
                || CopperajahTrader.seatedTrader(mount) == null
                || !(mount.getLastHurtByMob() instanceof Player attacker)
                || mount.getLastHurtByMobTimestamp() == lastAttack
                || !canAttack(attacker, TargetingConditions.DEFAULT)) return false;
        targetMob = attacker;
        return true;
    }

    @Override public void start() {
        if (llama.getLeashHolder() instanceof PokemonEntity mount) {
            lastAttack = mount.getLastHurtByMobTimestamp();
            llama.setTarget(targetMob);
        }
        super.start();
    }

    @Override public boolean canContinueToUse() {
        return llama.getLeashHolder() instanceof PokemonEntity mount
                && CopperajahTrader.seatedTrader(mount) != null && super.canContinueToUse();
    }
}
