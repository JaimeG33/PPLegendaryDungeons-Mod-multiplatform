package porker.pp_legendarydungeons.entities;

import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.*;
import porker.pp_legendarydungeons.setup.PillagerPirates;
import static net.minecraft.world.InteractionHand.*;

final class PiratePlan {
    enum Step { FREE, CHAIN, SPLASH, FIRST, FOLLOW, WAIT, LAST, THINK, ASSAULT }
    Step step = Step.FREE;
    UUID flight;
    int generation, missing, dry, swap, time, tell, thrusts, recoil, catching;
    boolean initialized, main, off, volley;
    ItemStack storedAxe = ItemStack.EMPTY, storedBow = ItemStack.EMPTY;
    ItemStack water = ItemStack.EMPTY, storm = ItemStack.EMPTY;
    String reason = "-";

    ItemStack axe(PillagerPirate p) { return main ? storedAxe : p.getMainHandItem(); }
    ItemStack bow(PillagerPirate p) { return off ? storedBow : p.getOffhandItem(); }
    boolean assault() { return step == Step.ASSAULT; }
    boolean ranged() { return assault() || step == Step.FIRST || step == Step.FOLLOW || step == Step.WAIT || step == Step.LAST; }

    private ItemStack stormWeapon(PillagerPirate p) {
        ItemStack item = new ItemStack(Items.TRIDENT);
        item.enchant(PirateUpgrades.key(p,Enchantments.LOYALTY),1);
        item.enchant(PirateUpgrades.key(p,Enchantments.CHANNELING),3);
        return item;
    }

    void catchStorm(ItemStack stack) {
        flight = null;
        storm = stack;
        missing = 0;
    }

    void tick(PillagerPirate p, LivingEntity target) {
        if (!initialized) {
            initialized = true;
            storm = stormWeapon(p);
            water = new ItemStack(Items.TRIDENT);
            water.enchant(PirateUpgrades.key(p,Enchantments.RIPTIDE),3);
        }
        if (flight != null) {
            if (((ServerLevel)p.level()).getEntity(flight) instanceof PirateTrident) missing = 0;
            else if (++missing >= 200) {
                generation++;
                catchStorm(stormWeapon(p));
                reason = "expired-flight";
            }
        }
        dry = p.isInWater() ? 0 : Math.min(20,dry+1);
        if (swap > 0) swap--;
        if (recoil > 0) recoil--;
        if (step != Step.FREE && !p.water.reserved()) {
            time++;
            if (target == null || p.tactics.opponent != target) stop(p,"target");
            else if (step == Step.CHAIN && (!p.isWithinMeleeAttackRange(target) || !p.hasLineOfSight(target))) stop(p,"reach");
            else if (step != Step.CHAIN && p.distanceToSqr(target)<=25) stop(p,"close");
            else if (time >= (assault()?PirateTuning.ASSAULT_LIMIT:step == Step.THINK?30:step==Step.SPLASH?40:120)) stop(p,"deadline");
        }
        if (target == null && !p.water.reserved() && (main || off)) restore(p);
        if (catching > 0) catching--;
        if (p.action()==PillagerPirate.Action.STRENGTH) return;
        p.pose(step == Step.THINK ? 1 : catching > 0 && assault() ? 5 :
                recoil > 0 ? 4 : tell > 0 ? (assault()?2:3) : 0);
    }

    void reserveRod(PillagerPirate p) {
        if (off && p.getOffhandItem().is(Items.TRIDENT)) storm=p.getOffhandItem();
        equip(p,OFF_HAND,ItemStack.EMPTY);
    }

    void dual(PillagerPirate p) {
        if (step!=Step.FREE) stop(p,"dive");
        if (!main && !water.isEmpty()) thrust(p);
        if (!storm.isEmpty() && (!off || p.getOffhandItem().isEmpty())) holdStorm(p,OFF_HAND);
    }

    void fireStorm(PillagerPirate p,LivingEntity t) {
        if (swap==0 && flight==null && p.distanceToSqr(t)<=576 && p.hasLineOfSight(t)) launch(p,t,OFF_HAND);
        else tell=0;
    }

