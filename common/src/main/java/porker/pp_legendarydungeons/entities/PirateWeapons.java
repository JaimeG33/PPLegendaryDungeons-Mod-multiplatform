package porker.pp_legendarydungeons.entities;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static porker.pp_legendarydungeons.entities.PirateTuning.*;

final class PirateWeapons {
    private ItemStack bow = ItemStack.EMPTY;
    private LivingEntity aimingAt;
    private int cooldown;
    boolean landed;
    boolean ready() { return cooldown == 0; }
    int load, aim;

    boolean hasBow(PillagerPirate pirate) {
        return pirate.getOffhandItem().is(Items.CROSSBOW);
    }

    void tick(PillagerPirate pirate) {
        if (cooldown > 0) cooldown--;
        if (bow != pirate.plan.bow(pirate)) {
            bow = pirate.plan.bow(pirate);
            load = 0;
            pause(pirate);
        }
    }

    void pause(PillagerPirate pirate) {
        aim = 0;
        aimingAt = null;
        pirate.charge(0);
    }

    boolean attack(PillagerPirate p, LivingEntity target, boolean contact, boolean inRange) {
        landed = false;
        boolean attacked = false;
        if (contact && cooldown == 0) {
            cooldown = MELEE;
            p.swing(InteractionHand.MAIN_HAND);
            landed = p.doHurtTarget(target);
            attacked = true;
        }
        if (!hasBow(p) || !inRange || !target.isAlive()) {
            pause(p);
            return attacked;
        }
        if (!CrossbowItem.isCharged(bow)) {
            pause(p);
            if (!p.swinging) {
                int duration = Math.max(1, CrossbowItem.getChargeDuration(bow, p));
                load = Math.min(duration,load+1);
                p.charge(load * 100 / duration);
                if (load >= duration) {
                    // Pass accumulated use time to vanilla so enchantments and ammunition still apply.
                    bow.releaseUsing(p.level(), p, bow.getUseDuration(p) - duration);
                    p.upgrades.loaded(p,bow);
                    load = 0;
                    p.charge(0);
                }
            }
            return attacked;
        }
        if (aimingAt != target) pause(p);
        var contents = bow.getOrDefault(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES,
                net.minecraft.world.item.component.ChargedProjectiles.EMPTY);
        boolean rocket = contents.contains(Items.FIREWORK_ROCKET);
        if (!p.plan.safe(p,target,rocket?5:0,contents.getItems().size()>1,
                !rocket && bow.getEnchantments().getLevel(PirateUpgrades.key(p,
                        net.minecraft.world.item.enchantment.Enchantments.PIERCING)) > 0)) {
            pause(p);
            return attacked;
        }
        aimingAt = target;
        p.charge(100);
        if (++aim < (p.plan.step == PiratePlan.Step.FOLLOW ? FOLLOW_AIM : AIM)) return attacked;
        p.performRangedAttack(target, 1);
        if (!CrossbowItem.isCharged(bow)) p.upgrades.loadedTip = false;
        pause(p);
        return true;
    }
}
