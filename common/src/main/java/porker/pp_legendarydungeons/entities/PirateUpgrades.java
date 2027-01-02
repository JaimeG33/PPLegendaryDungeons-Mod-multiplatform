package porker.pp_legendarydungeons.entities;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.item.component.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.nbt.CompoundTag;
import static net.minecraft.world.item.enchantment.Enchantments.*;

final class PirateUpgrades {
    enum Kind { NONE, CROSSBOW, MELEE, TIP_SINGLE, TIP_ALL, STRENGTH }
    Kind choice = Kind.NONE;
    int pace = 2, melee, stage, pending, selected, prior;
    boolean bowUp, loadedTip, rocketSpent, resolved, vex;
    private UUID axeId, bowId;
    private ItemStack lastAxe, lastBow;
    private static final String ID = "eld_pirate_weapon";

    private UUID identity(ItemStack stack) {
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        if (data.hasUUID(ID)) return data.getUUID(ID);
        UUID id = UUID.randomUUID();
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag -> tag.putUUID(ID,id));
        return id;
    }

    void reconcile(PillagerPirate p) {
        var axe = p.plan.axe(p);
        var bow = p.plan.bow(p);
        if (lastAxe != axe) {
            lastAxe = axe;
            if (axe.is(Items.IRON_AXE)) {
                var id = identity(axe);
                if (!id.equals(axeId)) melee = 0;
                axeId = id;
            }
        }
        if (lastBow != bow) {
            lastBow = bow;
            if (bow.is(Items.CROSSBOW)) {
                var id = identity(bow);
                if (!id.equals(bowId)) bowUp = false;
                bowId = id;
            }
        }
        if (loadedTip && !bow.getOrDefault(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.EMPTY)
                .contains(Items.TIPPED_ARROW)) {
            loadedTip = false;
            p.plan.reason = "lost-tip";
        }
    }

    ItemStack captured = ItemStack.EMPTY;

    static Holder<Enchantment> key(PillagerPirate p, ResourceKey<Enchantment> id) {
        return p.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(id);
    }

    private int level(PillagerPirate p, ItemStack item, ResourceKey<Enchantment> id) {
        return item.getEnchantments().getLevel(key(p,id));
    }

    private Kind ranged(PillagerPirate p, ItemStack bow) {
        if (!bow.is(Items.CROSSBOW)) return Kind.NONE;
        if (level(p,bow,MULTISHOT)<1 || level(p,bow,QUICK_CHARGE)<3 || level(p,bow,PIERCING)<4)
            return Kind.CROSSBOW;
        if (stage == 0) return Kind.TIP_SINGLE;
        return stage == 1 && pending == 0 && !loadedTip ? Kind.TIP_ALL : Kind.NONE;
    }

    static int odds(int pace) { return Math.min(2,pace)*25; }

    boolean choose(PillagerPirate p, boolean summon) {
        resolved = false;
        vex = summon;
        var t = p.tactics;
        var h = t.current;
        var axe = p.plan.axe(p);
        var bow = p.plan.bow(p);
        choice = Kind.NONE;
        if (h != null && t.request) {
            choice = ranged(p,bow);
            if (choice == Kind.NONE && stage == 2) t.request = false;
        }
        if (choice == Kind.NONE && h != null && h.melee() && melee < 2 && axe.is(Items.IRON_AXE)
                && (level(p,axe,SHARPNESS)<5 || level(p,axe,KNOCKBACK)<2)) choice = Kind.MELEE;
        if (choice == Kind.NONE && h != null && h.pressure() && h.fresh >= 2 && (t.fortified || h.countered))
            choice = ranged(p,bow);
        if (choice == Kind.NONE && !t.request && p.water.canDrinkStrength()) choice = Kind.STRENGTH;
        if (choice == Kind.NONE || p.getRandom().nextInt(100) >= odds(pace)) {
            pace = Math.min(2,pace+1);
            choice = Kind.NONE;
            return false;
        }
        captured = choice == Kind.MELEE ? axe : bow;
        prior = choice == Kind.MELEE ? melee : stage;
        return true;
    }

    void commit(PillagerPirate p) {
        if (captured.isEmpty()) return;
        if (choice == Kind.MELEE) {
            if (captured != p.plan.axe(p) || prior != melee ||
                    level(p,captured,SHARPNESS)>=5 && level(p,captured,KNOCKBACK)>=2) return;
            var sharp = key(p,SHARPNESS);
            var knock = key(p,KNOCKBACK);
            EnchantmentHelper.updateEnchantments(captured, e -> {
                e.upgrade(sharp, Math.min(5,e.getLevel(sharp)+(melee == 0 ? 2 : 3)));
                e.upgrade(knock, Math.min(2,e.getLevel(knock)+1));
            });
            melee++;
        } else {
            if (captured != p.plan.bow(p) || stage != prior || ranged(p,captured) != choice) return;
            if (choice == Kind.CROSSBOW) {
                EnchantmentHelper.updateEnchantments(captured, e -> {
                    e.upgrade(key(p,MULTISHOT),1);
                    e.upgrade(key(p,QUICK_CHARGE),3);
                    e.upgrade(key(p,PIERCING),4);
                });
                bowUp = true;
                p.weapons.load = Math.min(p.weapons.load,CrossbowItem.getChargeDuration(captured,p));
            } else {
                stage++;
                if (stage == 1) selected = 1 + p.getRandom().nextInt(5);
                pending = stage == 1 ? selected : 6;
            }
            p.tactics.request = false;
        }
        if (p.tactics.current != null) p.tactics.current.fresh = 0;
        pace = 0;
    }

    ItemStack ammo(PillagerPirate p) {
        if (pending != 0) {
            var arrow = new ItemStack(Items.TIPPED_ARROW);
            var effects = new ArrayList<MobEffectInstance>();
            if (pending == 1 || pending == 6) effects.add(new MobEffectInstance(MobEffects.HARM,1));
            if (pending == 2 || pending == 6) effects.add(new MobEffectInstance(MobEffects.LEVITATION,160));
            if (pending == 3 || pending == 6) effects.add(new MobEffectInstance(MobEffects.POISON,225));
            if (pending == 4 || pending == 6) effects.add(new MobEffectInstance(MobEffects.CONFUSION,300));
            if (pending == 5 || pending == 6) effects.add(new MobEffectInstance(MobEffects.WEAKNESS,600));
            arrow.set(DataComponents.POTION_CONTENTS,new PotionContents(Optional.empty(),Optional.empty(),effects));
            return arrow;
        }
        if (p.tactics.fortified && !rocketSpent && bowUp && p.getTarget()!=null && p.distanceToSqr(p.getTarget())>36) {
            var rocket = new ItemStack(Items.FIREWORK_ROCKET);
            rocket.set(DataComponents.FIREWORKS,new Fireworks(1,Collections.nCopies(3,FireworkExplosion.DEFAULT)));
            return rocket;
        }
        return ItemStack.EMPTY;
    }

    void loaded(PillagerPirate p, ItemStack bow) {
        var contents = bow.getOrDefault(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.EMPTY);
        if (pending != 0 && contents.getItems().stream().anyMatch(s -> s.is(Items.TIPPED_ARROW)
                && Objects.equals(s.get(DataComponents.POTION_CONTENTS),ammo(p).get(DataComponents.POTION_CONTENTS)))) {
            pending = 0;
            loadedTip = true;
        }
        if (contents.contains(Items.FIREWORK_ROCKET)) rocketSpent = true;
    }

    void save(CompoundTag n) {
        if (axeId != null) n.putUUID("AxeId",axeId);
        if (bowId != null) n.putUUID("BowId",bowId);
        n.putInt("Pace",pace);
        n.putInt("Melee",melee);
        n.putInt("Tips",stage);
        n.putInt("Pending",pending);
        n.putInt("First",selected);
        n.putBoolean("Bow",bowUp);
        n.putBoolean("Loaded",loadedTip);
        n.putBoolean("Rocket",rocketSpent);
    }

    void load(CompoundTag n) {
        axeId = n.hasUUID("AxeId") ? n.getUUID("AxeId") : null;
        bowId = n.hasUUID("BowId") ? n.getUUID("BowId") : null;
        pace = n.contains("Pace") ? n.getInt("Pace") : 2;
        melee = n.getInt("Melee");
        stage = n.getInt("Tips");
        pending = n.getInt("Pending");
        selected = n.getInt("First");
        bowUp = n.getBoolean("Bow");
        loadedTip = n.getBoolean("Loaded");
        rocketSpent = n.getBoolean("Rocket");
        choice = Kind.NONE;
    }
}
