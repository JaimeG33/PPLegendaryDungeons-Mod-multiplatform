package porker.pp_legendarydungeons.entities;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import net.minecraft.world.phys.*;
import static porker.pp_legendarydungeons.entities.PirateTuning.*;

final class PirateWater {
    enum Phase { NORMAL, HUNTING, RETURNING, SURFACE, AIR, RESCUE }
    enum Spin { NONE, ATTACK, HOME, UP }
    private final PillagerPirate p;
    private Phase phase = Phase.NORMAL;
    Spin spin = Spin.NONE;
    private UUID player;
    private long deadline, shore, hookReady, follow, breath, nextPlan, nextBurst;
    private boolean spent, landed, queued, wet, flightProtection, forcedChain;
    private Vec3 wetOrigin;
    private String dimension;
    private net.minecraft.world.item.ItemStack dashWeapon;

    static boolean huntExpired(long now,long deadline,double horizontal) {
        return now>=deadline || horizontal>=HOME_RADIUS;
    }

    static boolean eligibleEntry(boolean wet, boolean spent, long now, long breathingUntil) {
        return wet && !spent && now<breathingUntil;
    }

    static boolean rescueDue(long now,long deadline,int failures) {
        return now>=deadline || failures>=3;
    }
    private Vec3 goal, direction, previous, pullStart, pullDirection;
    private LivingEntity pulled;
    private double pullLimit, displacement;
    private long pullEnd;

    void trackPull(LivingEntity target, Vec3 delta) {
        pulled=target;
        pullStart=target.position();
        pullDirection=delta.normalize();
        pullLimit=Math.clamp(delta.length()-1.5,0,8);
        pullEnd=now()+24;
    }

    private void monitorPull() {
        if (pulled==null) return;
        displacement=pulled.position().subtract(pullStart).dot(pullDirection);
        if (!pulled.isAlive() || pulled.level()!=p.level() || now()>=pullEnd || pulled.horizontalCollision) {
            pulled=null;
            return;
        }
        var motion=pulled.getDeltaMovement();
        double excess=motion.dot(pullDirection)-Math.max(0,pullLimit-displacement);
        if (excess>0) {
            pulled.setDeltaMovement(motion.subtract(pullDirection.scale(excess)));
            pulled.hurtMarked=true;
            pulled=null;
        }
    }
    private BlockPos landing, bank;
    private int failures, windup;
    private String reason = "-";
    PirateGrapple hook;

    PirateWater(PillagerPirate p) { this.p=p; }
    private long now() { return p.level().getGameTime(); }
    boolean returning() { return phase!=Phase.NORMAL && phase!=Phase.HUNTING; }
    boolean controlled() { return phase!=Phase.NORMAL && p.isInWater(); }
    boolean locked() { return spin!=Spin.NONE || phase==Phase.AIR; }
    boolean protectedFall() { return flightProtection; }
    boolean reserved() { return phase!=Phase.NORMAL || shore>0 || windup>0 || hook!=null; }
    boolean rod() { return windup>0 || hook!=null || phase==Phase.AIR; }
    void drink() { breath=now()+9600; }
    private boolean same(LivingEntity t) { return t instanceof Player && t.getUUID().equals(player); }
    private double distance(LivingEntity t) {
        var home=p.home.position();
        Vec3 reference=home==null?wetOrigin:Vec3.atBottomCenterOf(home);
        return reference==null || t==null ? Double.POSITIVE_INFINITY :
                t.position().subtract(reference).horizontalDistance();
    }