    void shore(PillagerPirate p,LivingEntity t,boolean volleyWindow) {
        if (swap>0) return;
        if (main && dry>=20) { restore(p); return; }
        if (off && (t==null || !safe(p,t,3,false,false))) { restore(p); step=Step.FREE; return; }
        if (t==null || !p.hasLineOfSight(t) || p.distanceToSqr(t)>576) { p.weapons.pause(p); tell=0; return; }
        if (off) {
            boolean last=step==Step.LAST;
            if (flight!=null || !p.getOffhandItem().is(Items.TRIDENT)) { restore(p); return; }
            if (launch(p,t,OFF_HAND)) {
                restore(p);
                step=last?Step.FREE:Step.FOLLOW;
                time=0;
            }
        } else if (volleyWindow && !storm.isEmpty() && p.distanceToSqr(t)>25
                && (step==Step.WAIT || step==Step.FREE && CrossbowItem.isCharged(bow(p)))
                && safe(p,t,3,false,false)) {
            step=step==Step.WAIT?Step.LAST:Step.FIRST;
            holdStorm(p,OFF_HAND);
        } else if (p.weapons.attack(p,t,false,true) && step==Step.FOLLOW) step=Step.WAIT;
    }

    void continueChain(PillagerPirate p,LivingEntity target,boolean contact,boolean inRange) {
        if (swap>0) return;
        boolean last=p.weapons.ready() && --thrusts==0;
        p.weapons.attack(p,target,contact,inRange);
        if (last) stop(p,"chain");
    }

    void opener(PillagerPirate p,LivingEntity t) {
        if (!p.getMainHandItem().is(Items.IRON_AXE)) return;
        p.weapons.attack(p,t,true,false);
        if (p.weapons.landed && !water.isEmpty()) {
            start(p,Step.CHAIN);
            thrusts=2;
            thrust(p);
        }
    }

    private void equip(PillagerPirate p, InteractionHand hand, ItemStack stack) {
        if (hand == MAIN_HAND && !main) { storedAxe = p.getMainHandItem(); main = true; }
        if (hand == OFF_HAND && !off) { storedBow = p.getOffhandItem(); off = true; }
        p.setItemInHand(hand,stack);
        swap = PirateTuning.SWAP;
        p.weapons.pause(p);
    }

    void restore(PillagerPirate p) {
        if (main) {
            if (p.getMainHandItem().is(Items.TRIDENT)) {
                if (assault()) storm = p.getMainHandItem();
                else water = p.getMainHandItem();
            }
            p.setItemInHand(MAIN_HAND,storedAxe);
            main = false;
            storedAxe = ItemStack.EMPTY;
        }
        if (off) {
            if (p.getOffhandItem().is(Items.TRIDENT)) storm = p.getOffhandItem();
            p.setItemInHand(OFF_HAND,storedBow);
            off = false;
            storedBow = ItemStack.EMPTY;
        }
        p.weapons.pause(p);
        swap = PirateTuning.SWAP;
    }

    void stop(PillagerPirate p,String why) {
        if (main || off) restore(p);
        if (assault() && p.tactics.current != null) p.tactics.current.resetRange();
        step = Step.FREE;
        reason = why;
        tell = time = 0;
        p.pose(0);
    }

    private void start(PillagerPirate p, Step next) {
        if (main || off) restore(p);
        step = next;
        time = tell = 0;
    }

    private void holdStorm(PillagerPirate p, InteractionHand hand) {
        equip(p,hand,storm);
        storm = ItemStack.EMPTY;
    }

    private void thrust(PillagerPirate p) {
        equip(p,MAIN_HAND,water);
        water = ItemStack.EMPTY;
    }

    private ItemStack splash(PillagerPirate p) {
        if (p.getRandom().nextInt(4)!=0) return PotionContents.createItemStack(Items.SPLASH_POTION,Potions.HARMING);
        ItemStack item = new ItemStack(Items.SPLASH_POTION);
        item.set(DataComponents.POTION_CONTENTS,new PotionContents(Optional.empty(),Optional.empty(),List.of(
                new MobEffectInstance(MobEffects.BLINDNESS,60),new MobEffectInstance(MobEffects.CONFUSION,120),
                new MobEffectInstance(MobEffects.POISON,100))));
        return item;
    }

