package porker.pp_legendarydungeons.entities;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import porker.pp_legendarydungeons.setup.PillagerPirates;

public final class PirateGrapple extends Entity {
    private static final EntityDataAccessor<Integer> OWNER=SynchedEntityData.defineId(PirateGrapple.class,EntityDataSerializers.INT);
    private PillagerPirate pirate;
    private LivingEntity target;
    private BlockPos landing;
    private Vec3 velocity;
    private boolean latched;

    public PirateGrapple(EntityType<? extends PirateGrapple> type,Level level) {
        super(type,level);
        noPhysics=true;
    }

    static PirateGrapple launch(PillagerPirate p,LivingEntity t,BlockPos home) {
        var g=PillagerPirates.GRAPPLE.get().create(p.level());
        if (g==null || p.water.hook!=null) return null;
        g.pirate=p;
        g.target=t;
        g.landing=home;
        g.entityData.set(OWNER,p.getId());
        g.setPos(p.getEyePosition().add(0,-.25,0));
        Vec3 end=t==null?Vec3.atBottomCenterOf(home).add(0,-.15,0):
                t.getBoundingBox().getCenter().add(t.getDeltaMovement().normalize()
                        .scale(Math.min(.6,t.getDeltaMovement().length()*p.distanceTo(t)/3.15)));
        g.velocity=end.subtract(g.position()).normalize().scale(3.15);
        return p.level().addFreshEntity(g)?g:null;
    }

    public Entity owner() { return level().getEntity(entityData.get(OWNER)); }
    String mode() { return target==null?"SELF":"TARGET"; }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(OWNER,0); }
    @Override protected void readAdditionalSaveData(CompoundTag n) {}
    @Override protected void addAdditionalSaveData(CompoundTag n) {}

    private void finish(boolean success) {
        if (pirate!=null && pirate.water.hook==this) pirate.water.done(success,target==null);
        discard();
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (pirate==null || !pirate.isAlive() || pirate.level()!=level() || pirate.isNoAi()
                || pirate.water.hook!=this || tickCount>60 || distanceTo(pirate)>(target==null?48:24)) {
            finish(false);
            return;
        }
        if (target!=null && (pirate.getTarget()!=target || !pirate.memory.eligible(pirate,target)
                || pirate.distanceTo(target)>24 || !pirate.hasLineOfSight(target)
                || !pirate.plan.safe(pirate,target,0,false,false))) {
            finish(false);
            return;
        }
        if (target==null && !level().hasChunkAt(landing)) { finish(false); return; }
        if (latched) {
            if (!pirate.home.valid(pirate,landing)) { finish(false); return; }
            Vec3 delta=Vec3.atBottomCenterOf(landing).subtract(pirate.position());
            if (delta.length()<1.1 && pirate.onGround()) { finish(true); return; }
            pirate.setDeltaMovement(delta.scale(Math.min(.25,1.6/Math.max(.01,delta.length()))));
            pirate.hasImpulse=true;
            return;
        }
        Vec3 start=position(), end=start.add(velocity);
        if (!level().hasChunksAt(BlockPos.containing(start),BlockPos.containing(end))) {
            finish(false);
            return;
        }
        var block=level().clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
        end=block.getLocation();
        setPos(end);
        if (target!=null) {
            var box=target.getBoundingBox().inflate(.6);
            if (box.contains(start) || box.clip(start,end).isPresent()) {
                Vec3 diff=pirate.position().subtract(target.position()).multiply(1,0,1);
                double fraction=Math.clamp((diff.length()-1.5)/8,0,1);
                double speed=target.isUnderWater()?1.051:target.isInWater()?.936:.835;
                double lift=target.isUnderWater()?.940:target.isInWater()?.881:.803;
                pirate.water.trackPull(target,diff);
                target.setDeltaMovement(diff.normalize().scale(speed*fraction).add(0,lift,0));
                target.hurtMarked=true;
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,80,3),pirate);
                finish(true);
                return;
            }
        }
        if (block.getType()!=HitResult.Type.MISS) {
            if (target==null && block.getBlockPos().equals(landing.below())) latched=true;
            else finish(false);
        }
    }
}