    void tick(ServerLevel level, LivingEntity t) {
        monitorPull();
        if (hook!=null && hook.isRemoved()) done(false,phase==Phase.AIR);
        long n=now();
        boolean in=p.isInWater();
        var current=level.dimension().location().toString();
        if (dimension!=null && !dimension.equals(current)) {
            cancel();
            phase=Phase.NORMAL;
            player=null;
            spent=flightProtection=false;
            follow=shore=0;
            wetOrigin=null;
        }
        dimension=current;
        if (p.home.position()!=null) wetOrigin=null;
        else if (wetOrigin==null && in) wetOrigin=p.position();
        if (!p.hasEffect(MobEffects.WATER_BREATHING)) breath=0;
        if (player!=null && !same(t)) {
            if (phase!=Phase.AIR && (reserved() || queued || follow>0)) cancel();
            player=null;
            shore=follow=0;
            landed=true;
        }
        if (!reserved() && follow==0 && !queued) {
            if (!spent && !forcedChain) player=null;
            if (spent && !in && (t==null || !t.isInWater() || player!=null && !same(t))) spent=false;
            if (eligibleEntry(in,spent,n,breath) && t instanceof Player && p.home.position()!=null) {
                player=t.getUUID();
                spent=true;
                landed=false;
                p.plan.stop(p,"hunt");
                phase=Phase.HUNTING;
                deadline=n+HUNT;
            } else if (in && p.home.position()==null && breath>n) {
                retreat("no post");
            }
        }
        wet=in;
        if (phase==Phase.HUNTING && (!same(t) || !in || breath<=n || huntExpired(n,deadline,distance(t))))
            retreat(!same(t)?"target":!in?"dry":breath<=n?"breathing":n>=deadline?"timeout":"radius");
        if (spin!=Spin.NONE) {
            p.setXRot((float)-Math.toDegrees(Math.asin(direction.y)));
            p.setYRot((float)Math.toDegrees(Math.atan2(-direction.x,direction.z)));
            p.setYHeadRot(p.getYRot());
        }
        if (spin!=Spin.NONE && (p.position().subtract(goal).dot(direction)>=0 || p.horizontalCollision
                || spin!=Spin.UP && !in || spin==Spin.ATTACK && !same(t))) stopSpin();
        if (phase==Phase.RETURNING || phase==Phase.RESCUE) {
            if (!in && p.onGround() && !flightProtection) {
                if (!landed) {
                    landed=true;
                    if (same(t) && t.isInWater()) shore=n+SHORE;
                }
                if (p.home.position()==null || p.distanceToSqr(Vec3.atBottomCenterOf(p.home.position()))<=4)
                    finish();
            }
            if (phase==Phase.RETURNING && rescueDue(n,deadline,failures)) {
                stopSpin();
                phase=in?Phase.SURFACE:Phase.RESCUE;
                deadline=n+40;
                p.stopPiratePath();
            }
        }
        if (phase==Phase.SURFACE && n>=deadline) phase=Phase.RESCUE;
        if (phase==Phase.SURFACE && p.action()==PillagerPirate.Action.IDLE) {
            if (!in) phase=Phase.RESCUE;
            else if (!p.isUnderWater() && p.plan.swap==0 && p.getMainHandItem().is(Items.TRIDENT)) {
                var top=p.position().add(0,7,0);
                if (clear(top,false)) {
                    p.plan.reserveRod(p);
                    phase=Phase.AIR;
                    deadline=n+60;
                    flightProtection=true;
                    if (!start(Spin.UP,top)) phase=Phase.RESCUE;
                } else phase=Phase.RESCUE;
            }
        }
        if (phase==Phase.AIR) {
            p.resetFallDistance();
            if (n>=deadline) { nextPlan=0; phase=Phase.RESCUE; }
            else if (spin==Spin.NONE && hook==null) {
                landing=p.home.safe(p);
                if (landing==null || !cast(null)) { nextPlan=0; phase=Phase.RESCUE; }
            }
        }
        if (phase==Phase.RESCUE && n>=nextPlan) {
            nextPlan=n+20;
            cancel();
            var pos=p.home.safe(p);
            if (pos!=null) {
                p.teleportTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
                p.setDeltaMovement(Vec3.ZERO);
                p.resetFallDistance();
                finish();
                if (!landed && same(t) && t.isInWater()) shore=n+SHORE;
                landed=true;
            } else if (!in && p.onGround()) finish();
            else bank=findBank();
        }
        if (flightProtection && phase!=Phase.AIR && (p.onGround() || in)) flightProtection=false;
        if (shore>0 && (!same(t) || !t.isInWater() || n>=shore)) {
            queued=same(t) && t.isInWater() && n>=shore && !returning() && !in;
            shore=0;
            p.plan.stop(p,"shore-end");
        }
        if (follow>0 && (n>=follow || !same(t))) follow=0;
        if (forcedChain && (!same(t) || p.plan.step!=PiratePlan.Step.CHAIN)) forcedChain=false;
    }