    boolean safe(PillagerPirate p,LivingEntity target,double radius,boolean multi,boolean pierce) {
        Vec3 start = p.getEyePosition(), end = target.getBoundingBox().getCenter();
        if (radius>0 && start.distanceTo(end)<=radius) return false;
        Vec3 line = end.subtract(start);
        if (pierce) line = line.normalize().scale(32);
        for (var ally : p.level().getEntities(p,new AABB(start,start.add(line)).inflate(9),
                e -> e instanceof LivingEntity && e != target && p.isAlliedTo(e))) {
            for (int i = multi?-1:0; i <= (multi?1:0); i++) {
                Vec3 stop = start.add(line.yRot(i*.174533f));
                var box = ally.getBoundingBox();
                if (box.inflate(.3).clip(start,stop).isPresent() || radius>0 && box.inflate(radius).contains(stop)) return false;
            }
        }
        return true;
    }

    private boolean launch(PillagerPirate p,LivingEntity target,InteractionHand hand) {
        if (!p.getItemInHand(hand).is(Items.TRIDENT) || !safe(p,target,3,false,false)) {
            tell = 0;
            return false;
        }
        if (++tell < PirateTuning.TRIDENT_AIM) return false;
        tell = 0;
        var projectile = PillagerPirates.STORM.get().create(p.level());
        if (projectile == null) return false;
        projectile.launch(p,target,p.getItemInHand(hand),++generation);
        if (!p.level().addFreshEntity(projectile)) return false;
        flight = projectile.getUUID();
        p.setItemInHand(hand,ItemStack.EMPTY);
        p.playSound(SoundEvents.TRIDENT_THROW.value(),1,1);
        recoil = 4;
        return true;
    }

    // Called after emergency drinks and magic. The two ranged hands run independently in Assault.
    boolean act(PillagerPirate p, LivingEntity target, boolean contact, boolean inRange) {
        var t = p.tactics;
        var h = t.current;
        boolean far = p.distanceToSqr(target)>25;
        if (swap>0) return true;
        if (!assault() && far && h!=null && h.assault() && !storm.isEmpty()) {
            start(p,Step.ASSAULT);
            h.resetRange();
            holdStorm(p,MAIN_HAND);
            return true;
        }
        if (step==Step.FREE && !p.swinging && t.pending>0 && t.medium(p) && safe(p,target,4,false,false)) {
            start(p,Step.SPLASH);
            t.pending = 0;
            equip(p,OFF_HAND,splash(p));
            return true;
        }
        if (!inRange) tell = 0;
        switch (step) {
            case THINK -> { return true; }
            case SPLASH -> {
                if (t.medium(p) && safe(p,target,4,false,false) && p.getOffhandItem().is(Items.SPLASH_POTION)) {
                    var potion = new ThrownPotion(p.level(),p);
                    potion.setItem(p.getOffhandItem());
                    Vec3 delta = target.position().subtract(potion.position());
                    potion.shoot(delta.x,delta.y+delta.horizontalDistance()*.22,delta.z,1.0f,1);
                    if (p.level().addFreshEntity(potion)) {
                        p.playSound(SoundEvents.SPLASH_POTION_THROW,1,1);
                        t.throwWait = PirateTuning.THROW_WAIT;
                    }
                }
                stop(p,"splash");
                return true;
            }
            case ASSAULT -> {
                if (!storm.isEmpty()) {
                    p.setItemInHand(MAIN_HAND,storm);
                    storm = ItemStack.EMPTY;
                }
                if (flight==null && catching==0 && inRange && (tell>0 || t.side>=0 || !CrossbowItem.isCharged(bow(p))
                        || p.weapons.aim>=5)) launch(p,target,MAIN_HAND);
                p.weapons.attack(p,target,false,inRange);
                return true;
            }
            case FIRST, LAST -> {
                if (inRange && launch(p,target,OFF_HAND)) {
                    boolean last = step==Step.LAST;
                    restore(p);
                    step = last ? (volley ? Step.THINK : Step.FREE) : Step.FOLLOW;
                    if (last && h!=null) h.countered = true;
                    time = 0;
                }
                return true;
            }
            case FOLLOW, WAIT -> {
                if (step==Step.WAIT && !storm.isEmpty()) {
                    step = Step.LAST;
                    time = 0;
                    holdStorm(p,OFF_HAND);
                } else if (p.weapons.attack(p,target,false,inRange) && step==Step.FOLLOW) {
                    step = Step.WAIT;
                    time = 0;
                }
                return true;
            }
            case CHAIN -> {
                continueChain(p,target,contact,inRange);
                return true;
            }
            default -> {}
        }
        if (p.isInWater() && !main && !water.isEmpty()) { thrust(p); return true; }
        if (main && dry>=20) { restore(p); return true; }
        boolean counter = h!=null && h.pressure() && t.counterWait==0 && far && inRange
                && !storm.isEmpty() && p.weapons.hasBow(p);
        double throwScore = 25*t.side + (t.elevated ? 30 : 0);
        double shootScore = -25*t.side + (t.retreat ? 35 : 0);
        if (counter && !p.swinging && CrossbowItem.isCharged(bow(p)) && throwScore >= shootScore) {
            volley = true;
            start(p,Step.FIRST);
            holdStorm(p,OFF_HAND);
            t.counterWait=PirateTuning.COUNTER_WAIT;
            return true;
        }
        boolean attacked = p.weapons.attack(p,target,contact,inRange);
        if (counter && attacked) {
            volley = false;
            start(p,Step.LAST);
            holdStorm(p,OFF_HAND);
            t.counterWait=PirateTuning.COUNTER_WAIT;
        } else if (p.weapons.landed && h!=null && h.melee() && !main && !water.isEmpty()
                && p.getMainHandItem().is(Items.IRON_AXE)) {
            start(p,Step.CHAIN);
            thrusts = 2 + p.getRandom().nextInt(2);
            thrust(p);
        }
        return attacked;
    }