    private void cancel() {
        p.cancelRelease();
        queued=false;
        windup=0;
        if (hook!=null) hook.discard();
        hook=null;
        stopSpin();
        p.plan.stop(p,"cancel");
    }

    private void retreat(String why) {
        reason=why;
        p.cancelRelease();
        stopSpin();
        p.stopPiratePath();
        phase=Phase.RETURNING;
        deadline=now()+RETURN;
        nextPlan=failures=0;
        previous=null;
        bank=null;
    }

    private void finish() {
        phase=Phase.NORMAL;
        deadline=0;
        flightProtection=false;
        p.stopPiratePath();
        p.plan.stop(p,"home");
    }

    private BlockPos findBank() {
        var home=p.home.position();
        return BlockPos.findClosestMatch(p.blockPosition(),8,5,b -> p.home.valid(p,b)
                && (home==null || b.distSqr(home)<p.blockPosition().distSqr(home))
                && java.util.stream.Stream.of(b.north(),b.south(),b.east(),b.west())
                .anyMatch(a -> p.level().hasChunkAt(a) && p.level().isWaterAt(a.below())))
                .map(BlockPos::immutable).orElse(null);
    }

    void route() {
        if (locked()) return;
        if (phase==Phase.SURFACE) {
            p.setDeltaMovement(0,p.isUnderWater()?.28:0,0);
            return;
        }
        if (phase!=Phase.RETURNING && phase!=Phase.RESCUE) return;
        if (phase==Phase.RETURNING && now()>=nextPlan) {
            nextPlan=now()+10;
            if (previous!=null && previous.distanceToSqr(p.position())<.16) failures++;
            else failures=0;
            previous=p.position();
            bank=wet?findBank():null;
            if (bank==null) bank=p.home.safe(p);
            if (bank==null && p.home.position()!=null && p.level().hasChunkAt(p.home.position())) bank=p.home.position();
            if (bank!=null) {
                if (wet) {
                    // Water navigation cannot finish on dry feet. Reach the adjacent
                    // water first and let steering carry the pirate over the lip.
                    for (var side:java.util.List.of(bank.north(),bank.south(),bank.east(),bank.west())) {
                        var node=side.below();
                        if (!p.level().hasChunkAt(node) || !p.level().isWaterAt(node)) continue;
                        if (p.distanceToSqr(Vec3.atCenterOf(node))<4) {
                            p.getNavigation().stop();
                            break;
                        }
                        var path=p.getNavigation().createPath(node,0);
                        if (path!=null && path.canReach() && p.getNavigation().moveTo(path,1)) break;
                    }
                } else {
                    var path=p.getNavigation().createPath(bank,0);
                    if (path!=null && path.canReach()) p.getNavigation().moveTo(path,1);
                }
                if (wet && now()>=nextBurst && p.plan.swap==0 && p.action()==PillagerPirate.Action.IDLE) {
                    Vec3 delta=Vec3.atBottomCenterOf(bank).subtract(p.position());
                    Vec3 end=p.position().add(delta.normalize().scale(6));
                    if (delta.length()>9 && clear(end,false) && start(Spin.HOME,end)) nextBurst=now()+40;
                }
            }
        }
        if (wet && !locked() && p.getNavigation().isDone()) {
            if (bank==null) p.setDeltaMovement(0,.18,0);
            else p.getMoveControl().setWantedPosition(bank.getX()+.5,bank.getY()+.3,bank.getZ()+.5,1);
        }
    }

    boolean act(LivingEntity t) {
        if (phase==Phase.HUNTING) {
            p.plan.dual(p);
            if (!magicOrBusy(t)) {
                if (p.tickCount%10==0) p.getNavigation().moveTo(t,1);
                if (p.getNavigation().isDone()) p.getMoveControl().setWantedPosition(t.getX(),t.getY(),t.getZ(),1);
                p.weapons.attack(p,t,p.hasLineOfSight(t) && p.isWithinMeleeAttackRange(t),false);
                if (!p.swinging) p.plan.fireStorm(p,t);
            }
            return true;
        }
        if (returning() || shore>0) {
            if (wet && phase!=Phase.RESCUE) p.plan.dual(p);
            if (phase==Phase.RETURNING || phase==Phase.NORMAL) {
                if (wet) {
                    if (same(t)) p.plan.fireStorm(p,t);
                } else p.plan.shore(p,same(t)?t:null,shore>0);
            }
            route();
            return true;
        }
        if (queued) {
            queued=false;
            if (canHook()) {
                p.plan.stop(p,"hook");
                p.plan.reserveRod(p);
                windup=10;
            }
        }
        if (windup>0) {
            if (!canHook() || --windup==0 && !cast(t)) cancel();
            return true;
        }
        if (hook!=null) return true;
        if (follow>0) {
            if (p.plan.swap==0 && p.isWithinMeleeAttackRange(t) && p.hasLineOfSight(t) && p.weapons.ready()) {
                follow=0;
                p.plan.opener(p,t);
                forcedChain=p.plan.step==PiratePlan.Step.CHAIN;
            } else if (!t.isInWater()) p.getNavigation().moveTo(t,1);
            return true;
        }
        if (forcedChain && p.plan.step==PiratePlan.Step.CHAIN) {
            p.plan.continueChain(p,t,true,false);
            return true;
        }
        if (spent && (same(t) || player==null) && t instanceof Player && t.isInWater() && p.plan.step!=PiratePlan.Step.CHAIN) {
            p.stopPiratePath();
            if (!magicOrBusy(t)) p.weapons.attack(p,t,p.isWithinMeleeAttackRange(t) && p.hasLineOfSight(t),visible(t));
            return true;
        }
        return false;
    }

    private boolean magicOrBusy(LivingEntity t) { return p.plan.swap>0 || p.magic(t); }
    private boolean visible(LivingEntity t) { return p.hasLineOfSight(t) && p.distanceToSqr(t)<=576; }
    boolean canDrinkStrength() {
        return !reserved() && p.plan.step==PiratePlan.Step.FREE && !p.plan.off && canHook() && !p.hasEffect(MobEffects.DAMAGE_BOOST);
    }
    private boolean canHook() {
        var t=p.getTarget();
        return t instanceof Player && !wet && p.onGround() && visible(t) && now()>=hookReady
                && p.memory.eligible(p,t) && p.plan.safe(p,t,0,false,false);
    }
    void queueHook() { player=p.getTarget().getUUID(); queued=true; }

    private boolean cast(LivingEntity target) {
        hook=PirateGrapple.launch(p,target,landing);
        if (hook!=null && target!=null) hookReady=now()+HOOK_WAIT;
        return hook!=null;
    }

    void done(boolean success, boolean self) {
        hook=null;
        p.plan.stop(p,"reel");
        if (self) {
            phase=success?Phase.RETURNING:Phase.RESCUE;
            deadline=now()+20;
            failures=0;
            nextPlan=0;
        } else if (success) follow=now()+FOLLOW;
    }