    void save(PillagerPirate p,CompoundTag n) {
        var t = p.tactics;
        n.putInt("Version",1);
        n.putBoolean("Fortified",t.fortified);
        n.putInt("Idle",t.idle);
        n.putInt("ThrowWait",t.throwWait);
        n.putInt("CounterWait",t.counterWait);
        n.putInt("Generation",generation);
        if (flight!=null) n.putUUID("Flight",flight);
        n.putBoolean("Init",initialized);
        n.putBoolean("Main",main);
        n.putBoolean("Off",off);
        n.putBoolean("Assault",assault());
        put(p,n,"Axe",storedAxe);
        put(p,n,"BowStack",storedBow);
        put(p,n,"Water",water);
        put(p,n,"Storm",storm);
    }

    private void put(PillagerPirate p, CompoundTag n,String key,ItemStack item) {
        if (!item.isEmpty()) n.put(key,item.save(p.registryAccess()));
    }

    void load(PillagerPirate p,CompoundTag n) {
        var t = p.tactics;
        t.fortified=n.getBoolean("Fortified");
        t.idle=n.getInt("Idle");
        t.throwWait=n.getInt("ThrowWait");
        t.counterWait=n.getInt("CounterWait");
        generation=n.getInt("Generation");
        flight=n.hasUUID("Flight")?n.getUUID("Flight"):null;
        initialized=n.getBoolean("Init");
        main=n.getBoolean("Main");
        off=n.getBoolean("Off");
        step=n.getBoolean("Assault")?Step.ASSAULT:Step.FREE;
        storedAxe=ItemStack.parseOptional(p.registryAccess(),n.getCompound("Axe"));
        storedBow=ItemStack.parseOptional(p.registryAccess(),n.getCompound("BowStack"));
        water=ItemStack.parseOptional(p.registryAccess(),n.getCompound("Water"));
        storm=ItemStack.parseOptional(p.registryAccess(),n.getCompound("Storm"));
        stop(p,"reload");
    }
}