    private boolean clear(Vec3 end,boolean allies) {
        Vec3 delta=end.subtract(p.position());
        for (int i=1;i<=40;i++) {
            var box=p.getBoundingBox().move(delta.scale(i/40.0));
            if (!p.level().noCollision(p,box) || allies && !p.level().getEntities(p,box,p::isAlliedTo).isEmpty()) return false;
        }
        return true;
    }

    boolean canDash(LivingEntity t) {
        return phase==Phase.HUNTING && same(t) && wet && p.distanceToSqr(t)>=16 && p.distanceToSqr(t)<=100
                && p.getMainHandItem().is(Items.TRIDENT) && clear(t.position(),true);
    }
    void prepareDash() { dashWeapon=p.getMainHandItem(); }
    void dash(LivingEntity t) {
        if (dashWeapon==p.getMainHandItem() && canDash(t)) start(Spin.ATTACK,t.position());
        dashWeapon=null;
    }
    private boolean start(Spin mode,Vec3 end) {
        goal=end;
        direction=end.subtract(p.position()).normalize();
        if (!p.launchSpin(direction)) return false;
        spin=mode;
        return true;
    }
    void hit(AABB before,AABB after,boolean expired) {
        var t=p.getTarget();
        if (spin==Spin.ATTACK && !p.level().getEntities(p,before.minmax(after),p::isAlliedTo).isEmpty()) {
            stopSpin();
            return;
        }
        if (spin==Spin.ATTACK && same(t) && p.isInWater() && p.hasLineOfSight(t)) {
            var box=t.getBoundingBox().inflate(before.getXsize()/2,before.getYsize()/2,before.getZsize()/2);
            if (box.contains(before.getCenter()) || box.clip(before.getCenter(),after.getCenter()).isPresent()) {
                t.hurt(p.damageSources().mobAttack(p),8);
                stopSpin();
                return;
            }
        }
        if (expired || p.horizontalCollision || after.getCenter().subtract(goal.add(0,p.getBbHeight()/2,0)).dot(direction)>=0)
            stopSpin();
    }
    private void stopSpin() {
        if (spin==Spin.NONE) return;
        spin=Spin.NONE;
        p.endSpin();
    }

    void save(CompoundTag root) {
        var n=new CompoundTag();
        n.putInt("Version",1);
        if (dimension!=null) n.putString("Dimension",dimension);
        if (wetOrigin!=null) n.putLong("Origin",BlockPos.containing(wetOrigin).asLong());
        n.putBoolean("Spent",spent);
        n.putBoolean("Pending",phase!=Phase.NORMAL);
        n.putBoolean("Air",flightProtection);
        n.putLong("Return",phase==Phase.HUNTING?now()+RETURN:deadline);
        n.putLong("Hook",hookReady);
        n.putLong("Breath",breath);
        root.put("Water",n);
    }

    void load(CompoundTag root) {
        var n=root.getCompound("Water");
        stopSpin();
        hook=null;
        pulled=null;
        player=null;
        windup=0;
        queued=false;
        follow=shore=nextPlan=0;
        dimension=n.contains("Dimension")?n.getString("Dimension"):null;
        wetOrigin=n.contains("Origin")?Vec3.atBottomCenterOf(BlockPos.of(n.getLong("Origin"))):null;
        spent=n.getBoolean("Spent");
        landed=true;
        flightProtection=n.getBoolean("Air");
        phase=flightProtection?Phase.RESCUE:n.getBoolean("Pending")?Phase.RETURNING:Phase.NORMAL;
        deadline=n.getLong("Return");
        hookReady=n.getLong("Hook");
        breath=n.getLong("Breath");
    }

    String inspect() {
        return " pull="+Math.round(displacement*100)/100.0+" phase="+phase+" homeRange="+Math.round(distance(p.getTarget()))+" left="+Math.max(0,deadline-now())
                +" shore="+Math.max(0,shore-now())+" reason="+reason+" spin="+spin+" hook="+(hook==null?"-":hook.mode());
    }
}
